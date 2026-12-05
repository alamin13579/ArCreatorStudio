package com.alaminitbd.onecreatorsoft.ui.design

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.text.BidiFormatter
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import com.alaminitbd.onecreatorsoft.ui.toolbox.BarcodeEngine
import com.alaminitbd.onecreatorsoft.ui.toolbox.ImageToolsEngine
import com.alaminitbd.onecreatorsoft.ui.toolbox.StudioBarcodeFormat
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

object DesignCanvasRenderer {

    fun isRtlText(text: String): Boolean {
        if (text.isBlank()) return false
        return BidiFormatter.getInstance().isRtl(text) ||
            text.any { ch ->
                val dir = Character.getDirectionality(ch)
                dir == Character.DIRECTIONALITY_RIGHT_TO_LEFT ||
                    dir == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC
            }
    }

    fun calculateContrastScore(fgArgb: Long, bgArgb: Long): Double {
        return BarcodeEngine.calculateContrastRatio(fgArgb.toAndroidColorInt(), bgArgb.toAndroidColorInt())
    }

    /**
     * Renders the design document onto a Bitmap at [targetWidth] x [targetHeight].
     * Preserves alpha channel cleanly when background.type == TRANSPARENT.
     * Never draws editing guides when [guides] is null.
     */
    fun renderToBitmap(
        context: Context,
        document: DesignDocumentState,
        targetWidth: Int = document.widthPx,
        targetHeight: Int = document.heightPx,
        guides: DesignGuideOptions? = null,
        selectedLayerId: String? = null
    ): Bitmap {
        val safeW = targetWidth.coerceIn(DesignMeasurementMath.MIN_CANVAS_PX, DesignMeasurementMath.MAX_CANVAS_PX)
        val safeH = targetHeight.coerceIn(DesignMeasurementMath.MIN_CANVAS_PX, DesignMeasurementMath.MAX_CANVAS_PX)
        val bitmap = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
        bitmap.setHasAlpha(true)
        bitmap.eraseColor(Color.TRANSPARENT)

        val canvas = Canvas(bitmap)
        drawDocumentToCanvas(
            context = context,
            canvas = canvas,
            width = safeW.toFloat(),
            height = safeH.toFloat(),
            document = document,
            useVectorBarcodes = false,
            guides = guides,
            selectedLayerId = selectedLayerId
        )
        return bitmap
    }

    fun drawDocumentToCanvas(
        context: Context,
        canvas: Canvas,
        width: Float,
        height: Float,
        document: DesignDocumentState,
        useVectorBarcodes: Boolean,
        guides: DesignGuideOptions? = null,
        selectedLayerId: String? = null
    ) {
        drawBackground(canvas, width, height, document.background)

        for (layer in document.layers) {
            if (!layer.isVisible) continue
            drawLayer(
                context = context,
                canvas = canvas,
                canvasW = width,
                canvasH = height,
                layer = layer,
                useVectorBarcodes = useVectorBarcodes
            )
        }

        if (guides != null) {
            drawGuidesOverlay(canvas, width, height, document, guides, selectedLayerId)
        }
    }

