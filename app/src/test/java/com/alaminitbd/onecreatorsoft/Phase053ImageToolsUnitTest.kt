package com.alaminitbd.onecreatorsoft

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.alaminitbd.onecreatorsoft.ui.toolbox.ImageExportFormat
import com.alaminitbd.onecreatorsoft.ui.toolbox.ImageToolsEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase053ImageToolsUnitTest {

    @Test
    fun dimensionSampleSizeAspectAndSavingsMathAreAccurate() {
        assertEquals(1, ImageToolsEngine.calculateSampleSize(1080, 1080, 2560))
        assertTrue(ImageToolsEngine.calculateSampleSize(6000, 4000, 1280) >= 4)
        assertTrue(ImageToolsEngine.calculateSampleSize(12000, 1000, 1280) >= 4)

        assertEquals(1080, ImageToolsEngine.calculateAspectLockedHeight(1920, 3840, 2160))
        assertEquals(1920, ImageToolsEngine.calculateAspectLockedWidth(1080, 3840, 2160))

        assertEquals("16:9", ImageToolsEngine.formatAspectRatio(1920, 1080))
        assertEquals("4:5", ImageToolsEngine.formatAspectRatio(1080, 1350))
        assertEquals("1:1", ImageToolsEngine.formatAspectRatio(1080, 1080))

        assertEquals(50.0, ImageToolsEngine.calculateSavingsPercent(1000L, 500L), 0.01)
        assertEquals(-25.0, ImageToolsEngine.calculateSavingsPercent(1000L, 1250L), 0.01)
    }

    @Test
    fun exifOrientationTransformsDimensionsAndPixels() {
        val bmp = Bitmap.createBitmap(200, 100, Bitmap.Config.ARGB_8888)
        assertTrue(ImageToolsEngine.isOrientationSwappingAxes(ExifInterface.ORIENTATION_ROTATE_90))
        assertTrue(ImageToolsEngine.isOrientationSwappingAxes(ExifInterface.ORIENTATION_ROTATE_270))
        assertFalse(ImageToolsEngine.isOrientationSwappingAxes(ExifInterface.ORIENTATION_ROTATE_180))

        val rotated90 = ImageToolsEngine.applyExifOrientation(bmp, ExifInterface.ORIENTATION_ROTATE_90)
        assertEquals(100, rotated90.width)
        assertEquals(200, rotated90.height)

        val same = ImageToolsEngine.applyExifOrientation(bmp, ExifInterface.ORIENTATION_NORMAL)
        assertEquals(200, same.width)
        assertEquals(100, same.height)
        if (rotated90 !== bmp) rotated90.recycle()
        bmp.recycle()
    }

    @Test
    fun inspectResizeCompressSaveSeparateFileAndRejectCorruptInput() {
        val context: Context = ApplicationProvider.getApplicationContext()

        // Create a rich test image with gradients/shapes so JPEG compression ratio differs visibly
        val srcFile = File(context.cacheDir, "original_sample_photo.png")
        val srcBitmap = Bitmap.createBitmap(800, 600, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(srcBitmap)
        canvas.drawColor(Color.rgb(18, 42, 78))
        val paint = Paint().apply { color = Color.rgb(0, 229, 255) }
        for (i in 0..20) {
            canvas.drawCircle((i * 40).toFloat(), (i * 25).toFloat(), 36f, paint)
        }
        FileOutputStream(srcFile).use { out ->
            srcBitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        srcBitmap.recycle()

        val originalLength = srcFile.length()
        val infoRes = ImageToolsEngine.inspectUri(context, Uri.fromFile(srcFile))
        assertTrue(infoRes.isSuccess)
        val info = infoRes.getOrThrow()
        assertEquals(800, info.width)
        assertEquals(600, info.height)
        assertEquals("4:3", info.aspectRatioLabel)
        assertEquals(originalLength, info.fileSizeBytes)

        // Resize to 400x300 and compress at JPEG 90 vs JPEG 25
        val highQ = ImageToolsEngine.processImage(context, info, 400, 300, ImageExportFormat.JPEG, 90).getOrThrow()
        val lowQ = ImageToolsEngine.processImage(context, info, 400, 300, ImageExportFormat.JPEG, 25).getOrThrow()

        assertEquals(400, highQ.outputWidth)
        assertEquals(300, highQ.outputHeight)
        assertEquals(400, lowQ.outputWidth)
        assertEquals(300, lowQ.outputHeight)
        assertTrue("Expected lower quality JPEG to be smaller", lowQ.compressedBytes < highQ.compressedBytes)

        // WebP compression check
        val webpOut = ImageToolsEngine.processImage(context, info, 400, 300, ImageExportFormat.WEBP, 75).getOrThrow()
        assertTrue(webpOut.compressedBytes > 0L)
        assertEquals(400, webpOut.outputWidth)

        // Save produces a separate file and never overwrites original source file
        val savedFile = ImageToolsEngine.saveProcessedImage(context, lowQ, info.displayName).getOrThrow()
        assertTrue(savedFile.exists())
        assertFalse(savedFile.absolutePath == srcFile.absolutePath)
        assertEquals(originalLength, srcFile.length())
        assertEquals(lowQ.compressedBytes, savedFile.length())

        // Empty (0-byte) and missing image URIs return clean Result.failure
        val emptyFile = File(context.cacheDir, "empty.jpg").apply { writeBytes(ByteArray(0)) }
        assertTrue(ImageToolsEngine.inspectUri(context, Uri.fromFile(emptyFile)).isFailure)
        val missingFile = File(context.cacheDir, "missing_image.jpg").apply { delete() }
        assertTrue(ImageToolsEngine.inspectUri(context, Uri.fromFile(missingFile)).isFailure)

        highQ.previewBitmap.recycle()
        lowQ.previewBitmap.recycle()
        webpOut.previewBitmap.recycle()
        srcFile.delete()
        savedFile.delete()
        emptyFile.delete()
    }
}
