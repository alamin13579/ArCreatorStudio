package com.alaminitbd.onecreatorsoft.ui.design

import android.graphics.Color
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import kotlin.math.roundToInt

enum class DesignStudioMode(val routeKey: String) {
    THUMBNAIL("thumbnail"),
    GRAPHICS("graphics_studio"),
    PRINT("print_studio")
}

enum class PhysicalUnit(val label: String) {
    PX("px"),
    MM("mm"),
    INCH("in")
}

enum class DesignBackgroundType {
    SOLID,
    LINEAR_GRADIENT,
    RADIAL_GRADIENT,
    TRANSPARENT
}

enum class DesignVectorShape {
    RECTANGLE,
    ROUNDED_RECT,
    CIRCLE,
    ARROW,
    BADGE,
    BURST
}

enum class DesignTextAlignment {
    START,
    CENTER,
    END
}

enum class DesignExportFormat(val extension: String, val mimeType: String) {
    PNG("png", "image/png"),
    JPG("jpg", "image/jpeg"),
    PDF("pdf", "application/pdf")
}

data class DesignPreset(
    val id: String,
    val mode: DesignStudioMode,
    val titleKey: String,
    val fallbackTitle: String,
    val subtitle: String,
    val widthPx: Int,
    val heightPx: Int,
    val physicalWidth: Float = widthPx.toFloat(),
    val physicalHeight: Float = heightPx.toFloat(),
    val unit: PhysicalUnit = PhysicalUnit.PX,
    val dpi: Int = 72,
    val defaultTransparent: Boolean = false
)

object DesignMeasurementMath {
    const val MIN_CANVAS_PX = 64
    const val MAX_CANVAS_PX = 4096

    fun physicalToPixels(value: Float, unit: PhysicalUnit, dpi: Int): Int {
        val safeDpi = dpi.coerceIn(72, 600)
        val px = when (unit) {
            PhysicalUnit.PX -> value
            PhysicalUnit.INCH -> value * safeDpi
            PhysicalUnit.MM -> (value / 25.4f) * safeDpi
        }
        return px.roundToInt().coerceIn(MIN_CANVAS_PX, MAX_CANVAS_PX)
    }

    /**
     * Converts 300-DPI / custom-DPI physical print dimensions to standard PDF PostScript points (1/72 inch).
     */
    fun toPdfPoints(presetWidthPx: Int, physicalValue: Float, unit: PhysicalUnit): Int {
        val pts = when (unit) {
            PhysicalUnit.INCH -> physicalValue * 72f
            PhysicalUnit.MM -> (physicalValue / 25.4f) * 72f
            PhysicalUnit.PX -> (presetWidthPx / 300f) * 72f
        }
        return pts.roundToInt().coerceIn(72, 4000)
    }
}

data class DesignBackgroundSpec(
    val type: DesignBackgroundType = DesignBackgroundType.LINEAR_GRADIENT,
    val primaryColorArgb: Long = 0xFF0F172A,
    val secondaryColorArgb: Long = 0xFF1E3A8A,
    val gradientAngleDeg: Float = 135f
)

data class DesignImageAdjustments(
    val brightness: Float = 0f,     // -0.5f .. 0.5f
    val contrast: Float = 1f,       // 0.5f .. 2.0f
    val saturation: Float = 1f,     // 0f .. 2.0f
    val vignette: Float = 0f,       // 0f .. 1f
    val blurRadius: Float = 0f,     // 0f .. 24f
    val tintColorArgb: Long = 0xFF38BDF8,
    val tintAlpha: Float = 0f       // 0f .. 0.65f
)

sealed class DesignLayer {
    abstract val id: String
    abstract val name: String
    abstract val xNorm: Float          // center X in 0f..1f canvas coordinates
    abstract val yNorm: Float          // center Y in 0f..1f canvas coordinates
    abstract val widthNorm: Float      // width fraction 0.05f..1.5f
    abstract val heightNorm: Float     // height fraction 0.05f..1.5f
    abstract val rotationDeg: Float
    abstract val opacity: Float
    abstract val isLocked: Boolean
    abstract val isVisible: Boolean

