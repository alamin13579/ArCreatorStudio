package com.alaminitbd.onecreatorsoft.ui.toolbox

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import com.google.zxing.common.BitMatrix
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

enum class StudioBarcodeFormat(
    val zxingFormat: BarcodeFormat,
    val displayName: String,
    val isOneDimensional: Boolean,
    val hintText: String
) {
    QR_CODE(
        zxingFormat = BarcodeFormat.QR_CODE,
        displayName = "QR Code",
        isOneDimensional = false,
        hintText = "Any URL, text, Wi-Fi, phone, or vCard payload"
    ),
    CODE_128(
        zxingFormat = BarcodeFormat.CODE_128,
        displayName = "CODE 128",
        isOneDimensional = true,
        hintText = "ASCII letters, numbers & symbols (1-80 chars)"
    ),
    CODE_39(
        zxingFormat = BarcodeFormat.CODE_39,
        displayName = "CODE 39",
        isOneDimensional = true,
        hintText = "Uppercase A-Z, 0-9, space, - . $ / + %"
    ),
    EAN_13(
        zxingFormat = BarcodeFormat.EAN_13,
        displayName = "EAN-13",
        isOneDimensional = true,
        hintText = "13 digits (or 12 digits + calculate check digit)"
    ),
    UPC_A(
        zxingFormat = BarcodeFormat.UPC_A,
        displayName = "UPC-A",
        isOneDimensional = true,
        hintText = "12 digits (or 11 digits + calculate check digit)"
    )
}

enum class BarcodeValidationError {
    EMPTY_INPUT,
    TOO_LONG,
    INVALID_CHARACTERS,
    INVALID_LENGTH,
    INVALID_CHECKSUM
}

data class BarcodeValidationResult(
    val isValid: Boolean,
    val error: BarcodeValidationError? = null,
    val message: String? = null,
    val suggestedCheckDigit: Char? = null,
    val suggestedCompleteCode: String? = null
)

data class BarcodeForegroundOption(
    val id: String,
    val label: String,
    val colorInt: Int
)

object BarcodeEngine {

    val safeBarcodeColors: List<BarcodeForegroundOption> = listOf(
        BarcodeForegroundOption("black", "Black", Color.BLACK),
        BarcodeForegroundOption("navy", "Navy", Color.rgb(15, 23, 42)),
        BarcodeForegroundOption("forest", "Dark Green", Color.rgb(6, 95, 70)),
        BarcodeForegroundOption("indigo", "Indigo", Color.rgb(49, 46, 129))
    )

    fun computeEan13CheckDigit(first12Digits: String): Char? {
        if (first12Digits.length != 12 || !first12Digits.all { it in '0'..'9' }) return null
        var sum = 0
        for (i in 0 until 12) {
            val digit = first12Digits[i] - '0'
            sum += if (i % 2 == 0) digit else digit * 3
        }
        val check = (10 - (sum % 10)) % 10
        return ('0'.code + check).toChar()
    }

    fun computeUpcACheckDigit(first11Digits: String): Char? {
        if (first11Digits.length != 11 || !first11Digits.all { it in '0'..'9' }) return null
        var oddSum = 0
        var evenSum = 0
        for (i in 0 until 11) {
            val digit = first11Digits[i] - '0'
            if (i % 2 == 0) oddSum += digit else evenSum += digit
        }
        val total = (oddSum * 3) + evenSum
        val check = (10 - (total % 10)) % 10
        return ('0'.code + check).toChar()
    }

