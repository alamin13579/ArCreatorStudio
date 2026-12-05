package com.alaminitbd.onecreatorsoft

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.alaminitbd.onecreatorsoft.ui.toolbox.BarcodeEngine
import com.alaminitbd.onecreatorsoft.ui.toolbox.QrScanActionSafety
import com.alaminitbd.onecreatorsoft.ui.toolbox.ScanDecodeResult
import com.alaminitbd.onecreatorsoft.ui.toolbox.ScanDuplicateFilter
import com.alaminitbd.onecreatorsoft.ui.toolbox.ScannedPayloadKind
import com.alaminitbd.onecreatorsoft.ui.toolbox.StudioBarcodeFormat
import com.alaminitbd.onecreatorsoft.ui.toolbox.ZxingBarcodeDecoder
import com.google.zxing.BarcodeFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase053ScannerUnitTest {

    @Test
    fun yuvPlaneAndUriDecodingWorkForQrAnd1DBarcodesWithoutMlKit() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val cases = listOf(
            StudioBarcodeFormat.QR_CODE to "https://onecreatorsoft.web.app/tools",
            StudioBarcodeFormat.CODE_128 to "STUDIO-53",
            StudioBarcodeFormat.CODE_39 to "TAG-77",
            StudioBarcodeFormat.EAN_13 to "4006381333931",
            StudioBarcodeFormat.UPC_A to "036000291452"
        )

        for ((format, payload) in cases) {
            val bmp = BarcodeEngine.generateBitmap(
                format = format,
                content = payload,
                includeHumanReadableText = false
            ).getOrThrow()

            // Test YUV plane decode with padded rowStride > width
            val width = bmp.width
            val height = bmp.height
            val rowStride = width + 16
            val yPlane = ByteArray(rowStride * height)
            val pixels = IntArray(width * height)
            bmp.getPixels(pixels, 0, width, 0, 0, width, height)
            for (y in 0 until height) {
                for (x in 0 until width) {
                    val argb = pixels[y * width + x]
                    val lum = ((Color.red(argb) * 30 + Color.green(argb) * 59 + Color.blue(argb) * 11) / 100)
                        .coerceIn(0, 255)
                    yPlane[y * rowStride + x] = lum.toByte()
                }
            }

            val yuvDecoded = ZxingBarcodeDecoder.decodeYuvPlane(yPlane, rowStride, width, height)
            assertNotNull("Expected YUV decode for $format", yuvDecoded)
            assertEquals(format, yuvDecoded?.format)
            assertEquals(payload, yuvDecoded?.rawText)

            // Test Photo Picker URI decoding via file URI
            val tempFile = File(context.cacheDir, "scan_test_${format.name}.png")
            FileOutputStream(tempFile).use { out ->
                bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            val uriDecoded = ZxingBarcodeDecoder.decodeUri(context, Uri.fromFile(tempFile)).getOrNull()
            assertNotNull("Expected URI decode for $format", uriDecoded)
            assertEquals(format, uriDecoded?.format)
            assertEquals(payload, uriDecoded?.rawText)
            tempFile.delete()
            bmp.recycle()
        }

        assertNull(ZxingBarcodeDecoder.mapFormat(BarcodeFormat.PDF_417))
    }

    @Test
    fun duplicateFilterSuppressesRapidRepeatsAndAllowsAfterResetOrTimeout() {
        val filter = ScanDuplicateFilter(cooldownMs = 2000L)
        val first = ScanDecodeResult("HELLO", StudioBarcodeFormat.QR_CODE, detectedAtMs = 1000L)
        assertTrue(filter.shouldAccept(first, 1000L))
        assertFalse(filter.shouldAccept(first, 1500L))
        assertFalse(filter.shouldAccept(first, 2999L))
        assertTrue(filter.shouldAccept(first, 3000L))

        assertFalse(filter.shouldAccept(first, 3500L))
        filter.reset()
        assertTrue(filter.shouldAccept(first, 3500L))
    }

    @Test
    fun scanSafetyClassifierBlocksUnsafeSchemesAndParsesWifiSafely() {
        val safeHttps = QrScanActionSafety.classify("https://alaminitbd.com/app", StudioBarcodeFormat.QR_CODE)
        assertEquals(ScannedPayloadKind.SAFE_WEB_URL, safeHttps.kind)
        assertEquals("https://alaminitbd.com/app", safeHttps.safeLaunchUrl)

        val unsafeJs = QrScanActionSafety.classify("javascript:alert(1)", StudioBarcodeFormat.QR_CODE)
        assertEquals(ScannedPayloadKind.UNSAFE_OR_BLOCKED_URI, unsafeJs.kind)
        assertNull(unsafeJs.safeLaunchUrl)
        assertNotNull(unsafeJs.blockedReason)

        val unsafeFile = QrScanActionSafety.classify("file:///etc/hosts", StudioBarcodeFormat.QR_CODE)
        assertEquals(ScannedPayloadKind.UNSAFE_OR_BLOCKED_URI, unsafeFile.kind)
        assertNull(unsafeFile.safeLaunchUrl)

        val unsafeIntent = QrScanActionSafety.classify("intent:#Intent;end", StudioBarcodeFormat.QR_CODE)
        assertEquals(ScannedPayloadKind.UNSAFE_OR_BLOCKED_URI, unsafeIntent.kind)
        assertNull(unsafeIntent.safeLaunchUrl)

        val wifi = QrScanActionSafety.classify("WIFI:S:Creator\\:Studio;T:WPA;P:pass\\;123;H:true;;", StudioBarcodeFormat.QR_CODE)
        assertEquals(ScannedPayloadKind.WIFI_CONFIG, wifi.kind)
        assertEquals("Creator:Studio", wifi.wifiInfo?.ssid)
        assertEquals("WPA", wifi.wifiInfo?.encryptionType)
        assertEquals("pass;123", wifi.wifiInfo?.password)
        assertTrue(wifi.wifiInfo?.hidden == true)
        assertNull(wifi.safeLaunchUrl)

        val ean = QrScanActionSafety.classify("4006381333931", StudioBarcodeFormat.EAN_13)
        assertEquals(ScannedPayloadKind.ONE_D_PRODUCT_OR_CODE, ean.kind)
        assertNull(ean.safeLaunchUrl)
    }
}