    data class TextLayer(
        override val id: String = UUID.randomUUID().toString(),
        override val name: String = "Text",
        override val xNorm: Float = 0.5f,
        override val yNorm: Float = 0.5f,
        override val widthNorm: Float = 0.72f,
        override val heightNorm: Float = 0.22f,
        override val rotationDeg: Float = 0f,
        override val opacity: Float = 1f,
        override val isLocked: Boolean = false,
        override val isVisible: Boolean = true,
        val text: String = "CREATOR TITLE",
        val fontSizeNormalized: Float = 0.085f, // relative to min(canvasW, canvasH)
        val isBold: Boolean = true,
        val isItalic: Boolean = false,
        val alignment: DesignTextAlignment = DesignTextAlignment.CENTER,
        val letterSpacingEm: Float = 0.02f,
        val textColorArgb: Long = 0xFFFFFFFF,
        val bgHighlightArgb: Long = 0x00000000,
        val strokeColorArgb: Long = 0xFF000000,
        val strokeWidthNorm: Float = 0.004f,
        val shadowColorArgb: Long = 0xAA000000,
        val shadowRadiusNorm: Float = 0.012f
    ) : DesignLayer()

    data class ShapeLayer(
        override val id: String = UUID.randomUUID().toString(),
        override val name: String = "Shape",
        override val xNorm: Float = 0.5f,
        override val yNorm: Float = 0.5f,
        override val widthNorm: Float = 0.28f,
        override val heightNorm: Float = 0.22f,
        override val rotationDeg: Float = 0f,
        override val opacity: Float = 1f,
        override val isLocked: Boolean = false,
        override val isVisible: Boolean = true,
        val shape: DesignVectorShape = DesignVectorShape.ROUNDED_RECT,
        val fillColorArgb: Long = 0xFF38BDF8,
        val strokeColorArgb: Long = 0xFFFFFFFF,
        val strokeWidthNorm: Float = 0.004f,
        val cornerRadiusRatio: Float = 0.18f
    ) : DesignLayer()

    data class ImageLayer(
        override val id: String = UUID.randomUUID().toString(),
        override val name: String = "Image",
        override val xNorm: Float = 0.5f,
        override val yNorm: Float = 0.5f,
        override val widthNorm: Float = 0.55f,
        override val heightNorm: Float = 0.55f,
        override val rotationDeg: Float = 0f,
        override val opacity: Float = 1f,
        override val isLocked: Boolean = false,
        override val isVisible: Boolean = true,
        val imageUri: String,
        val isVideoFrame: Boolean = false,
        val isTransparentAsset: Boolean = false,
        val adjustments: DesignImageAdjustments = DesignImageAdjustments()
    ) : DesignLayer()

    data class BarcodeLayer(
        override val id: String = UUID.randomUUID().toString(),
        override val name: String = "QR / Barcode",
        override val xNorm: Float = 0.8f,
        override val yNorm: Float = 0.78f,
        override val widthNorm: Float = 0.22f,
        override val heightNorm: Float = 0.22f,
        override val rotationDeg: Float = 0f,
        override val opacity: Float = 1f,
        override val isLocked: Boolean = false,
        override val isVisible: Boolean = true,
        val formatName: String = "QR_CODE",
        val payload: String = "https://arcreator.studio",
        val foregroundArgb: Long = 0xFF000000,
        val backgroundArgb: Long = 0xFFFFFFFF,
        val includeHumanReadableText: Boolean = true
    ) : DesignLayer()
}

data class DesignGuideOptions(
    val showRuleOfThirds: Boolean = false,
    val showSafeArea: Boolean = true,
    val showCenterGuides: Boolean = true,
    val showPrintGuides: Boolean = true,
    val snapToCenter: Boolean = true
)