    fun validateInput(format: StudioBarcodeFormat, rawInput: String): BarcodeValidationResult {
        val input = rawInput.trim()
        if (input.isEmpty()) {
            return BarcodeValidationResult(
                isValid = false,
                error = BarcodeValidationError.EMPTY_INPUT,
                message = "Enter content to generate ${format.displayName}"
            )
        }

        return when (format) {
            StudioBarcodeFormat.QR_CODE -> {
                if (rawInput.length > 2953) {
                    BarcodeValidationResult(
                        isValid = false,
                        error = BarcodeValidationError.TOO_LONG,
                        message = "QR payload exceeds maximum length (2953 characters)"
                    )
                } else {
                    BarcodeValidationResult(isValid = true)
                }
            }

            StudioBarcodeFormat.CODE_128 -> {
                if (input.length > 80) {
                    BarcodeValidationResult(
                        isValid = false,
                        error = BarcodeValidationError.TOO_LONG,
                        message = "CODE 128 supports up to 80 characters"
                    )
                } else if (!input.all { it.code in 32..126 }) {
                    BarcodeValidationResult(
                        isValid = false,
                        error = BarcodeValidationError.INVALID_CHARACTERS,
                        message = "CODE 128 supports standard printable ASCII characters only"
                    )
                } else {
                    BarcodeValidationResult(isValid = true)
                }
            }

            StudioBarcodeFormat.CODE_39 -> {
                val allowedExtra = setOf('-', '.', ' ', '$', '/', '+', '%')
                if (input.length > 40) {
                    BarcodeValidationResult(
                        isValid = false,
                        error = BarcodeValidationError.TOO_LONG,
                        message = "CODE 39 supports up to 40 characters"
                    )
                } else if (input.any { it in 'a'..'z' }) {
                    BarcodeValidationResult(
                        isValid = false,
                        error = BarcodeValidationError.INVALID_CHARACTERS,
                        message = "CODE 39 requires uppercase A-Z, digits 0-9, or - . $ / + %"
                    )
                } else if (!input.all { it in 'A'..'Z' || it in '0'..'9' || it in allowedExtra }) {
                    BarcodeValidationResult(
                        isValid = false,
                        error = BarcodeValidationError.INVALID_CHARACTERS,
                        message = "CODE 39 allows only A-Z, 0-9, space, and - . $ / + %"
                    )
                } else {
                    BarcodeValidationResult(isValid = true)
                }
            }

            StudioBarcodeFormat.EAN_13 -> {
                if (!input.all { it in '0'..'9' }) {
                    return BarcodeValidationResult(
                        isValid = false,
                        error = BarcodeValidationError.INVALID_CHARACTERS,
                        message = "EAN-13 accepts digits 0-9 only"
                    )
                }
                if (input.length == 12) {
                    val check = computeEan13CheckDigit(input)
                    return BarcodeValidationResult(
                        isValid = false,
                        error = BarcodeValidationError.INVALID_LENGTH,
                        message = "12 digits entered. Expected EAN-13 check digit is '$check' (complete: $input$check).",
                        suggestedCheckDigit = check,
                        suggestedCompleteCode = check?.let { "$input$it" }
                    )
                }
                if (input.length != 13) {
                    return BarcodeValidationResult(
                        isValid = false,
                        error = BarcodeValidationError.INVALID_LENGTH,
                        message = "EAN-13 requires exactly 13 digits (currently ${input.length})"
                    )
                }
                val expectedCheck = computeEan13CheckDigit(input.substring(0, 12))
                if (expectedCheck != input[12]) {
                    return BarcodeValidationResult(
                        isValid = false,
                        error = BarcodeValidationError.INVALID_CHECKSUM,
                        message = "Invalid EAN-13 check digit '${input[12]}'. Expected '$expectedCheck' for prefix ${input.substring(0, 12)}.",
                        suggestedCheckDigit = expectedCheck,
                        suggestedCompleteCode = expectedCheck?.let { "${input.substring(0, 12)}$it" }
                    )
                }
                BarcodeValidationResult(isValid = true)
            }

            StudioBarcodeFormat.UPC_A -> {
                if (!input.all { it in '0'..'9' }) {
                    return BarcodeValidationResult(
                        isValid = false,
                        error = BarcodeValidationError.INVALID_CHARACTERS,
                        message = "UPC-A accepts digits 0-9 only"
                    )
                }
                if (input.length == 11) {
                    val check = computeUpcACheckDigit(input)
                    return BarcodeValidationResult(
                        isValid = false,
                        error = BarcodeValidationError.INVALID_LENGTH,
                        message = "11 digits entered. Expected UPC-A check digit is '$check' (complete: $input$check).",
                        suggestedCheckDigit = check,
                        suggestedCompleteCode = check?.let { "$input$it" }
                    )
                }
                if (input.length != 12) {
                    return BarcodeValidationResult(
                        isValid = false,
                        error = BarcodeValidationError.INVALID_LENGTH,
                        message = "UPC-A requires exactly 12 digits (currently ${input.length})"
                    )
                }
                val expectedCheck = computeUpcACheckDigit(input.substring(0, 11))
                if (expectedCheck != input[11]) {
                    return BarcodeValidationResult(
                        isValid = false,
                        error = BarcodeValidationError.INVALID_CHECKSUM,
                        message = "Invalid UPC-A check digit '${input[11]}'. Expected '$expectedCheck' for prefix ${input.substring(0, 11)}.",
                        suggestedCheckDigit = expectedCheck,
                        suggestedCompleteCode = expectedCheck?.let { "${input.substring(0, 11)}$it" }
                    )
                }
                BarcodeValidationResult(isValid = true)
            }
        }
    }

