package com.alaminitbd.onecreatorsoft.ui.toolbox

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.Result as ZxingResult
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import java.util.EnumMap

data class ScanDecodeResult(
    val rawText: String,
    val format: StudioBarcodeFormat,
    val detectedAtMs: Long = System.currentTimeMillis()
)

enum class ScannedPayloadKind {
    SAFE_WEB_URL,
    UNSAFE_OR_BLOCKED_URI,
    WIFI_CONFIG,
    ONE_D_PRODUCT_OR_CODE,
    PLAIN_TEXT
}

data class ScannedWifiInfo(
    val ssid: String,
    val encryptionType: String,
    val password: String,
    val hidden: Boolean
)

data class ClassifiedScanPayload(
    val kind: ScannedPayloadKind,
    val displayText: String,
    val safeLaunchUrl: String? = null,
    val blockedReason: String? = null,
    val wifiInfo: ScannedWifiInfo? = null
)

object QrScanActionSafety {

    private val blockedSchemes = setOf(
        "javascript", "file", "content", "intent", "data", "vbscript", "android-app"
    )

    fun classify(rawText: String, format: StudioBarcodeFormat): ClassifiedScanPayload {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) {
            return ClassifiedScanPayload(
                kind = ScannedPayloadKind.PLAIN_TEXT,
                displayText = ""
            )
        }

        if (format.isOneDimensional) {
            return ClassifiedScanPayload(
                kind = ScannedPayloadKind.ONE_D_PRODUCT_OR_CODE,
                displayText = trimmed
            )
        }

        if (trimmed.startsWith("WIFI:", ignoreCase = true)) {
            val wifi = parseWifiPayload(trimmed)
            if (wifi != null) {
                return ClassifiedScanPayload(
                    kind = ScannedPayloadKind.WIFI_CONFIG,
                    displayText = trimmed,
                    wifiInfo = wifi
                )
            }
        }

        val schemeMatch = Regex("""^([a-zA-Z][a-zA-Z0-9+.-]*):""").find(trimmed)
        if (schemeMatch != null) {
            val scheme = schemeMatch.groupValues[1].lowercase()
            if (scheme == "http" || scheme == "https") {
                val parsed = runCatching { Uri.parse(trimmed) }.getOrNull()
                val host = parsed?.host
                return if (!host.isNullOrBlank()) {
                    ClassifiedScanPayload(
                        kind = ScannedPayloadKind.SAFE_WEB_URL,
                        displayText = trimmed,
                        safeLaunchUrl = trimmed
                    )
                } else {
                    ClassifiedScanPayload(
                        kind = ScannedPayloadKind.UNSAFE_OR_BLOCKED_URI,
                        displayText = trimmed,
                        blockedReason = "URL is missing a valid host."
                    )
                }
            }
            if (scheme in blockedSchemes) {
                return ClassifiedScanPayload(
                    kind = ScannedPayloadKind.UNSAFE_OR_BLOCKED_URI,
                    displayText = trimmed,
                    blockedReason = "Blocked unsafe URI scheme: $scheme"
                )
            }
            return ClassifiedScanPayload(
                kind = ScannedPayloadKind.UNSAFE_OR_BLOCKED_URI,
                displayText = trimmed,
                blockedReason = "External scheme '$scheme:' requires manual inspection and is not launched automatically."
            )
        }

        return ClassifiedScanPayload(
            kind = ScannedPayloadKind.PLAIN_TEXT,
            displayText = trimmed
        )
    }

    fun parseWifiPayload(payload: String): ScannedWifiInfo? {
        if (!payload.startsWith("WIFI:", ignoreCase = true)) return null
        val body = payload.removePrefix("WIFI:").removePrefix("wifi:")
        val fields = mutableMapOf<String, String>()
        val token = StringBuilder()
        var currentKey: String? = null
        var escaped = false

        var i = 0
        while (i < body.length) {
            val ch = body[i]
            if (escaped) {
                token.append(ch)
                escaped = false
            } else if (ch == '\\') {
                escaped = true
            } else if (ch == ':' && currentKey == null) {
                currentKey = token.toString().uppercase()
                token.clear()
            } else if (ch == ';') {
                if (currentKey != null) {
                    fields[currentKey] = token.toString()
                    currentKey = null
                }
                token.clear()
            } else {
                token.append(ch)
            }
            i++
        }
        val ssid = fields["S"].orEmpty()
        val type = fields["T"].orEmpty().ifBlank { "Open" }
        val pass = fields["P"].orEmpty()
        val hidden = fields["H"].equals("true", ignoreCase = true)
        if (ssid.isBlank() && pass.isBlank()) return null
        return ScannedWifiInfo(ssid = ssid, encryptionType = type, password = pass, hidden = hidden)
    }
}

class ScanDuplicateFilter(private val cooldownMs: Long = 2500L) {
    private var lastText: String? = null
    private var lastFormat: StudioBarcodeFormat? = null
    private var lastAcceptedAtMs: Long = 0L

    @Synchronized
    fun shouldAccept(result: ScanDecodeResult, nowMs: Long = result.detectedAtMs): Boolean {
        val isSame = result.rawText == lastText && result.format == lastFormat
        if (isSame && (nowMs - lastAcceptedAtMs) < cooldownMs) {
            return false
        }
        lastText = result.rawText
        lastFormat = result.format
        lastAcceptedAtMs = nowMs
        return true
    }

    @Synchronized
    fun reset() {
        lastText = null
        lastFormat = null
        lastAcceptedAtMs = 0L
    }
}

object ZxingBarcodeDecoder {

