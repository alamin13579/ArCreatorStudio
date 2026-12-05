package com.alaminitbd.onecreatorsoft

import android.app.Application
import android.content.Context
import android.graphics.Color
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.alaminitbd.onecreatorsoft.data.AppDatabase
import com.alaminitbd.onecreatorsoft.data.MediaType
import com.alaminitbd.onecreatorsoft.data.ProjectEntity
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import com.alaminitbd.onecreatorsoft.ui.design.DesignAiAssistant
import com.alaminitbd.onecreatorsoft.ui.design.DesignBackgroundSpec
import com.alaminitbd.onecreatorsoft.ui.design.DesignBackgroundType
import com.alaminitbd.onecreatorsoft.ui.design.DesignCanvasRenderer
import com.alaminitbd.onecreatorsoft.ui.design.DesignDocumentCodec
import com.alaminitbd.onecreatorsoft.ui.design.DesignDocumentState
import com.alaminitbd.onecreatorsoft.ui.design.DesignExportFormat
import com.alaminitbd.onecreatorsoft.ui.design.DesignExportManager
import com.alaminitbd.onecreatorsoft.ui.design.DesignImageAdjustments
import com.alaminitbd.onecreatorsoft.ui.design.DesignLayer
import com.alaminitbd.onecreatorsoft.ui.design.DesignMeasurementMath
import com.alaminitbd.onecreatorsoft.ui.design.DesignStudioMode
import com.alaminitbd.onecreatorsoft.ui.design.DesignStudioViewModel
import com.alaminitbd.onecreatorsoft.ui.design.DesignTemplatesCatalog
import com.alaminitbd.onecreatorsoft.ui.design.DesignVectorShape
import com.alaminitbd.onecreatorsoft.ui.design.PhysicalUnit
import com.alaminitbd.onecreatorsoft.ui.design.VideoFrameExtractor
import com.alaminitbd.onecreatorsoft.ui.screens.buildHomeTools
import com.alaminitbd.onecreatorsoft.ui.toolbox.StudioBarcodeFormat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase056DesignStudioUnitTest {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private val phase056Keys = listOf(
        "tool_thumbnail",
        "tool_graphics_studio",
        "tool_print_studio",
        "foreground_color",
        "background_color",
        "design_thumbnail_studio_title",
        "design_thumbnail_studio_subtitle",
        "design_graphics_studio_title",
        "design_graphics_studio_subtitle",
        "design_print_studio_title",
        "design_print_studio_subtitle",
        "design_offline_engine_badge",
        "design_blank_canvas",
        "design_custom_size",
        "design_templates_heading",
        "design_open_template",
        "design_canvas_presets_heading",
        "design_transparent_badge",
        "design_undo",
        "design_redo",
        "design_preview_mode",
        "design_export_action",
        "design_export_title",
        "design_rename_action",
        "design_reset_zoom",
        "design_low_contrast_warning",
        "design_good_contrast_badge",
        "design_bleed_safe_note",
        "design_layer_locked_note",
        "design_unlock_action",
        "design_resize_handle",
        "design_edit_layer",
        "design_center_layer",
        "design_duplicate_layer",
        "design_lock_layer",
        "design_tool_text",
        "design_tool_hooks",
        "design_tool_shape",
        "design_tool_photo",
        "design_tool_video_frame",
        "design_tool_qr_barcode",
        "design_tool_ai",
        "design_tool_layers",
        "design_tool_bg",
        "design_tool_guides",
        "design_no_layers_empty",
        "design_select_layer_prompt",
        "design_width_label",
        "design_height_label",
        "design_rotation_label",
        "design_opacity_label",
        "design_primary_color",
        "design_secondary_color",
        "design_gradient_angle",
        "design_transparent_bg_hint",
        "design_guide_thirds",
        "design_guide_safe_area",
        "design_guide_center",
        "design_guide_snap",
        "design_guide_print_bleed",
        "design_text_content_label",
        "design_font_size",
        "design_letter_spacing",
        "design_text_color",
        "design_highlight_color",
        "design_stroke_color",
        "design_fill_color",
        "design_corner_radius",
        "design_brightness",
        "design_contrast",
        "design_saturation",
        "design_vignette",
        "design_blur_backdrop",
        "design_tint_color",
        "design_tint_strength",
        "design_barcode_small_warning",
        "design_barcode_payload_label",
        "design_show_code_text",
        "design_add_to_canvas",
        "design_alpha_preserved_note",
        "design_jpg_flattened_note",
        "design_target_project",
        "design_app_storage_only",
        "design_set_project_cover",
        "design_save_to_gallery",
        "design_export_success",
        "design_save_as_saf",
        "design_open_image_tools",
        "design_video_frame_title",
        "design_pick_video_file",
        "design_frame_timestamp",
        "design_extract_frame_btn",
        "design_use_frame_btn",
        "design_ai_dialog_title",
        "design_ai_topic_hint",
        "design_ai_headlines",
        "design_ai_palettes",
        "design_ai_concepts",
        "design_ai_layouts",
        "design_create_quote_card"
    )

    @Test
    fun physicalMeasurementConversionsAreAccurateFor300DpiAndPdfPoints() {
        val a4W = DesignMeasurementMath.physicalToPixels(210f, PhysicalUnit.MM, 300)
        val a4H = DesignMeasurementMath.physicalToPixels(297f, PhysicalUnit.MM, 300)
        assertEquals(2480, a4W)
        assertEquals(3508, a4H)

        val letterPtW = DesignMeasurementMath.toPdfPoints(2550, 8.5f, PhysicalUnit.INCH)
        val letterPtH = DesignMeasurementMath.toPdfPoints(3300, 11f, PhysicalUnit.INCH)
        assertEquals(612, letterPtW)
        assertEquals(792, letterPtH)
    }

    @Test
    fun documentCodecRoundTripPreservesAllLayerTypesAndMetadata() {
        val doc = DesignDocumentState(
            title = "RoundTrip Print Card",
            mode = DesignStudioMode.PRINT,
            presetId = "print_business_card",
            widthPx = 1050,
            heightPx = 600,
            physicalWidth = 3.5f,
            physicalHeight = 2.0f,
            physicalUnit = PhysicalUnit.INCH,
            dpi = 300,
            background = DesignBackgroundSpec(
                type = DesignBackgroundType.LINEAR_GRADIENT,
                primaryColorArgb = 0xFF0F172A,
                secondaryColorArgb = 0xFF1E3A8A,
                gradientAngleDeg = 90f
            ),
            layers = listOf(
                DesignLayer.ShapeLayer(
                    name = "Accent Badge",
                    shape = DesignVectorShape.BURST,
                    fillColorArgb = 0xFFF59E0B
                ),
                DesignLayer.TextLayer(
                    name = "Headline",
                    text = "AR CREATOR STUDIO",
                    isBold = true,
                    isItalic = true,
                    letterSpacingEm = 0.08f
                ),
                DesignLayer.ImageLayer(
                    name = "Overlay Logo",
                    imageUri = "file:///tmp/logo.png",
                    isTransparentAsset = true,
                    adjustments = DesignImageAdjustments(
                        brightness = 0.15f,
                        contrast = 1.25f,
                        saturation = 0.85f,
                        vignette = 0.3f,
                        blurRadius = 4f,
                        tintAlpha = 0.2f
                    )
                ),
                DesignLayer.BarcodeLayer(
                    name = "Scan QR",
                    formatName = "QR_CODE",
                    payload = "https://arcreator.studio",
                    includeHumanReadableText = false
                )
            )
        )

        val encoded = DesignDocumentCodec.encode(doc)
        val decoded = DesignDocumentCodec.decode(encoded).getOrThrow()

        assertEquals(doc.title, decoded.title)
        assertEquals(DesignStudioMode.PRINT, decoded.mode)
        assertEquals(300, decoded.dpi)
        assertEquals(PhysicalUnit.INCH, decoded.physicalUnit)
        assertEquals(4, decoded.layers.size)
        assertTrue(decoded.layers[0] is DesignLayer.ShapeLayer)
        assertTrue(decoded.layers[1] is DesignLayer.TextLayer)
        val img = decoded.layers[2] as DesignLayer.ImageLayer
        assertTrue(img.isTransparentAsset)
        assertEquals(1.25f, img.adjustments.contrast, 0.01f)
        val qr = decoded.layers[3] as DesignLayer.BarcodeLayer
        assertEquals("https://arcreator.studio", qr.payload)
    }

    @Test
    fun rendererPreservesTransparentAlphaChannelAndDetectsRtlAndContrast() {
        val logoPreset = DesignTemplatesCatalog.graphicsPresets.first { it.id == "gfx_logo_badge" }
        val doc = DesignTemplatesCatalog.createBlankDocument(logoPreset).copy(
            widthPx = 320,
            heightPx = 320,
            layers = listOf(
                DesignLayer.ShapeLayer(
                    xNorm = 0.5f,
                    yNorm = 0.5f,
                    widthNorm = 0.45f,
                    heightNorm = 0.45f,
                    shape = DesignVectorShape.CIRCLE,
                    fillColorArgb = 0xFF38BDF8
                )
            )
        )

        val rendered = DesignCanvasRenderer.renderToBitmap(context, doc, 320, 320, guides = null)
        try {
            assertEquals(320, rendered.width)
            assertEquals(320, rendered.height)
            assertTrue(rendered.hasAlpha())
            assertEquals(0, Color.alpha(rendered.getPixel(4, 4)))
        } finally {
            rendered.recycle()
        }

        assertTrue(DesignCanvasRenderer.isRtlText("استوديو المبدعين"))
        assertTrue(DesignCanvasRenderer.isRtlText("تھمب نیل اسٹوڈیو"))
        assertFalse(DesignCanvasRenderer.isRtlText("AR Creator Studio"))
        assertFalse(DesignCanvasRenderer.isRtlText("থাম্বনেইল স্টুডিও"))

        val rtlDoc = DesignTemplatesCatalog.createBlankDocument(DesignTemplatesCatalog.thumbnailPresets.first()).copy(
            widthPx = 320,
            heightPx = 180,
            layers = listOf(
                DesignLayer.TextLayer(
                    text = "استوديو المبدعين • বাংলা • हिन्दी",
                    fontSizeNormalized = 0.1f,
                    textColorArgb = 0xFFFFFFFF
                )
            )
        )
        val rtlBitmap = DesignCanvasRenderer.renderToBitmap(context, rtlDoc, 320, 180, guides = null)
        try {
            assertEquals(320, rtlBitmap.width)
            assertEquals(180, rtlBitmap.height)
        } finally {
            rtlBitmap.recycle()
        }

        val highContrast = DesignCanvasRenderer.calculateContrastScore(0xFFFFFFFF, 0xFF090D16)
        val lowContrast = DesignCanvasRenderer.calculateContrastScore(0xFF475569, 0xFF334155)
        assertTrue("Expected high contrast > 10.0, got $highContrast", highContrast > 10.0)
        assertTrue("Expected low contrast < 3.0, got $lowContrast", lowContrast < 3.0)
    }

    @Test
    fun exportManagerFlattensJpgRegistersThumbnailAndTransparentLogoInRoomAndGeneratesPrintPdf() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            assertTrue("Room DB must remain >= V6", db.openHelper.readableDatabase.version >= 6)

            val projectId = "proj_test_056"
            db.projectDao().insertProject(
                ProjectEntity(
                    id = projectId,
                    name = "Phase 05.6 Project",
                    projectType = "video",
                    language = "en"
                )
            )

            // 1. Export Transparent Graphics Logo -> MediaType.LOGO + JPG flattening verification
            val logoPreset = DesignTemplatesCatalog.graphicsPresets.first { it.id == "gfx_logo_badge" }
            val logoDoc = DesignTemplatesCatalog.createBlankDocument(logoPreset, "Brand Mark").copy(
                widthPx = 256,
                heightPx = 256,
                layers = listOf(
                    DesignLayer.ShapeLayer(shape = DesignVectorShape.CIRCLE, widthNorm = 0.5f, heightNorm = 0.5f)
                )
            )
            val pngOutcome = DesignExportManager.exportDesign(
                context = context,
                document = logoDoc,
                format = DesignExportFormat.PNG,
                database = db,
                targetProjectId = projectId,
                setAsProjectCover = false,
                saveToGallery = false
            ).getOrThrow()
            assertTrue(pngOutcome.file.exists() && pngOutcome.file.length() > 0L)
            assertNotNull(pngOutcome.savedMediaAssetId)

            val jpgOutcome = DesignExportManager.exportDesign(
                context = context,
                document = logoDoc,
                format = DesignExportFormat.JPG,
                database = db,
                targetProjectId = projectId,
                setAsProjectCover = false,
                saveToGallery = false
            ).getOrThrow()
            val jpgBmp = android.graphics.BitmapFactory.decodeFile(jpgOutcome.file.absolutePath)
            assertNotNull(jpgBmp)
            assertEquals(255, Color.alpha(jpgBmp!!.getPixel(2, 2)))
            jpgBmp.recycle()

            // 2. Export Thumbnail & set as Project Cover -> MediaType.THUMBNAIL
            val thumbDoc = DesignTemplatesCatalog.thumbnailTemplates.first().buildDocument().copy(
                widthPx = 320,
                heightPx = 180
            )
            val thumbOutcome = DesignExportManager.exportDesign(
                context = context,
                document = thumbDoc,
                format = DesignExportFormat.PNG,
                database = db,
                targetProjectId = projectId,
                setAsProjectCover = true,
                saveToGallery = false
            ).getOrThrow()
            assertTrue(thumbOutcome.updatedProjectCover)

            val updatedProject = db.projectDao().getProjectById(projectId)
            assertNotNull(updatedProject?.coverImageUri)
            assertTrue(updatedProject!!.coverImageUri!!.contains(thumbOutcome.file.name))

            val assets = db.projectDao().getMediaAssetsForProject(projectId).first()
            assertTrue(assets.any { it.mediaType == MediaType.LOGO && it.localUri.contains(pngOutcome.file.name) })
            assertTrue(assets.any { it.mediaType == MediaType.THUMBNAIL && it.localUri.contains(thumbOutcome.file.name) })

            val exports = db.projectDao().getExportsForProject(projectId).first()
            assertTrue(exports.size >= 3)

            // 3. Export Print Studio PDF with QR code layer
            val printPreset = DesignTemplatesCatalog.printPresets.first { it.id == "print_business_card" }
            val printDoc = DesignTemplatesCatalog.createBlankDocument(printPreset, "Print Card").copy(
                widthPx = 420,
                heightPx = 240,
                layers = listOf(
                    DesignLayer.BarcodeLayer(formatName = "QR_CODE", payload = "https://arcreator.studio"),
                    DesignLayer.TextLayer(text = "AR CREATOR STUDIO")
                )
            )
            val pdfOutcome = DesignExportManager.exportDesign(
                context = context,
                document = printDoc,
                format = DesignExportFormat.PDF,
                database = db,
                targetProjectId = projectId,
                setAsProjectCover = false,
                saveToGallery = false
            ).getOrThrow()
            assertTrue(pdfOutcome.file.exists() && pdfOutcome.file.length() > 0L)
            assertTrue(pdfOutcome.file.extension == "pdf")

            val pdfHeader = File(pdfOutcome.file.absolutePath).readText().take(8)
            assertTrue("Expected %PDF header or non-empty PDF stream", pdfHeader.startsWith("%PDF") || pdfOutcome.usedNativePdfRenderer)
        } finally {
            db.close()
        }
    }

    @Test
    fun videoFrameExtractorAndAiJsonParserHandleValidAndInvalidInputsGracefully() {
        val missingRes = VideoFrameExtractor.extractFrame(context, "file:///nonexistent_video_056.mp4", 1000L)
        assertTrue(missingRes.isFailure)

        val validFencedJson = """
            ```json
            {
              "concepts": ["Split screen shock face", "Neon countdown timer"],
              "headlines": ["STOP DOING THIS", "PRO AUDIO SECRET"],
              "layoutIdeas": ["Keep text left-aligned, photo right"],
              "palettes": [
                {"primary": "#0F172A", "secondary": "#EF4444"},
                {"primary": "#1E1B4B", "secondary": "#06B6D4"}
              ]
            }
            ```
        """.trimIndent()
        val parsed = DesignAiAssistant.parseAiJson(validFencedJson)
        assertEquals(2, parsed.concepts.size)
        assertEquals(2, parsed.headlines.size)
        assertEquals(1, parsed.layoutIdeas.size)
        assertEquals(2, parsed.colorPalettes.size)

        val malformedResult = runCatching { DesignAiAssistant.parseAiJson("not valid json") }
        assertTrue(malformedResult.isFailure)
    }

    @Test
    fun viewModelSupportsLocksCenterSnappingBarcodeValidationAndBoundedHistory() {
        val vm = DesignStudioViewModel(context.applicationContext as Application)
        vm.initialize(DesignStudioMode.THUMBNAIL)

        val initialCount = vm.uiState.value.document.layers.size
        vm.addTextLayer("FIRST LINE")
        assertEquals(initialCount + 1, vm.uiState.value.document.layers.size)
        assertTrue(vm.uiState.value.canUndo)

        val layerId = vm.uiState.value.selectedLayerId!!
        vm.toggleLayerLock(layerId)
        assertTrue(vm.selectedLayer()!!.isLocked)

        // Locked layer refuses text edit, drag, and deletion
        vm.updateSelectedTextLayer { it.copy(text = "MUTATED") }
        assertEquals("FIRST LINE", (vm.selectedLayer() as DesignLayer.TextLayer).text)

        vm.beginDragGesture()
        vm.dragSelectedLayer(0.15f, 0.15f)
        assertEquals(0.5f, vm.selectedLayer()!!.xNorm, 0.001f)
        vm.endDragGesture()

        vm.deleteLayer(layerId)
        assertNotNull(vm.uiState.value.document.layers.firstOrNull { it.id == layerId })

        // Unlock & verify undo/redo + barcode validation
        vm.toggleLayerLock(layerId)
        vm.updateSelectedTextLayer { it.copy(text = "UPDATED TITLE") }
        assertEquals("UPDATED TITLE", (vm.selectedLayer() as DesignLayer.TextLayer).text)

        vm.undo()
        assertEquals("FIRST LINE", (vm.selectedLayer() as DesignLayer.TextLayer).text)
        assertTrue(vm.uiState.value.canRedo)

        vm.redo()
        assertEquals("UPDATED TITLE", (vm.selectedLayer() as DesignLayer.TextLayer).text)

        val badBarcode = vm.addBarcodeLayer(StudioBarcodeFormat.EAN_13, "123")
        assertTrue(badBarcode.isFailure)
        val okBarcode = vm.addBarcodeLayer(StudioBarcodeFormat.QR_CODE, "https://onecreatorsoft.com")
        assertTrue(okBarcode.isSuccess)

        // Exceed 30 history actions to ensure undo stack stays bounded and safe
        repeat(40) { idx ->
            vm.addShapeLayer(if (idx % 2 == 0) DesignVectorShape.CIRCLE else DesignVectorShape.ARROW)
        }
        var undoSteps = 0
        while (vm.uiState.value.canUndo) {
            vm.undo()
            undoSteps++
        }
        assertEquals(30, undoSteps)
    }

    @Test
    fun phase056StringsAndHomeToolStatusAreCompleteInAllFiveLanguages() {
        for (lang in AppLanguage.values()) {
            for (key in phase056Keys) {
                val value = Strings.get(lang, key)
                assertTrue("Blank string for $key in $lang", value.isNotBlank())
                assertNotEquals("Missing translation fallback for $key in $lang", key, value)
            }

            val tools = buildHomeTools(lang).associateBy { it.id }
            assertFalse("thumbnail must be active", tools["thumbnail"]!!.isSoon)
            assertFalse("graphics_studio must be active", tools["graphics_studio"]!!.isSoon)
            assertFalse("print_studio must be active", tools["print_studio"]!!.isSoon)
            assertTrue("news_studio stays Coming Soon", tools["news_studio"]!!.isSoon)
            assertTrue("trend_research stays Coming Soon", tools["trend_research"]!!.isSoon)
        }
    }

    @Test
    fun mainActivityLaunchesSafelyWithoutStartupCrash() {
        val controller = Robolectric.buildActivity(MainActivity::class.java)
        val activity = controller.setup().get()
        assertNotNull(activity)
        assertFalse(activity.isFinishing)
        controller.pause().stop().destroy()
    }
}