    fun calculateContrastRatio(foreground: Int, background: Int = Color.WHITE): Double {
        val l1 = relativeLuminance(foreground)
        val l2 = relativeLuminance(background)
        val lighter = max(l1, l2)
        val darker = min(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    private fun relativeLuminance(color: Int): Double {
        fun channel(c: Int): Double {
            val s = (c and 0xFF) / 255.0
            return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
        }
        val r = channel(Color.red(color))
        val g = channel(Color.green(color))
        val b = channel(Color.blue(color))
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    fun encodeMatrix(
        format: StudioBarcodeFormat,
        content: String,
        widthPx: Int,
        heightPx: Int,
        quietZoneMargin: Int = if (format.isOneDimensional) 12 else 2
    ): Result<BitMatrix> {
        val payload = if (format == StudioBarcodeFormat.QR_CODE) content else content.trim()
        val validation = validateInput(format, payload)
        if (!validation.isValid) {
            return Result.failure(IllegalArgumentException(validation.message ?: "Invalid barcode input"))
        }
        return runCatching {
            val hints = mapOf(
                EncodeHintType.MARGIN to quietZoneMargin.coerceIn(0, 24)
            )
            MultiFormatWriter().encode(
                payload,
                format.zxingFormat,
                widthPx.coerceAtLeast(120),
                heightPx.coerceAtLeast(80),
                hints
            )
        }
    }

    fun generateBitmap(
        format: StudioBarcodeFormat,
        content: String,
        foregroundColor: Int = Color.BLACK,
        backgroundColor: Int = Color.WHITE,
        quietZonePx: Int = 28,
        includeHumanReadableText: Boolean = format.isOneDimensional
    ): Result<Bitmap> {
        val matrixWidth = if (format.isOneDimensional) 880 else 512
        val matrixHeight = if (format.isOneDimensional) 260 else 512
        val quietMarginHint = if (format.isOneDimensional) 8 else 2

        val matrixResult = encodeMatrix(
            format = format,
            content = content,
            widthPx = matrixWidth,
            heightPx = matrixHeight,
            quietZoneMargin = quietMarginHint
        )
        if (matrixResult.isFailure) {
            return Result.failure(matrixResult.exceptionOrNull() ?: IllegalStateException("Barcode encoding failed"))
        }
        val matrix = matrixResult.getOrThrow()

        return runCatching {
            val labelSpace = if (includeHumanReadableText && format.isOneDimensional) 54 else 0
            val pad = quietZonePx.coerceIn(8, 64)
            val totalWidth = matrix.width + pad * 2
            val totalHeight = matrix.height + pad * 2 + labelSpace

            val bitmap = Bitmap.createBitmap(totalWidth, totalHeight, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(backgroundColor)

            val pixels = IntArray(matrix.width * matrix.height)
            for (y in 0 until matrix.height) {
                val offset = y * matrix.width
                for (x in 0 until matrix.width) {
                    pixels[offset + x] = if (matrix[x, y]) foregroundColor else backgroundColor
                }
            }
            bitmap.setPixels(pixels, 0, matrix.width, pad, pad, matrix.width, matrix.height)

            if (includeHumanReadableText && format.isOneDimensional) {
                val canvas = Canvas(bitmap)
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = foregroundColor
                    textSize = 32f
                    typeface = Typeface.MONOSPACE
                    textAlign = Paint.Align.CENTER
                }
                val textY = pad + matrix.height + 38f
                canvas.drawText(content.trim(), totalWidth / 2f, textY, paint)
            }

            bitmap
        }
    }
}
