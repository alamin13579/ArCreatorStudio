package com.alaminitbd.onecreatorsoft.ui.toolbox

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.FileOutputStream
import kotlin.math.min

enum class MockupLayoutPreset(
    val displayName: String,
    val outputWidth: Int,
    val outputHeight: Int
) {
    SOCIAL_POST("Social Media Post (1:1)", 1080, 1080),
    VIDEO_THUMBNAIL("Video Thumbnail (16:9)", 1280, 720),
    PHONE_FRAME("Phone Screen Frame (4:5)", 1080, 1350),
    BRANDED_CARD("Branded Presentation (4:3)", 1200, 900)
}

data class MockupBackgroundOption(
    val id: String,
    val label: String,
    val startColor: Int,
    val endColor: Int,
    val textColor: Int
)

data class MockupRenderConfig(
    val layout: MockupLayoutPreset = MockupLayoutPreset.SOCIAL_POST,
    val background: MockupBackgroundOption = ImageMockupEngine.backgrounds.first(),
    val paddingPx: Int = 72,
    val cornerRadiusPx: Int = 36,
    val dropShadow: Boolean = true,
    val captionText: String = ""
)

object ImageMockupEngine {

    val backgrounds: List<MockupBackgroundOption> = listOf(
        MockupBackgroundOption(
            id = "midnight",
            label = "Midnight",
            startColor = Color.rgb(15, 23, 42),
            endColor = Color.rgb(30, 41, 59),
            textColor = Color.WHITE
        ),
        MockupBackgroundOption(
            id = "ocean",
            label = "Ocean",
            startColor = Color.rgb(0, 119, 182),
            endColor = Color.rgb(0, 180, 216),
            textColor = Color.WHITE
        ),
        MockupBackgroundOption(
            id = "aurora",
            label = "Aurora",
            startColor = Color.rgb(67, 97, 238),
            endColor = Color.rgb(114, 9, 183),
            textColor = Color.WHITE
        ),
        MockupBackgroundOption(
            id = "sunset",
            label = "Amber",
            startColor = Color.rgb(249, 115, 22),
            endColor = Color.rgb(225, 29, 72),
            textColor = Color.WHITE
        ),
        MockupBackgroundOption(
            id = "clean_light",
            label = "Light",
            startColor = Color.rgb(241, 245, 249),
            endColor = Color.rgb(226, 232, 240),
            textColor = Color.rgb(15, 23, 42)
        )
    )

    fun renderMockup(
        sourceImage: Bitmap,
        config: MockupRenderConfig
    ): Bitmap {
        val outW = config.layout.outputWidth
        val outH = config.layout.outputHeight
        val output = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)