data class DesignDocumentState(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "Untitled Design",
    val mode: DesignStudioMode = DesignStudioMode.THUMBNAIL,
    val presetId: String = "thumb_yt_hd",
    val widthPx: Int = 1280,
    val heightPx: Int = 720,
    val physicalWidth: Float = 1280f,
    val physicalHeight: Float = 720f,
    val physicalUnit: PhysicalUnit = PhysicalUnit.PX,
    val dpi: Int = 72,
    val bleedRatio: Float = 0.025f,
    val safeMarginRatio: Float = 0.06f,
    val background: DesignBackgroundSpec = DesignBackgroundSpec(),
    val layers: List<DesignLayer> = emptyList(),
    val updatedAt: Long = System.currentTimeMillis()
)

fun DesignLayer.copyWithGeometry(
    xNorm: Float = this.xNorm,
    yNorm: Float = this.yNorm,
    widthNorm: Float = this.widthNorm,
    heightNorm: Float = this.heightNorm,
    rotationDeg: Float = this.rotationDeg,
    opacity: Float = this.opacity,
    isLocked: Boolean = this.isLocked,
    isVisible: Boolean = this.isVisible,
    name: String = this.name
): DesignLayer {
    val cx = xNorm.coerceIn(0.02f, 0.98f)
    val cy = yNorm.coerceIn(0.02f, 0.98f)
    val cw = widthNorm.coerceIn(0.05f, 1.5f)
    val ch = heightNorm.coerceIn(0.05f, 1.5f)
    val cop = opacity.coerceIn(0.05f, 1f)
    return when (this) {
        is DesignLayer.TextLayer -> copy(
            name = name, xNorm = cx, yNorm = cy, widthNorm = cw, heightNorm = ch,
            rotationDeg = rotationDeg, opacity = cop, isLocked = isLocked, isVisible = isVisible
        )
        is DesignLayer.ShapeLayer -> copy(
            name = name, xNorm = cx, yNorm = cy, widthNorm = cw, heightNorm = ch,
            rotationDeg = rotationDeg, opacity = cop, isLocked = isLocked, isVisible = isVisible
        )
        is DesignLayer.ImageLayer -> copy(
            name = name, xNorm = cx, yNorm = cy, widthNorm = cw, heightNorm = ch,
            rotationDeg = rotationDeg, opacity = cop, isLocked = isLocked, isVisible = isVisible
        )
        is DesignLayer.BarcodeLayer -> copy(
            name = name, xNorm = cx, yNorm = cy, widthNorm = cw, heightNorm = ch,
            rotationDeg = rotationDeg, opacity = cop, isLocked = isLocked, isVisible = isVisible
        )
    }
}

fun DesignLayer.duplicateWithFreshId(): DesignLayer {
    val newId = UUID.randomUUID().toString()
    val nx = (xNorm + 0.04f).coerceAtMost(0.94f)
    val ny = (yNorm + 0.04f).coerceAtMost(0.94f)
    return when (this) {
        is DesignLayer.TextLayer -> copy(id = newId, name = "$name Copy", xNorm = nx, yNorm = ny, isLocked = false)
        is DesignLayer.ShapeLayer -> copy(id = newId, name = "$name Copy", xNorm = nx, yNorm = ny, isLocked = false)
        is DesignLayer.ImageLayer -> copy(id = newId, name = "$name Copy", xNorm = nx, yNorm = ny, isLocked = false)
        is DesignLayer.BarcodeLayer -> copy(id = newId, name = "$name Copy", xNorm = nx, yNorm = ny, isLocked = false)
    }
}

fun Long.toAndroidColorInt(): Int = this.toInt()

object DesignDocumentCodec {