    private fun drawBackground(canvas: Canvas, width: Float, height: Float, bg: DesignBackgroundSpec) {
        when (bg.type) {
            DesignBackgroundType.TRANSPARENT -> Unit
            DesignBackgroundType.SOLID -> {
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bg.primaryColorArgb.toAndroidColorInt() }
                canvas.drawRect(0f, 0f, width, height, p)
            }
            DesignBackgroundType.LINEAR_GRADIENT -> {
                val rad = Math.toRadians(bg.gradientAngleDeg.toDouble())
                val dx = cos(rad).toFloat() * width * 0.5f
                val dy = sin(rad).toFloat() * height * 0.5f
                val cx = width * 0.5f
                val cy = height * 0.5f
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        cx - dx, cy - dy, cx + dx, cy + dy,
                        bg.primaryColorArgb.toAndroidColorInt(),
                        bg.secondaryColorArgb.toAndroidColorInt(),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, width, height, p)
            }
            DesignBackgroundType.RADIAL_GRADIENT -> {
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(
                        width * 0.5f, height * 0.5f, max(width, height) * 0.72f,
                        bg.primaryColorArgb.toAndroidColorInt(),
                        bg.secondaryColorArgb.toAndroidColorInt(),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, width, height, p)
            }
        }
    }

    private fun drawLayer(
        context: Context,
        canvas: Canvas,
        canvasW: Float,
        canvasH: Float,
        layer: DesignLayer,
        useVectorBarcodes: Boolean
    ) {
        val cx = layer.xNorm * canvasW
        val cy = layer.yNorm * canvasH
        val boxW = (layer.widthNorm * canvasW).coerceAtLeast(16f)
        val boxH = (layer.heightNorm * canvasH).coerceAtLeast(16f)
        val rect = RectF(-boxW * 0.5f, -boxH * 0.5f, boxW * 0.5f, boxH * 0.5f)
        val alphaInt = (layer.opacity.coerceIn(0f, 1f) * 255f).roundToInt()

        canvas.save()
        canvas.translate(cx, cy)
        if (layer.rotationDeg != 0f) {
            canvas.rotate(layer.rotationDeg)
        }

        when (layer) {
            is DesignLayer.ShapeLayer -> drawShapeLayer(canvas, rect, layer, alphaInt, min(canvasW, canvasH))
            is DesignLayer.TextLayer -> drawTextLayer(canvas, rect, layer, alphaInt, min(canvasW, canvasH))
            is DesignLayer.ImageLayer -> drawImageLayer(context, canvas, rect, layer, alphaInt)
            is DesignLayer.BarcodeLayer -> drawBarcodeLayer(canvas, rect, layer, alphaInt, useVectorBarcodes)
        }

        canvas.restore()
    }

    private fun drawShapeLayer(
        canvas: Canvas,
        rect: RectF,
        layer: DesignLayer.ShapeLayer,
        alphaInt: Int,
        minCanvasDim: Float
    ) {
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = applyLayerAlpha(layer.fillColorArgb.toAndroidColorInt(), alphaInt)
        }
        val strokePx = (layer.strokeWidthNorm * minCanvasDim).coerceAtLeast(0f)
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = applyLayerAlpha(layer.strokeColorArgb.toAndroidColorInt(), alphaInt)
            strokeWidth = strokePx
        }

        when (layer.shape) {
            DesignVectorShape.RECTANGLE -> {
                canvas.drawRect(rect, fillPaint)
                if (strokePx > 0.5f) canvas.drawRect(rect, strokePaint)
            }
            DesignVectorShape.ROUNDED_RECT -> {
                val r = min(rect.width(), rect.height()) * layer.cornerRadiusRatio.coerceIn(0f, 0.5f)
                canvas.drawRoundRect(rect, r, r, fillPaint)
                if (strokePx > 0.5f) canvas.drawRoundRect(rect, r, r, strokePaint)
            }
            DesignVectorShape.CIRCLE -> {
                canvas.drawOval(rect, fillPaint)
                if (strokePx > 0.5f) canvas.drawOval(rect, strokePaint)
            }
            DesignVectorShape.BADGE -> {
                val r = rect.height() * 0.48f
                canvas.drawRoundRect(rect, r, r, fillPaint)
                if (strokePx > 0.5f) canvas.drawRoundRect(rect, r, r, strokePaint)
            }
            DesignVectorShape.ARROW -> {
                val path = buildArrowPath(rect)
                canvas.drawPath(path, fillPaint)
                if (strokePx > 0.5f) canvas.drawPath(path, strokePaint)
            }
            DesignVectorShape.BURST -> {
                val path = buildBurstPath(rect)
                canvas.drawPath(path, fillPaint)
                if (strokePx > 0.5f) canvas.drawPath(path, strokePaint)
            }
        }
    }

    private fun drawTextLayer(
        canvas: Canvas,
        rect: RectF,
        layer: DesignLayer.TextLayer,
        alphaInt: Int,
        minCanvasDim: Float
    ) {
        if (layer.text.isBlank()) return

        val textPx = (layer.fontSizeNormalized * minCanvasDim).coerceIn(10f, 360f)
        val bgAlpha = Color.alpha(layer.bgHighlightArgb.toAndroidColorInt())
        if (bgAlpha > 0) {
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = applyLayerAlpha(layer.bgHighlightArgb.toAndroidColorInt(), alphaInt)
            }
            val padRadius = min(rect.width(), rect.height()) * 0.14f
            canvas.drawRoundRect(rect, padRadius, padRadius, bgPaint)
        }

        val typefaceStyle = when {
            layer.isBold && layer.isItalic -> Typeface.BOLD_ITALIC
            layer.isBold -> Typeface.BOLD
            layer.isItalic -> Typeface.ITALIC
            else -> Typeface.NORMAL
        }
        val isRtl = isRtlText(layer.text)
        val layoutAlign = when (layer.alignment) {
            DesignTextAlignment.CENTER -> Layout.Alignment.ALIGN_CENTER
            DesignTextAlignment.START -> if (isRtl) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL
            DesignTextAlignment.END -> if (isRtl) Layout.Alignment.ALIGN_NORMAL else Layout.Alignment.ALIGN_OPPOSITE
        }

        val widthPx = rect.width().roundToInt().coerceAtLeast(16)
        val fillPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = textPx
            typeface = Typeface.create(Typeface.DEFAULT, typefaceStyle)
            letterSpacing = layer.letterSpacingEm.coerceIn(-0.05f, 0.4f)
            color = applyLayerAlpha(layer.textColorArgb.toAndroidColorInt(), alphaInt)
            val shadowPx = (layer.shadowRadiusNorm * minCanvasDim).coerceIn(0f, 24f)
            if (shadowPx > 0.5f && Color.alpha(layer.shadowColorArgb.toAndroidColorInt()) > 0) {
                setShadowLayer(
                    shadowPx,
                    shadowPx * 0.25f,
                    shadowPx * 0.35f,
                    applyLayerAlpha(layer.shadowColorArgb.toAndroidColorInt(), alphaInt)
                )
            }
        }

        val fillLayout = StaticLayout.Builder.obtain(layer.text, 0, layer.text.length, fillPaint, widthPx)
            .setAlignment(layoutAlign)
            .setTextDirection(if (isRtl) TextDirectionHeuristics.RTL else TextDirectionHeuristics.FIRSTSTRONG_LTR)
            .setLineSpacing(0f, 1.12f)
            .setIncludePad(false)
            .build()

        val startY = -fillLayout.height * 0.5f

        val strokePx = (layer.strokeWidthNorm * minCanvasDim).coerceAtLeast(0f)
        if (strokePx > 0.6f && Color.alpha(layer.strokeColorArgb.toAndroidColorInt()) > 0) {
            val strokePaint = TextPaint(fillPaint).apply {
                clearShadowLayer()
                style = Paint.Style.STROKE
                strokeWidth = strokePx * 2f
                strokeJoin = Paint.Join.ROUND
                color = applyLayerAlpha(layer.strokeColorArgb.toAndroidColorInt(), alphaInt)
            }
            val strokeLayout = StaticLayout.Builder.obtain(layer.text, 0, layer.text.length, strokePaint, widthPx)
                .setAlignment(layoutAlign)
                .setTextDirection(if (isRtl) TextDirectionHeuristics.RTL else TextDirectionHeuristics.FIRSTSTRONG_LTR)
                .setLineSpacing(0f, 1.12f)
                .setIncludePad(false)
                .build()
            canvas.save()
            canvas.translate(-widthPx * 0.5f, startY)
            strokeLayout.draw(canvas)
            canvas.restore()
        }

        canvas.save()
        canvas.translate(-widthPx * 0.5f, startY)
        fillLayout.draw(canvas)
        canvas.restore()
    }

    private fun drawImageLayer(
        context: Context,
        canvas: Canvas,
        rect: RectF,
        layer: DesignLayer.ImageLayer,
        alphaInt: Int
    ) {
        if (layer.imageUri.isBlank()) return
        val maxEdge = max(rect.width(), rect.height()).roundToInt().coerceIn(256, 2048)
        val rawBmp = decodeUriBitmapSafe(context, layer.imageUri, maxEdge) ?: return

        var processed: Bitmap = rawBmp
        val blurPx = layer.adjustments.blurRadius.roundToInt().coerceIn(0, 24)
        if (blurPx > 0) {
            val blurred = fastDownscaleBlur(rawBmp, blurPx)
            if (blurred !== rawBmp) {
                rawBmp.recycle()
                processed = blurred
            }
        }

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            alpha = alphaInt
            colorFilter = buildImageColorFilter(layer.adjustments)
        }
        canvas.drawBitmap(processed, null, rect, paint)

        if (layer.adjustments.vignette > 0.01f) {
            val vigAlpha = (layer.adjustments.vignette.coerceIn(0f, 1f) * 210f * (alphaInt / 255f)).roundToInt()
            val radius = max(rect.width(), rect.height()) * 0.65f
            val vigPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    0f, 0f, radius,
                    intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, Color.argb(vigAlpha, 0, 0, 0)),
                    floatArrayOf(0f, 0.45f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(rect, vigPaint)
        }

        if (!processed.isRecycled) {
            processed.recycle()
        }
    }

    private fun drawBarcodeLayer(
        canvas: Canvas,
        rect: RectF,
        layer: DesignLayer.BarcodeLayer,
        alphaInt: Int,
        useVectorBarcodes: Boolean
    ) {
        val format = runCatching { StudioBarcodeFormat.valueOf(layer.formatName) }
            .getOrDefault(StudioBarcodeFormat.QR_CODE)
        val fgColor = applyLayerAlpha(layer.foregroundArgb.toAndroidColorInt(), alphaInt)
        val bgColor = applyLayerAlpha(layer.backgroundArgb.toAndroidColorInt(), alphaInt)

        if (useVectorBarcodes) {
            val matrix = BarcodeEngine.encodeMatrix(
                format = format,
                content = layer.payload,
                widthPx = if (format.isOneDimensional) 440 else 256,
                heightPx = if (format.isOneDimensional) 140 else 256,
                quietZoneMargin = if (format.isOneDimensional) 4 else 1
            ).getOrNull()

            if (matrix != null) {
                val bgPaint = Paint().apply { color = bgColor }
                canvas.drawRect(rect, bgPaint)

                val fgPaint = Paint().apply { color = fgColor }
                val labelH = if (layer.includeHumanReadableText && format.isOneDimensional) rect.height() * 0.18f else 0f
                val codeH = (rect.height() - labelH).coerceAtLeast(10f)
                val cellW = rect.width() / matrix.width.toFloat()
                val cellH = codeH / matrix.height.toFloat()

                for (y in 0 until matrix.height) {
                    val top = rect.top + y * cellH
                    for (x in 0 until matrix.width) {
                        if (matrix[x, y]) {
                            val left = rect.left + x * cellW
                            canvas.drawRect(left, top, left + cellW + 0.15f, top + cellH + 0.15f, fgPaint)
                        }
                    }
                }
                if (labelH > 2f) {
                    val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = fgColor
                        textSize = labelH * 0.72f
                        typeface = Typeface.MONOSPACE
                        textAlign = Paint.Align.CENTER
                    }
                    canvas.drawText(layer.payload.trim(), rect.centerX(), rect.bottom - labelH * 0.22f, tp)
                }
                return
            }
        }

        val bmp = BarcodeEngine.generateBitmap(
            format = format,
            content = layer.payload,
            foregroundColor = layer.foregroundArgb.toAndroidColorInt(),
            backgroundColor = layer.backgroundArgb.toAndroidColorInt(),
            includeHumanReadableText = layer.includeHumanReadableText
        ).getOrNull() ?: return

        val p = Paint(Paint.FILTER_BITMAP_FLAG).apply { alpha = alphaInt }
        canvas.drawBitmap(bmp, null, rect, p)
        bmp.recycle()
    }

    private fun drawGuidesOverlay(
        canvas: Canvas,
        width: Float,
        height: Float,
        document: DesignDocumentState,
        guides: DesignGuideOptions,
        selectedLayerId: String?
    ) {
        val dash = DashPathEffect(floatArrayOf(10f, 8f), 0f)
        if (guides.showRuleOfThirds) {
            val gp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(110, 255, 255, 255)
                strokeWidth = 1.5f
                pathEffect = dash
            }
            canvas.drawLine(width / 3f, 0f, width / 3f, height, gp)
            canvas.drawLine(width * 2f / 3f, 0f, width * 2f / 3f, height, gp)
            canvas.drawLine(0f, height / 3f, width, height / 3f, gp)
            canvas.drawLine(0f, height * 2f / 3f, width, height * 2f / 3f, gp)
        }

        if (guides.showCenterGuides) {
            val cp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(120, 56, 189, 248)
                strokeWidth = 1.5f
                pathEffect = dash
            }
            canvas.drawLine(width * 0.5f, 0f, width * 0.5f, height, cp)
            canvas.drawLine(0f, height * 0.5f, width, height * 0.5f, cp)
        }

        if (guides.showSafeArea && document.safeMarginRatio > 0f) {
            val mx = width * document.safeMarginRatio
            val my = height * document.safeMarginRatio
            val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                color = Color.argb(160, 16, 185, 129)
                strokeWidth = 2f
                pathEffect = dash
            }
            canvas.drawRect(mx, my, width - mx, height - my, sp)
        }

        if (document.mode == DesignStudioMode.PRINT && guides.showPrintGuides && document.bleedRatio > 0f) {
            val bx = width * document.bleedRatio
            val by = height * document.bleedRatio
            val bleedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                color = Color.argb(190, 239, 68, 68)
                strokeWidth = 2.5f
                pathEffect = dash
            }
            // Trim line inset from bleed edge
            canvas.drawRect(bx, by, width - bx, height - by, bleedPaint)
        }

        val selected = document.layers.firstOrNull { it.id == selectedLayerId && it.isVisible }
        if (selected != null) {
            val cx = selected.xNorm * width
            val cy = selected.yNorm * height
            val bw = selected.widthNorm * width
            val bh = selected.heightNorm * height
            canvas.save()
            canvas.translate(cx, cy)
            canvas.rotate(selected.rotationDeg)
            val selPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                color = if (selected.isLocked) Color.rgb(245, 158, 11) else Color.rgb(0, 229, 255)
                strokeWidth = 3f
            }
            canvas.drawRect(-bw * 0.5f, -bh * 0.5f, bw * 0.5f, bh * 0.5f, selPaint)
            canvas.restore()
        }
    }

    fun decodeUriBitmapSafe(context: Context, uriString: String, maxEdge: Int): Bitmap? {
        return runCatching {
            val parsed = Uri.parse(uriString)
            val openStream = {
                if (parsed.scheme == "file" || parsed.scheme == null) {
                    val f = File(parsed.path ?: uriString)
                    if (f.exists()) f.inputStream() else null
                } else {
                    context.contentResolver.openInputStream(parsed)
                }
            }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            openStream()?.use { BitmapFactory.decodeStream(it, null, bounds) } ?: return null
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            val opts = BitmapFactory.Options().apply {
                inSampleSize = ImageToolsEngine.calculateSampleSize(bounds.outWidth, bounds.outHeight, maxEdge)
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            openStream()?.use { BitmapFactory.decodeStream(it, null, opts) }
        }.getOrNull()
    }

    fun buildImageColorFilter(adj: DesignImageAdjustments): ColorMatrixColorFilter? {
        val isIdentity = adj.brightness == 0f && adj.contrast == 1f && adj.saturation == 1f && adj.tintAlpha <= 0.01f
        if (isIdentity) return null

        val cm = ColorMatrix()
        if (adj.saturation != 1f) {
            cm.setSaturation(adj.saturation.coerceIn(0f, 2f))
        }
        val c = adj.contrast.coerceIn(0.4f, 2.2f)
        val b = adj.brightness.coerceIn(-0.5f, 0.5f) * 255f
        val translate = (-0.5f * c + 0.5f) * 255f + b
        val contrastBrightness = ColorMatrix(
            floatArrayOf(
                c, 0f, 0f, 0f, translate,
                0f, c, 0f, 0f, translate,
                0f, 0f, c, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )
        )
        cm.postConcat(contrastBrightness)

        if (adj.tintAlpha > 0.01f) {
            val a = adj.tintAlpha.coerceIn(0f, 0.65f)
            val inv = 1f - a
            val tc = adj.tintColorArgb.toAndroidColorInt()
            val tr = Color.red(tc) * a
            val tg = Color.green(tc) * a
            val tb = Color.blue(tc) * a
            cm.postConcat(
                ColorMatrix(
                    floatArrayOf(
                        inv, 0f, 0f, 0f, tr,
                        0f, inv, 0f, 0f, tg,
                        0f, 0f, inv, 0f, tb,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
        }
        return ColorMatrixColorFilter(cm)
    }

    private fun fastDownscaleBlur(src: Bitmap, radius: Int): Bitmap {
        val factor = (1f + radius / 4f).coerceIn(1.5f, 7f)
        val smallW = (src.width / factor).roundToInt().coerceAtLeast(8)
        val smallH = (src.height / factor).roundToInt().coerceAtLeast(8)
        val small = Bitmap.createScaledBitmap(src, smallW, smallH, true)
        val back = Bitmap.createScaledBitmap(small, src.width, src.height, true)
        if (small !== back && !small.isRecycled) small.recycle()
        return back
    }

    private fun applyLayerAlpha(argb: Int, layerAlpha: Int): Int {
        val baseA = Color.alpha(argb)
        val combined = ((baseA * layerAlpha) / 255f).roundToInt().coerceIn(0, 255)
        return Color.argb(combined, Color.red(argb), Color.green(argb), Color.blue(argb))
    }

    private fun buildArrowPath(rect: RectF): Path {
        val path = Path()
        val l = rect.left
        val r = rect.right
        val t = rect.top
        val b = rect.bottom
        val shaftTop = rect.top + rect.height() * 0.28f
        val shaftBottom = rect.bottom - rect.height() * 0.28f
        val headStart = rect.left + rect.width() * 0.56f
        path.moveTo(l, shaftTop)
        path.lineTo(headStart, shaftTop)
        path.lineTo(headStart, t)
        path.lineTo(r, rect.centerY())
        path.lineTo(headStart, b)
        path.lineTo(headStart, shaftBottom)
        path.lineTo(l, shaftBottom)
        path.close()
        return path
    }

    private fun buildBurstPath(rect: RectF): Path {
        val path = Path()
        val points = 12
        val rxOuter = rect.width() * 0.5f
        val ryOuter = rect.height() * 0.5f
        val rxInner = rxOuter * 0.58f
        val ryInner = ryOuter * 0.58f
        for (i in 0 until points * 2) {
            val angle = (i * PI / points) - PI / 2.0
            val rx = if (i % 2 == 0) rxOuter else rxInner
            val ry = if (i % 2 == 0) ryOuter else ryInner
            val x = (cos(angle) * rx).toFloat()
            val y = (sin(angle) * ry).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return path
    }
}