        // 1. Background gradient
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, outW.toFloat(), outH.toFloat(),
                config.background.startColor,
                config.background.endColor,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, outW.toFloat(), outH.toFloat(), bgPaint)

        val pad = config.paddingPx.coerceIn(16, min(outW, outH) / 4).toFloat()
        val hasCaption = config.captionText.isNotBlank()
        val captionAreaHeight = if (hasCaption) 84f else 0f

        val availLeft = pad
        val availTop = pad
        val availRight = outW - pad
        val availBottom = outH - pad - captionAreaHeight

        val availW = (availRight - availLeft).coerceAtLeast(64f)
        val availH = (availBottom - availTop).coerceAtLeast(64f)

        val contentRect = when (config.layout) {
            MockupLayoutPreset.PHONE_FRAME -> {
                // Draw realistic simplified phone bezel centered in available area
                val targetPhoneRatio = 9f / 19f
                val phoneH = availH
                val phoneW = min(availW, phoneH * targetPhoneRatio)
                val phoneLeft = availLeft + (availW - phoneW) / 2f
                val phoneTop = availTop + (availH - phoneH) / 2f
                val phoneRect = RectF(phoneLeft, phoneTop, phoneLeft + phoneW, phoneTop + phoneH)

                if (config.dropShadow) {
                    val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.argb(90, 0, 0, 0)
                    }
                    val shadowRect = RectF(phoneRect).apply { offset(0f, 18f) }
                    canvas.drawRoundRect(shadowRect, 54f, 54f, shadowPaint)
                }

                val bezelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(18, 20, 28)
                }
                canvas.drawRoundRect(phoneRect, 52f, 52f, bezelPaint)

                val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 4f
                    color = Color.rgb(71, 85, 105)
                }
                canvas.drawRoundRect(phoneRect, 52f, 52f, borderPaint)

                val bezelThickness = 18f
                val topSpeakerGap = 42f
                val screenRect = RectF(
                    phoneRect.left + bezelThickness,
                    phoneRect.top + topSpeakerGap,
                    phoneRect.right - bezelThickness,
                    phoneRect.bottom - bezelThickness - 14f
                )

                // Speaker pill
                val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(51, 65, 85) }
                val pillW = phoneW * 0.24f
                canvas.drawRoundRect(
                    RectF(
                        phoneRect.centerX() - pillW / 2f,
                        phoneRect.top + 16f,
                        phoneRect.centerX() + pillW / 2f,
                        phoneRect.top + 26f
                    ),
                    5f, 5f, pillPaint
                )

                screenRect
            }

            MockupLayoutPreset.BRANDED_CARD -> {
                val frameRect = RectF(availLeft, availTop, availRight, availBottom)
                if (config.dropShadow) {
                    val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.argb(85, 0, 0, 0)
                    }
                    canvas.drawRoundRect(
                        RectF(frameRect).apply { offset(0f, 16f) },
                        config.cornerRadiusPx.toFloat(),
                        config.cornerRadiusPx.toFloat(),
                        shadowPaint
                    )
                }
                val cardBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(40, 255, 255, 255) }
                canvas.drawRoundRect(
                    frameRect,
                    config.cornerRadiusPx.toFloat(),
                    config.cornerRadiusPx.toFloat(),
                    cardBg
                )
                RectF(frameRect.left + 16f, frameRect.top + 16f, frameRect.right - 16f, frameRect.bottom - 16f)
            }

            MockupLayoutPreset.VIDEO_THUMBNAIL, MockupLayoutPreset.SOCIAL_POST -> {
                val scale = min(availW / sourceImage.width.toFloat(), availH / sourceImage.height.toFloat())
                val drawW = sourceImage.width * scale
                val drawH = sourceImage.height * scale
                val left = availLeft + (availW - drawW) / 2f
                val top = availTop + (availH - drawH) / 2f
                val rect = RectF(left, top, left + drawW, top + drawH)

                if (config.dropShadow) {
                    val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.argb(95, 0, 0, 0)
                    }
                    canvas.drawRoundRect(
                        RectF(rect).apply { offset(0f, 18f) },
                        config.cornerRadiusPx.toFloat(),
                        config.cornerRadiusPx.toFloat(),
                        shadowPaint
                    )
                }
                rect
            }
        }

        // 2. Clip and draw center-cropped or fitted image inside contentRect
        val radius = if (config.layout == MockupLayoutPreset.PHONE_FRAME) 32f else config.cornerRadiusPx.toFloat()
        val clipPath = Path().apply {
            addRoundRect(contentRect, radius, radius, Path.Direction.CW)
        }
        canvas.save()
        canvas.clipPath(clipPath)

        // Fill card rect cleanly (center-crop for frames/cards, exact fit for social/thumb)
        val scaleX = contentRect.width() / sourceImage.width.toFloat()
        val scaleY = contentRect.height() / sourceImage.height.toFloat()
        val imgScale = if (config.layout == MockupLayoutPreset.PHONE_FRAME || config.layout == MockupLayoutPreset.BRANDED_CARD) {
            maxOf(scaleX, scaleY)
        } else {
            min(scaleX, scaleY)
        }
        val destW = sourceImage.width * imgScale
        val destH = sourceImage.height * imgScale
        val destLeft = contentRect.centerX() - destW / 2f
        val destTop = contentRect.centerY() - destH / 2f

        val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(
            sourceImage,
            null,
            RectF(destLeft, destTop, destLeft + destW, destTop + destH),
            bitmapPaint
        )

        // Subtle play pill badge on VIDEO_THUMBNAIL layout to preview video card framing
        if (config.layout == MockupLayoutPreset.VIDEO_THUMBNAIL) {
            val badgeBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(190, 15, 23, 42) }
            val badgeRect = RectF(
                contentRect.right - 130f,
                contentRect.bottom - 58f,
                contentRect.right - 22f,
                contentRect.bottom - 20f
            )
            canvas.drawRoundRect(badgeRect, 12f, 12f, badgeBg)
            val badgeText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 22f
                typeface = Typeface.DEFAULT_BOLD
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("16:9", badgeRect.centerX(), badgeRect.centerY() + 8f, badgeText)
        }

        canvas.restore()

        // 3. Optional bottom caption text
        if (hasCaption) {
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = config.background.textColor
                textSize = 34f
                typeface = Typeface.DEFAULT_BOLD
                textAlign = Paint.Align.CENTER
            }
            val captionY = outH - (pad / 2f) - 18f
            canvas.drawText(config.captionText.trim().take(48), outW / 2f, captionY, textPaint)
        }

        return output
    }

    fun saveMockupPng(context: Context, bitmap: Bitmap, layout: MockupLayoutPreset): Result<File> {
        return runCatching {
            val filename = "Mockup_${layout.name}_${System.currentTimeMillis()}.png"
            val dir = File(context.filesDir, "toolbox_exports/mockups").apply { mkdirs() }
            val localFile = File(dir, filename)
            FileOutputStream(localFile).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
                fos.flush()
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                runCatching {
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, filename)
                        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                        put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/AR Creator Studio")
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                    val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    if (uri != null) {
                        context.contentResolver.openOutputStream(uri)?.use { stream ->
                            bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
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

    fun writeMockupShareFile(context: Context, bitmap: Bitmap): File {
        val dir = File(context.cacheDir, "shared_toolbox").apply { mkdirs() }
        dir.listFiles()?.forEach { f ->
            if (f.name.startsWith("mockup_share_")) f.delete()
        }
        val file = File(dir, "mockup_share_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
            fos.flush()
        }
        return file
    }
}