    fun encode(doc: DesignDocumentState): String {
        val root = JSONObject().apply {
            put("id", doc.id)
            put("title", doc.title)
            put("mode", doc.mode.name)
            put("presetId", doc.presetId)
            put("widthPx", doc.widthPx)
            put("heightPx", doc.heightPx)
            put("physicalWidth", doc.physicalWidth.toDouble())
            put("physicalHeight", doc.physicalHeight.toDouble())
            put("physicalUnit", doc.physicalUnit.name)
            put("dpi", doc.dpi)
            put("bleedRatio", doc.bleedRatio.toDouble())
            put("safeMarginRatio", doc.safeMarginRatio.toDouble())
            put("updatedAt", doc.updatedAt)
            put("background", JSONObject().apply {
                put("type", doc.background.type.name)
                put("primaryColorArgb", doc.background.primaryColorArgb)
                put("secondaryColorArgb", doc.background.secondaryColorArgb)
                put("gradientAngleDeg", doc.background.gradientAngleDeg.toDouble())
            })
            val arr = JSONArray()
            doc.layers.forEach { layer -> arr.put(encodeLayer(layer)) }
            put("layers", arr)
        }
        return root.toString()
    }

    fun decode(rawJson: String): Result<DesignDocumentState> {
        if (rawJson.isBlank()) {
            return Result.failure(IllegalArgumentException("Empty design JSON"))
        }
        return runCatching {
            val obj = JSONObject(rawJson)
            val mode = runCatching { DesignStudioMode.valueOf(obj.getString("mode")) }
                .getOrDefault(DesignStudioMode.THUMBNAIL)
            val unit = runCatching { PhysicalUnit.valueOf(obj.optString("physicalUnit", "PX")) }
                .getOrDefault(PhysicalUnit.PX)

            val bgObj = obj.optJSONObject("background")
            val bg = if (bgObj != null) {
                DesignBackgroundSpec(
                    type = runCatching { DesignBackgroundType.valueOf(bgObj.optString("type")) }
                        .getOrDefault(DesignBackgroundType.SOLID),
                    primaryColorArgb = bgObj.optLong("primaryColorArgb", 0xFF0F172A),
                    secondaryColorArgb = bgObj.optLong("secondaryColorArgb", 0xFF1E3A8A),
                    gradientAngleDeg = bgObj.optDouble("gradientAngleDeg", 135.0).toFloat()
                )
            } else DesignBackgroundSpec()

            val layersArr = obj.optJSONArray("layers") ?: JSONArray()
            val layers = buildList {
                for (i in 0 until layersArr.length()) {
                    val item = layersArr.optJSONObject(i) ?: continue
                    decodeLayer(item)?.let { add(it) }
                }
            }

            DesignDocumentState(
                id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                title = obj.optString("title", "Untitled Design"),
                mode = mode,
                presetId = obj.optString("presetId", "thumb_yt_hd"),
                widthPx = obj.optInt("widthPx", 1280).coerceIn(DesignMeasurementMath.MIN_CANVAS_PX, DesignMeasurementMath.MAX_CANVAS_PX),
                heightPx = obj.optInt("heightPx", 720).coerceIn(DesignMeasurementMath.MIN_CANVAS_PX, DesignMeasurementMath.MAX_CANVAS_PX),
                physicalWidth = obj.optDouble("physicalWidth", 1280.0).toFloat(),
                physicalHeight = obj.optDouble("physicalHeight", 720.0).toFloat(),
                physicalUnit = unit,
                dpi = obj.optInt("dpi", 72).coerceIn(72, 600),
                bleedRatio = obj.optDouble("bleedRatio", 0.025).toFloat(),
                safeMarginRatio = obj.optDouble("safeMarginRatio", 0.06).toFloat(),
                background = bg,
                layers = layers,
                updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())
            )
        }
    }

    private fun encodeLayer(layer: DesignLayer): JSONObject {
        val base = JSONObject().apply {
            put("id", layer.id)
            put("name", layer.name)
            put("xNorm", layer.xNorm.toDouble())
            put("yNorm", layer.yNorm.toDouble())
            put("widthNorm", layer.widthNorm.toDouble())
            put("heightNorm", layer.heightNorm.toDouble())
            put("rotationDeg", layer.rotationDeg.toDouble())
            put("opacity", layer.opacity.toDouble())
            put("isLocked", layer.isLocked)
            put("isVisible", layer.isVisible)
        }
        when (layer) {
            is DesignLayer.TextLayer -> {
                base.put("kind", "text")
                base.put("text", layer.text)
                base.put("fontSizeNormalized", layer.fontSizeNormalized.toDouble())
                base.put("isBold", layer.isBold)
                base.put("isItalic", layer.isItalic)
                base.put("alignment", layer.alignment.name)
                base.put("letterSpacingEm", layer.letterSpacingEm.toDouble())
                base.put("textColorArgb", layer.textColorArgb)
                base.put("bgHighlightArgb", layer.bgHighlightArgb)
                base.put("strokeColorArgb", layer.strokeColorArgb)
                base.put("strokeWidthNorm", layer.strokeWidthNorm.toDouble())
                base.put("shadowColorArgb", layer.shadowColorArgb)
                base.put("shadowRadiusNorm", layer.shadowRadiusNorm.toDouble())
            }
            is DesignLayer.ShapeLayer -> {
                base.put("kind", "shape")
                base.put("shape", layer.shape.name)
                base.put("fillColorArgb", layer.fillColorArgb)
                base.put("strokeColorArgb", layer.strokeColorArgb)
                base.put("strokeWidthNorm", layer.strokeWidthNorm.toDouble())
                base.put("cornerRadiusRatio", layer.cornerRadiusRatio.toDouble())
            }
            is DesignLayer.ImageLayer -> {
                base.put("kind", "image")
                base.put("imageUri", layer.imageUri)
                base.put("isVideoFrame", layer.isVideoFrame)
                base.put("isTransparentAsset", layer.isTransparentAsset)
                base.put("adjustments", JSONObject().apply {
                    put("brightness", layer.adjustments.brightness.toDouble())
                    put("contrast", layer.adjustments.contrast.toDouble())
                    put("saturation", layer.adjustments.saturation.toDouble())
                    put("vignette", layer.adjustments.vignette.toDouble())
                    put("blurRadius", layer.adjustments.blurRadius.toDouble())
                    put("tintColorArgb", layer.adjustments.tintColorArgb)
                    put("tintAlpha", layer.adjustments.tintAlpha.toDouble())
                })
            }
            is DesignLayer.BarcodeLayer -> {
                base.put("kind", "barcode")
                base.put("formatName", layer.formatName)
                base.put("payload", layer.payload)
                base.put("foregroundArgb", layer.foregroundArgb)
                base.put("backgroundArgb", layer.backgroundArgb)
                base.put("includeHumanReadableText", layer.includeHumanReadableText)
            }
        }
        return base
    }

    private fun decodeLayer(obj: JSONObject): DesignLayer? {
        val kind = obj.optString("kind")
        val id = obj.optString("id").ifBlank { UUID.randomUUID().toString() }
        val name = obj.optString("name", kind)
        val x = obj.optDouble("xNorm", 0.5).toFloat()
        val y = obj.optDouble("yNorm", 0.5).toFloat()
        val w = obj.optDouble("widthNorm", 0.4).toFloat()
        val h = obj.optDouble("heightNorm", 0.3).toFloat()
        val rot = obj.optDouble("rotationDeg", 0.0).toFloat()
        val op = obj.optDouble("opacity", 1.0).toFloat()
        val locked = obj.optBoolean("isLocked", false)
        val visible = obj.optBoolean("isVisible", true)

        return when (kind) {
            "text" -> DesignLayer.TextLayer(
                id = id, name = name, xNorm = x, yNorm = y, widthNorm = w, heightNorm = h,
                rotationDeg = rot, opacity = op, isLocked = locked, isVisible = visible,
                text = obj.optString("text", ""),
                fontSizeNormalized = obj.optDouble("fontSizeNormalized", 0.08).toFloat(),
                isBold = obj.optBoolean("isBold", true),
                isItalic = obj.optBoolean("isItalic", false),
                alignment = runCatching { DesignTextAlignment.valueOf(obj.optString("alignment")) }
                    .getOrDefault(DesignTextAlignment.CENTER),
                letterSpacingEm = obj.optDouble("letterSpacingEm", 0.0).toFloat(),
                textColorArgb = obj.optLong("textColorArgb", 0xFFFFFFFF),
                bgHighlightArgb = obj.optLong("bgHighlightArgb", 0x00000000),
                strokeColorArgb = obj.optLong("strokeColorArgb", 0xFF000000),
                strokeWidthNorm = obj.optDouble("strokeWidthNorm", 0.004).toFloat(),
                shadowColorArgb = obj.optLong("shadowColorArgb", 0xAA000000),
                shadowRadiusNorm = obj.optDouble("shadowRadiusNorm", 0.012).toFloat()
            )
            "shape" -> DesignLayer.ShapeLayer(
                id = id, name = name, xNorm = x, yNorm = y, widthNorm = w, heightNorm = h,
                rotationDeg = rot, opacity = op, isLocked = locked, isVisible = visible,
                shape = runCatching { DesignVectorShape.valueOf(obj.optString("shape")) }
                    .getOrDefault(DesignVectorShape.ROUNDED_RECT),
                fillColorArgb = obj.optLong("fillColorArgb", 0xFF38BDF8),
                strokeColorArgb = obj.optLong("strokeColorArgb", 0xFFFFFFFF),
                strokeWidthNorm = obj.optDouble("strokeWidthNorm", 0.004).toFloat(),
                cornerRadiusRatio = obj.optDouble("cornerRadiusRatio", 0.18).toFloat()
            )
            "image" -> {
                val adjObj = obj.optJSONObject("adjustments")
                val adj = if (adjObj != null) {
                    DesignImageAdjustments(
                        brightness = adjObj.optDouble("brightness", 0.0).toFloat(),
                        contrast = adjObj.optDouble("contrast", 1.0).toFloat(),
                        saturation = adjObj.optDouble("saturation", 1.0).toFloat(),
                        vignette = adjObj.optDouble("vignette", 0.0).toFloat(),
                        blurRadius = adjObj.optDouble("blurRadius", 0.0).toFloat(),
                        tintColorArgb = adjObj.optLong("tintColorArgb", 0xFF38BDF8),
                        tintAlpha = adjObj.optDouble("tintAlpha", 0.0).toFloat()
                    )
                } else DesignImageAdjustments()
                DesignLayer.ImageLayer(
                    id = id, name = name, xNorm = x, yNorm = y, widthNorm = w, heightNorm = h,
                    rotationDeg = rot, opacity = op, isLocked = locked, isVisible = visible,
                    imageUri = obj.optString("imageUri", ""),
                    isVideoFrame = obj.optBoolean("isVideoFrame", false),
                    isTransparentAsset = obj.optBoolean("isTransparentAsset", false),
                    adjustments = adj
                )
            }
            "barcode" -> DesignLayer.BarcodeLayer(
                id = id, name = name, xNorm = x, yNorm = y, widthNorm = w, heightNorm = h,
                rotationDeg = rot, opacity = op, isLocked = locked, isVisible = visible,
                formatName = obj.optString("formatName", "QR_CODE"),
                payload = obj.optString("payload", ""),
                foregroundArgb = obj.optLong("foregroundArgb", Color.BLACK.toLong()),
                backgroundArgb = obj.optLong("backgroundArgb", Color.WHITE.toLong()),
                includeHumanReadableText = obj.optBoolean("includeHumanReadableText", true)
            )
            else -> null
        }
    }
}
