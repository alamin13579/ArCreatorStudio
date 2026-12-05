package com.alaminitbd.onecreatorsoft

import android.graphics.Bitmap
import android.graphics.Color
import com.alaminitbd.onecreatorsoft.ui.toolbox.BarcodeEngine
import com.alaminitbd.onecreatorsoft.ui.toolbox.BarcodeValidationError
import com.alaminitbd.onecreatorsoft.ui.toolbox.StudioBarcodeFormat
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase053BarcodeUnitTest {

    @Test
    fun checksumCalculationAndValidationForEan13AndUpcAWorkExplicitly() {
        // Known valid EAN-13: 4006381333931 (12-digit prefix 400638133393 -> check digit '1')
        assertEquals('1', BarcodeEngine.computeEan13CheckDigit("400638133393"))
        assertTrue(BarcodeEngine.validateInput(StudioBarcodeFormat.EAN_13, "4006381333931").isValid)

        // 12 digits returns explicit suggestion rather than silently passing
        val twelveDigits = BarcodeEngine.validateInput(StudioBarcodeFormat.EAN_13, "400638133393")
        assertFalse(twelveDigits.isValid)
        assertEquals(BarcodeValidationError.INVALID_LENGTH, twelveDigits.error)
        assertEquals('1', twelveDigits.suggestedCheckDigit)
        assertEquals("4006381333931", twelveDigits.suggestedCompleteCode)

        // Wrong 13th digit caught accurately
        val badCheck = BarcodeEngine.validateInput(StudioBarcodeFormat.EAN_13, "4006381333939")
        assertFalse(badCheck.isValid)
        assertEquals(BarcodeValidationError.INVALID_CHECKSUM, badCheck.error)
        assertEquals("4006381333931", badCheck.suggestedCompleteCode)

        // Known valid UPC-A: 036000291452 (11-digit prefix 03600029145 -> check digit '2')
        assertEquals('2', BarcodeEngine.computeUpcACheckDigit("03600029145"))
        assertTrue(BarcodeEngine.validateInput(StudioBarcodeFormat.UPC_A, "036000291452").isValid)

        val elevenDigits = BarcodeEngine.validateInput(StudioBarcodeFormat.UPC_A, "03600029145")
        assertFalse(elevenDigits.isValid)
        assertEquals(BarcodeValidationError.INVALID_LENGTH, elevenDigits.error)
        assertEquals('2', elevenDigits.suggestedCheckDigit)
        assertEquals("036000291452", elevenDigits.suggestedCompleteCode)
    }

    @Test
    fun code128AndCode39RejectUnsupportedCharactersAndLengths() {
        assertTrue(BarcodeEngine.validateInput(StudioBarcodeFormat.CODE_128, "AR-Creator-2026!").isValid)
        val nonAscii = BarcodeEngine.validateInput(StudioBarcodeFormat.CODE_128, "বাংলা")
        assertFalse(nonAscii.isValid)
        assertEquals(BarcodeValidationError.INVALID_CHARACTERS, nonAscii.error)

        assertTrue(BarcodeEngine.validateInput(StudioBarcodeFormat.CODE_39, "STUDIO-1042").isValid)
        val lowercase = BarcodeEngine.validateInput(StudioBarcodeFormat.CODE_39, "studio-1042")
        assertFalse(lowercase.isValid)
        assertEquals(BarcodeValidationError.INVALID_CHARACTERS, lowercase.error)

        val blank = BarcodeEngine.validateInput(StudioBarcodeFormat.CODE_128, "   ")
        assertFalse(blank.isValid)
        assertEquals(BarcodeValidationError.EMPTY_INPUT, blank.error)
        assertNull(blank.suggestedCheckDigit)
    }

    @Test
    fun generatedBarcodesAndQrRoundTripDecodeCleanlyWithZxing() {
        val samples = listOf(
            StudioBarcodeFormat.QR_CODE to "https://alaminitbd.com/creator",
            StudioBarcodeFormat.CODE_128 to "CREATOR-2026-01",
            StudioBarcodeFormat.CODE_39 to "ITEM-994",
            StudioBarcodeFormat.EAN_13 to "4006381333931",
            StudioBarcodeFormat.UPC_A to "036000291452"
        )

        val reader = MultiFormatReader().apply {
            setHints(
                mapOf(
                    DecodeHintType.POSSIBLE_FORMATS to samples.map { it.first.zxingFormat },
                    DecodeHintType.TRY_HARDER to true
                )
            )
        }

        for ((format, payload) in samples) {
            val result = BarcodeEngine.generateBitmap(
                format = format,
                content = payload,
                foregroundColor = Color.BLACK,
                backgroundColor = Color.WHITE,
                quietZonePx = 24,
                includeHumanReadableText = false
            )
            assertTrue("Expected bitmap for $format", result.isSuccess)
            val bitmap: Bitmap = result.getOrThrow()
            assertTrue(bitmap.width >= 200)
            assertTrue(bitmap.height >= 200)

            val pixels = IntArray(bitmap.width * bitmap.height)
            bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            val source = RGBLuminanceSource(bitmap.width, bitmap.height, pixels)
            val binaryBitmap = BinaryBitmap(HybridBinarizer(source))
            val decoded = reader.decodeWithState(binaryBitmap)

            assertNotNull("Decoded result null for $format", decoded)
            assertEquals(format.zxingFormat, decoded.barcodeFormat)
            assertEquals(payload, decoded.text)
            bitmap.recycle()
        }
    }

    @Test
    fun safeBarcodeColorsMeetScanContrastThreshold() {
        for (option in BarcodeEngine.safeBarcodeColors) {
            val ratio = BarcodeEngine.calculateContrastRatio(option.colorInt, Color.WHITE)
            assertTrue("Safe barcode color ${option.label} must have >= 7.0 contrast", ratio >= 7.0)
        }
        val brightCyanRatio = BarcodeEngine.calculateContrastRatio(Color.rgb(0, 229, 255), Color.WHITE)
        assertTrue("Bright cyan has low contrast on white", brightCyanRatio < 4.5)
    }
}