    val supportedFormats: List<BarcodeFormat> = listOf(
        BarcodeFormat.QR_CODE,
        BarcodeFormat.CODE_128,
        BarcodeFormat.CODE_39,
        BarcodeFormat.EAN_13,
        BarcodeFormat.UPC_A
    )

    private fun createReader(tryHarder: Boolean): MultiFormatReader {
        val hints = EnumMap<DecodeHintType, Any>(DecodeHintType::class.java).apply {
            put(DecodeHintType.POSSIBLE_FORMATS, supportedFormats)
            put(DecodeHintType.TRY_HARDER, tryHarder)
        }
        return MultiFormatReader().apply { setHints(hints) }
    }

    fun mapFormat(zxingFormat: BarcodeFormat): StudioBarcodeFormat? {
        return when (zxingFormat) {
            BarcodeFormat.QR_CODE -> StudioBarcodeFormat.QR_CODE
            BarcodeFormat.CODE_128 -> StudioBarcodeFormat.CODE_128
            BarcodeFormat.CODE_39 -> StudioBarcodeFormat.CODE_39
            BarcodeFormat.EAN_13 -> StudioBarcodeFormat.EAN_13
            BarcodeFormat.UPC_A -> StudioBarcodeFormat.UPC_A
            else -> null
        }
    }

    fun decodeBitmap(bitmap: Bitmap): ScanDecodeResult? {
        val scaled = if (maxOf(bitmap.width, bitmap.height) > 1280) {
            val scale = 1280f / maxOf(bitmap.width, bitmap.height).toFloat()
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).toInt().coerceAtLeast(1),
                (bitmap.height * scale).toInt().coerceAtLeast(1),
                true
            )
        } else {
            bitmap
        }

        return try {
            val width = scaled.width
            val height = scaled.height
            val pixels = IntArray(width * height)
            scaled.getPixels(pixels, 0, width, 0, 0, width, height)
            val source = RGBLuminanceSource(width, height, pixels)
            decodeLuminanceSource(source, tryHarder = true)
        } catch (_: Exception) {
            null
        } finally {
            if (scaled !== bitmap && !scaled.isRecycled) {
                scaled.recycle()
            }
        }
    }

    fun decodeUri(context: Context, uri: Uri): Result<ScanDecodeResult?> {
        return runCatching {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }
            if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) {
                throw IllegalArgumentException("Selected file is not a valid image")
            }

            var inSample = 1
            while ((boundsOpts.outWidth / inSample) > 1600 || (boundsOpts.outHeight / inSample) > 1600) {
                inSample *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = inSample }
            val rawBitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: throw IllegalStateException("Unable to open image stream")

            try {
                decodeBitmap(rawBitmap)
            } finally {
                if (!rawBitmap.isRecycled) rawBitmap.recycle()
            }
        }
    }

    fun decodeYuvPlane(
        yData: ByteArray,
        rowStride: Int,
        width: Int,
        height: Int
    ): ScanDecodeResult? {
        if (width <= 0 || height <= 0 || rowStride < width) return null
        val compact = ByteArray(width * height)
        for (row in 0 until height) {
            val srcOffset = row * rowStride
            if (srcOffset + width <= yData.size) {
                System.arraycopy(yData, srcOffset, compact, row * width, width)
            }
        }

        val source = PlanarYUVLuminanceSource(
            compact,
            width,
            height,
            0,
            0,
            width,
            height,
            false
        )
        return decodeLuminanceSource(source, tryHarder = false)
    }

    private fun decodeLuminanceSource(
        source: com.google.zxing.LuminanceSource,
        tryHarder: Boolean
    ): ScanDecodeResult? {
        val reader = createReader(tryHarder = tryHarder)
        var decoded: ZxingResult? = runCatching {
            reader.decodeWithState(BinaryBitmap(HybridBinarizer(source)))
        }.getOrNull() ?: runCatching {
            reader.reset()
            reader.decodeWithState(BinaryBitmap(GlobalHistogramBinarizer(source)))
        }.getOrNull()
        reader.reset()

        if (decoded == null && !tryHarder) {
            val harderReader = createReader(tryHarder = true)
            decoded = runCatching {
                harderReader.decodeWithState(BinaryBitmap(GlobalHistogramBinarizer(source)))
            }.getOrNull() ?: runCatching {
                harderReader.reset()
                harderReader.decodeWithState(BinaryBitmap(HybridBinarizer(source)))
            }.getOrNull()
            harderReader.reset()
        }

        if (decoded == null) return null
        val mappedFormat = mapFormat(decoded.barcodeFormat) ?: return null
        return ScanDecodeResult(
            rawText = decoded.text.orEmpty(),
            format = mappedFormat
        )
    }
}

class CameraXBarcodeAnalyzer(
    private val duplicateFilter: ScanDuplicateFilter,
    private val isScanningPaused: () -> Boolean,
    private val onDecoded: (ScanDecodeResult) -> Unit
) : ImageAnalysis.Analyzer {

    override fun analyze(image: ImageProxy) {
        try {
            if (isScanningPaused()) return
            val yPlane = image.planes.firstOrNull() ?: return
            val buffer = yPlane.buffer
            val bytes = ByteArray(buffer.remaining())
            buffer.get(bytes)

            val decoded = ZxingBarcodeDecoder.decodeYuvPlane(
                yData = bytes,
                rowStride = yPlane.rowStride,
                width = image.width,
                height = image.height
            )
            if (decoded != null && duplicateFilter.shouldAccept(decoded)) {
                onDecoded(decoded)
            }
        } catch (t: Throwable) {
            Log.w("CameraXBarcodeAnalyzer", "Frame decode skipped: ${t.message}")
        } finally {
            image.close()
        }
    }
}
