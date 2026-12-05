package com.alaminitbd.onecreatorsoft.ui.design

import java.util.UUID

data class DesignTemplateSpec(
    val id: String,
    val mode: DesignStudioMode,
    val title: String,
    val subtitle: String,
    val presetId: String,
    val accentColorArgb: Long,
    val buildDocument: () -> DesignDocumentState
)

object DesignTemplatesCatalog {

    val thumbnailPresets: List<DesignPreset> = listOf(
        DesignPreset("thumb_yt_hd", DesignStudioMode.THUMBNAIL, "design_preset_yt_hd", "YouTube (1280×720)", "16:9 • 1280×720 px", 1280, 720),
        DesignPreset("thumb_yt_fhd", DesignStudioMode.THUMBNAIL, "design_preset_yt_fhd", "YouTube Full HD (1920×1080)", "16:9 • 1920×1080 px", 1920, 1080),
        DesignPreset("thumb_shorts", DesignStudioMode.THUMBNAIL, "design_preset_shorts", "Shorts / Reels / TikTok", "9:16 • 1080×1920 px", 1080, 1920),
        DesignPreset("thumb_square", DesignStudioMode.THUMBNAIL, "design_preset_square", "Square / Podcast", "1:1 • 1080×1080 px", 1080, 1080),
        DesignPreset("thumb_banner", DesignStudioMode.THUMBNAIL, "design_preset_banner", "Channel Banner", "16:9 • 2560×1440 px", 2560, 1440)
    )

    val graphicsPresets: List<DesignPreset> = listOf(
        DesignPreset("gfx_social_card", DesignStudioMode.GRAPHICS, "design_preset_social_card", "Social Promo Card", "1:1 • 1080×1080 px", 1080, 1080),
        DesignPreset("gfx_quote_card", DesignStudioMode.GRAPHICS, "design_preset_quote_card", "Quote / Lyrics Card", "4:5 • 1080×1350 px", 1080, 1350),
        DesignPreset("gfx_logo_badge", DesignStudioMode.GRAPHICS, "design_preset_logo_badge", "Logo Badge (Transparent)", "Alpha PNG • 1024×1024 px", 1024, 1024, defaultTransparent = true),
        DesignPreset("gfx_watermark", DesignStudioMode.GRAPHICS, "design_preset_watermark", "Channel Watermark", "Alpha PNG • 800×800 px", 800, 800, defaultTransparent = true),
        DesignPreset("gfx_lower_third", DesignStudioMode.GRAPHICS, "design_preset_lower_third", "Lower-Third Overlay", "Alpha PNG • 1920×360 px", 1920, 360, defaultTransparent = true),
        DesignPreset("gfx_podcast_cover", DesignStudioMode.GRAPHICS, "design_preset_podcast_cover", "Podcast Cover Art", "1:1 • 1400×1400 px", 1400, 1400)
    )

    val printPresets: List<DesignPreset> = listOf(
        printPreset("print_a4", "design_preset_a4", "A4 Flyer / Document", 210f, 297f, PhysicalUnit.MM, 300),
        printPreset("print_letter", "design_preset_letter", "US Letter", 8.5f, 11f, PhysicalUnit.INCH, 300),
        printPreset("print_business_card", "design_preset_business_card", "Business Card", 3.5f, 2f, PhysicalUnit.INCH, 300),
        printPreset("print_ticket", "design_preset_ticket", "Event Ticket", 7.5f, 2.75f, PhysicalUnit.INCH, 300),
        printPreset("print_flyer", "design_preset_flyer", "A5 Flyer", 148f, 210f, PhysicalUnit.MM, 300),
        printPreset("print_poster", "design_preset_poster", "Poster (11×17 in)", 11f, 17f, PhysicalUnit.INCH, 200),
        printPreset("print_banner", "design_preset_banner", "Promo Banner (24×10 in)", 24f, 10f, PhysicalUnit.INCH, 150),
        printPreset("print_label", "design_preset_label", "Merchandise Label", 4f, 3f, PhysicalUnit.INCH, 300),
        printPreset("print_sticker_sheet", "design_preset_sticker_sheet", "Sticker Sheet (Letter)", 8.5f, 11f, PhysicalUnit.INCH, 300)
    )

    private fun printPreset(
        id: String,
        titleKey: String,
        fallbackTitle: String,
        physW: Float,
        physH: Float,
        unit: PhysicalUnit,
        dpi: Int
    ): DesignPreset {
        val wPx = DesignMeasurementMath.physicalToPixels(physW, unit, dpi)
        val hPx = DesignMeasurementMath.physicalToPixels(physH, unit, dpi)
        val dimText = "${trimNum(physW)}×${trimNum(physH)} ${unit.label} • ${wPx}×${hPx} px @ ${dpi} DPI"
        return DesignPreset(
            id = id,
            mode = DesignStudioMode.PRINT,
            titleKey = titleKey,
            fallbackTitle = fallbackTitle,
            subtitle = dimText,
            widthPx = wPx,
            heightPx = hPx,
            physicalWidth = physW,
            physicalHeight = physH,
            unit = unit,
            dpi = dpi
        )
    }

    private fun trimNum(v: Float): String = if (v % 1f == 0f) v.toInt().toString() else v.toString()

    fun presetsFor(mode: DesignStudioMode): List<DesignPreset> = when (mode) {
        DesignStudioMode.THUMBNAIL -> thumbnailPresets
        DesignStudioMode.GRAPHICS -> graphicsPresets
        DesignStudioMode.PRINT -> printPresets
    }

    fun findPreset(id: String): DesignPreset? =
        (thumbnailPresets + graphicsPresets + printPresets).firstOrNull { it.id == id }

    fun createBlankDocument(preset: DesignPreset, customTitle: String? = null): DesignDocumentState {
        val bg = if (preset.defaultTransparent) {
            DesignBackgroundSpec(DesignBackgroundType.TRANSPARENT, 0x00000000, 0x00000000, 0f)
        } else {
            when (preset.mode) {
                DesignStudioMode.THUMBNAIL -> DesignBackgroundSpec(DesignBackgroundType.LINEAR_GRADIENT, 0xFF0F172A, 0xFF1E3A8A, 135f)
                DesignStudioMode.GRAPHICS -> DesignBackgroundSpec(DesignBackgroundType.LINEAR_GRADIENT, 0xFF1E1B4B, 0xFF0F766E, 135f)
                DesignStudioMode.PRINT -> DesignBackgroundSpec(DesignBackgroundType.SOLID, 0xFFFFFFFF, 0xFFFFFFFF, 0f)
            }
        }
        return DesignDocumentState(
            id = UUID.randomUUID().toString(),
            title = customTitle?.ifBlank { null } ?: preset.fallbackTitle,
            mode = preset.mode,
            presetId = preset.id,
            widthPx = preset.widthPx,
            heightPx = preset.heightPx,
            physicalWidth = preset.physicalWidth,
            physicalHeight = preset.physicalHeight,
            physicalUnit = preset.unit,
            dpi = preset.dpi,
            bleedRatio = if (preset.mode == DesignStudioMode.PRINT) 0.03f else 0f,
            safeMarginRatio = if (preset.mode == DesignStudioMode.PRINT) 0.07f else 0.05f,
            background = bg,
            layers = emptyList()
        )
    }

    val thumbnailTemplates: List<DesignTemplateSpec> = listOf(
        DesignTemplateSpec(
            id = "tpl_thumb_viral_split",
            mode = DesignStudioMode.THUMBNAIL,
            title = "Viral Bold Contrast",
            subtitle = "1280×720 • High-contrast headline + reaction badge + arrow",
            presetId = "thumb_yt_hd",
            accentColorArgb = 0xFFEF4444
        ) {
            val p = thumbnailPresets[0]
            createBlankDocument(p, "Viral Bold Thumbnail").copy(
                background = DesignBackgroundSpec(DesignBackgroundType.LINEAR_GRADIENT, 0xFF090D16, 0xFF311042, 125f),
                layers = listOf(
                    DesignLayer.ShapeLayer(
                        name = "Accent Burst",
                        xNorm = 0.78f, yNorm = 0.25f, widthNorm = 0.22f, heightNorm = 0.34f,
                        shape = DesignVectorShape.BURST, fillColorArgb = 0xFFF59E0B, strokeColorArgb = 0xFFFFFFFF
                    ),
                    DesignLayer.TextLayer(
                        name = "Badge Label",
                        xNorm = 0.78f, yNorm = 0.25f, widthNorm = 0.22f, heightNorm = 0.14f,
                        text = "NEW!", fontSizeNormalized = 0.075f, textColorArgb = 0xFF0F172A,
                        strokeColorArgb = 0xFFFFFFFF, strokeWidthNorm = 0.002f, rotationDeg = -8f
                    ),
                    DesignLayer.TextLayer(
                        name = "Main Headline",
                        xNorm = 0.38f, yNorm = 0.42f, widthNorm = 0.62f, heightNorm = 0.34f,
                        text = "STOP MAKING\nTHIS MISTAKE", fontSizeNormalized = 0.125f,
                        textColorArgb = 0xFFFFFFFF, bgHighlightArgb = 0xCCEF4444, strokeColorArgb = 0xFF000000
                    ),
                    DesignLayer.ShapeLayer(
                        name = "Pointer Arrow",
                        xNorm = 0.64f, yNorm = 0.72f, widthNorm = 0.22f, heightNorm = 0.14f,
                        shape = DesignVectorShape.ARROW, fillColorArgb = 0xFF22D3EE, strokeColorArgb = 0xFFFFFFFF, rotationDeg = -18f
                    )
                )
            )
        },
        DesignTemplateSpec(
            id = "tpl_thumb_tech_fhd",
            mode = DesignStudioMode.THUMBNAIL,
            title = "Tech Review Pro",
            subtitle = "1920×1080 • Neon bar + crisp 3-word punchline",
            presetId = "thumb_yt_fhd",
            accentColorArgb = 0xFF38BDF8
        ) {
            val p = thumbnailPresets[1]
            createBlankDocument(p, "Tech Review Thumbnail").copy(
                background = DesignBackgroundSpec(DesignBackgroundType.RADIAL_GRADIENT, 0xFF0EA5E9, 0xFF090D16, 0f),
                layers = listOf(
                    DesignLayer.ShapeLayer(
                        name = "Tag Pill",
                        xNorm = 0.24f, yNorm = 0.20f, widthNorm = 0.28f, heightNorm = 0.12f,
                        shape = DesignVectorShape.BADGE, fillColorArgb = 0xFFFACC15, strokeColorArgb = 0xFF0F172A
                    ),
                    DesignLayer.TextLayer(
                        name = "Tag Text",
                        xNorm = 0.24f, yNorm = 0.20f, widthNorm = 0.26f, heightNorm = 0.10f,
                        text = "2026 TEST", fontSizeNormalized = 0.055f, textColorArgb = 0xFF0F172A, strokeWidthNorm = 0f
                    ),
                    DesignLayer.TextLayer(
                        name = "Headline",
                        xNorm = 0.48f, yNorm = 0.56f, widthNorm = 0.80f, heightNorm = 0.36f,
                        text = "HONEST REVIEW\nAFTER 30 DAYS", fontSizeNormalized = 0.12f,
                        textColorArgb = 0xFFFFFFFF, strokeColorArgb = 0xFF020617
                    )
                )
            )
        },
        DesignTemplateSpec(
            id = "tpl_thumb_shorts_hook",
            mode = DesignStudioMode.THUMBNAIL,
            title = "Shorts / Reels Cover",
            subtitle = "1080×1920 • Safe-zone vertical hook banner",
            presetId = "thumb_shorts",
            accentColorArgb = 0xFFA855F7
        ) {
            val p = thumbnailPresets[2]
            createBlankDocument(p, "Shorts Cover").copy(
                background = DesignBackgroundSpec(DesignBackgroundType.LINEAR_GRADIENT, 0xFF4C1D95, 0xFF0F172A, 160f),
                layers = listOf(
                    DesignLayer.TextLayer(
                        name = "Hook Banner",
                        xNorm = 0.5f, yNorm = 0.36f, widthNorm = 0.82f, heightNorm = 0.24f,
                        text = "3 SECRETS NOBODY\nTELLS CREATORS", fontSizeNormalized = 0.088f,
                        textColorArgb = 0xFFFFFFFF, bgHighlightArgb = 0xFF10B981
                    )
                )
            )
        }
    )

    val graphicsTemplates: List<DesignTemplateSpec> = listOf(
        DesignTemplateSpec(
            id = "tpl_gfx_social_promo",
            mode = DesignStudioMode.GRAPHICS,
            title = "Social Promo Card",
            subtitle = "1080×1080 • Launch announcement & CTA pill",
            presetId = "gfx_social_card",
            accentColorArgb = 0xFF38BDF8
        ) {
            val p = graphicsPresets[0]
            createBlankDocument(p, "Social Promo Card").copy(
                background = DesignBackgroundSpec(DesignBackgroundType.LINEAR_GRADIENT, 0xFF1D4ED8, 0xFF7C3AED, 135f),
                layers = listOf(
                    DesignLayer.ShapeLayer(
                        name = "Frame Card",
                        xNorm = 0.5f, yNorm = 0.5f, widthNorm = 0.84f, heightNorm = 0.78f,
                        shape = DesignVectorShape.ROUNDED_RECT, fillColorArgb = 0x33090D16, strokeColorArgb = 0x88FFFFFF
                    ),
                    DesignLayer.TextLayer(
                        name = "Title",
                        xNorm = 0.5f, yNorm = 0.38f, widthNorm = 0.74f, heightNorm = 0.24f,
                        text = "NEW EPISODE\nSTREAMING NOW", fontSizeNormalized = 0.09f
                    ),
                    DesignLayer.ShapeLayer(
                        name = "CTA Badge",
                        xNorm = 0.5f, yNorm = 0.72f, widthNorm = 0.44f, heightNorm = 0.11f,
                        shape = DesignVectorShape.BADGE, fillColorArgb = 0xFF00E5FF, strokeColorArgb = 0xFFFFFFFF
                    ),
                    DesignLayer.TextLayer(
                        name = "CTA Text",
                        xNorm = 0.5f, yNorm = 0.72f, widthNorm = 0.40f, heightNorm = 0.08f,
                        text = "LISTEN FREE", fontSizeNormalized = 0.048f, textColorArgb = 0xFF0F172A, strokeWidthNorm = 0f
                    )
                )
            )
        },
        DesignTemplateSpec(
            id = "tpl_gfx_nasheed_quote",
            mode = DesignStudioMode.GRAPHICS,
            title = "Lyrics & Nasheed Quote",
            subtitle = "1080×1350 • Verse showcase + author signature",
            presetId = "gfx_quote_card",
            accentColorArgb = 0xFF10B981
        ) {
            val p = graphicsPresets[1]
            createBlankDocument(p, "Nasheed & Lyrics Quote").copy(
                background = DesignBackgroundSpec(DesignBackgroundType.LINEAR_GRADIENT, 0xFF064E3B, 0xFF0F172A, 150f),
                layers = listOf(
                    DesignLayer.TextLayer(
                        name = "Quote Verse",
                        xNorm = 0.5f, yNorm = 0.45f, widthNorm = 0.82f, heightNorm = 0.42f,
                        text = "“Gratitude turns every moment\ninto quiet light.”", fontSizeNormalized = 0.068f,
                        textColorArgb = 0xFFFEF3C7, isBold = false, isItalic = true
                    ),
                    DesignLayer.TextLayer(
                        name = "Attribution",
                        xNorm = 0.5f, yNorm = 0.78f, widthNorm = 0.60f, heightNorm = 0.10f,
                        text = "— AR CREATOR STUDIO", fontSizeNormalized = 0.038f, textColorArgb = 0xFF6EE7B7, strokeWidthNorm = 0f
                    )
                )
            )
        },
        DesignTemplateSpec(
            id = "tpl_gfx_logo_badge",
            mode = DesignStudioMode.GRAPHICS,
            title = "Logo Badge (Transparent)",
            subtitle = "1024×1024 • Alpha-preserved PNG for Video overlays",
            presetId = "gfx_logo_badge",
            accentColorArgb = 0xFFF97316
        ) {
            val p = graphicsPresets[2]
            createBlankDocument(p, "Creator Logo Badge").copy(
                background = DesignBackgroundSpec(DesignBackgroundType.TRANSPARENT, 0x00000000, 0x00000000, 0f),
                layers = listOf(
                    DesignLayer.ShapeLayer(
                        name = "Badge Circle",
                        xNorm = 0.5f, yNorm = 0.5f, widthNorm = 0.72f, heightNorm = 0.72f,
                        shape = DesignVectorShape.CIRCLE, fillColorArgb = 0xFF0F172A, strokeColorArgb = 0xFF38BDF8, strokeWidthNorm = 0.015f
                    ),
                    DesignLayer.TextLayer(
                        name = "Monogram",
                        xNorm = 0.5f, yNorm = 0.50f, widthNorm = 0.55f, heightNorm = 0.30f,
                        text = "AR\nSTUDIO", fontSizeNormalized = 0.12f, textColorArgb = 0xFF38BDF8
                    )
                )
            )
        },
        DesignTemplateSpec(
            id = "tpl_gfx_lower_third",
            mode = DesignStudioMode.GRAPHICS,
            title = "Lower-Third Overlay (Transparent)",
            subtitle = "1920×360 • Alpha PNG speaker banner for Video Editor",
            presetId = "gfx_lower_third",
            accentColorArgb = 0xFFEC4899
        ) {
            val p = graphicsPresets[4]
            createBlankDocument(p, "Speaker Lower-Third").copy(
                background = DesignBackgroundSpec(DesignBackgroundType.TRANSPARENT, 0x00000000, 0x00000000, 0f),
                layers = listOf(
                    DesignLayer.ShapeLayer(
                        name = "Banner Bar",
                        xNorm = 0.42f, yNorm = 0.52f, widthNorm = 0.74f, heightNorm = 0.64f,
                        shape = DesignVectorShape.ROUNDED_RECT, fillColorArgb = 0xE60F172A, strokeColorArgb = 0xFF00E5FF, strokeWidthNorm = 0.012f
                    ),
                    DesignLayer.TextLayer(
                        name = "Speaker Name",
                        xNorm = 0.40f, yNorm = 0.42f, widthNorm = 0.64f, heightNorm = 0.32f,
                        text = "HOST NAME", fontSizeNormalized = 0.22f, alignment = DesignTextAlignment.START, textColorArgb = 0xFFFFFFFF
                    ),
                    DesignLayer.TextLayer(
                        name = "Subtitle Role",
                        xNorm = 0.40f, yNorm = 0.68f, widthNorm = 0.64f, heightNorm = 0.22f,
                        text = "Creator & Producer", fontSizeNormalized = 0.12f, isBold = false, alignment = DesignTextAlignment.START, textColorArgb = 0xFF38BDF8, strokeWidthNorm = 0f
                    )
                )
            )
        },
        DesignTemplateSpec(
            id = "tpl_gfx_watermark",
            mode = DesignStudioMode.GRAPHICS,
            title = "Channel Watermark",
            subtitle = "800×800 • Subtle semi-transparent corner stamp",
            presetId = "gfx_watermark",
            accentColorArgb = 0xFF94A3B8
        ) {
            val p = graphicsPresets[3]
            createBlankDocument(p, "Channel Watermark").copy(
                background = DesignBackgroundSpec(DesignBackgroundType.TRANSPARENT, 0x00000000, 0x00000000, 0f),
                layers = listOf(
                    DesignLayer.ShapeLayer(
                        name = "Watermark Ring",
                        xNorm = 0.5f, yNorm = 0.5f, widthNorm = 0.78f, heightNorm = 0.28f,
                        shape = DesignVectorShape.BADGE, fillColorArgb = 0x990F172A, strokeColorArgb = 0xCCFFFFFF, opacity = 0.8f
                    ),
                    DesignLayer.TextLayer(
                        name = "Handle",
                        xNorm = 0.5f, yNorm = 0.5f, widthNorm = 0.70f, heightNorm = 0.20f,
                        text = "@YOURCHANNEL", fontSizeNormalized = 0.085f, textColorArgb = 0xFFFFFFFF, opacity = 0.85f
                    )
                )
            )
        },
        DesignTemplateSpec(
            id = "tpl_gfx_podcast_cover",
            mode = DesignStudioMode.GRAPHICS,
            title = "Podcast Cover Art",
            subtitle = "1400×1400 • Square show artwork",
            presetId = "gfx_podcast_cover",
            accentColorArgb = 0xFF8B5CF6
        ) {
            val p = graphicsPresets[5]
            createBlankDocument(p, "Podcast Cover Art").copy(
                background = DesignBackgroundSpec(DesignBackgroundType.RADIAL_GRADIENT, 0xFF7C3AED, 0xFF0F172A, 0f),
                layers = listOf(
                    DesignLayer.TextLayer(
                        name = "Show Title",
                        xNorm = 0.5f, yNorm = 0.42f, widthNorm = 0.80f, heightNorm = 0.30f,
                        text = "CREATOR\nVOICE", fontSizeNormalized = 0.12f, textColorArgb = 0xFFFFFFFF
                    ),
                    DesignLayer.TextLayer(
                        name = "Tagline",
                        xNorm = 0.5f, yNorm = 0.72f, widthNorm = 0.70f, heightNorm = 0.10f,
                        text = "WEEKLY AUDIO STORIES", fontSizeNormalized = 0.045f, textColorArgb = 0xFFFDE047, strokeWidthNorm = 0f
                    )
                )
            )
        }
    )

    val printTemplates: List<DesignTemplateSpec> = listOf(
        DesignTemplateSpec(
            id = "tpl_print_a4_flyer",
            mode = DesignStudioMode.PRINT,
            title = "A4 Event Flyer (300 DPI)",
            subtitle = "210×297 mm • 2480×3508 px + QR RSVP",
            presetId = "print_a4",
            accentColorArgb = 0xFF2563EB
        ) {
            val p = printPresets[0]
            createBlankDocument(p, "A4 Event Flyer").copy(
                background = DesignBackgroundSpec(DesignBackgroundType.SOLID, 0xFFF8FAFC, 0xFFF8FAFC, 0f),
                layers = listOf(
                    DesignLayer.ShapeLayer(
                        name = "Header Banner",
                        xNorm = 0.5f, yNorm = 0.22f, widthNorm = 0.88f, heightNorm = 0.26f,
                        shape = DesignVectorShape.ROUNDED_RECT, fillColorArgb = 0xFF0F172A, strokeColorArgb = 0xFF38BDF8
                    ),
                    DesignLayer.TextLayer(
                        name = "Event Title",
                        xNorm = 0.5f, yNorm = 0.22f, widthNorm = 0.80f, heightNorm = 0.18f,
                        text = "CREATOR SUMMIT\n2026", fontSizeNormalized = 0.075f, textColorArgb = 0xFFFFFFFF, strokeWidthNorm = 0f
                    ),
                    DesignLayer.TextLayer(
                        name = "Body Details",
                        xNorm = 0.5f, yNorm = 0.52f, widthNorm = 0.82f, heightNorm = 0.22f,
                        text = "Workshops • Audio Mastering • Video Storytelling\nSaturday 10:00 AM • Main Hall",
                        fontSizeNormalized = 0.036f, isBold = false, textColorArgb = 0xFF1E293B, strokeWidthNorm = 0f, shadowRadiusNorm = 0f
                    ),
                    DesignLayer.BarcodeLayer(
                        name = "Event QR",
                        xNorm = 0.5f, yNorm = 0.78f, widthNorm = 0.26f, heightNorm = 0.20f,
                        formatName = "QR_CODE", payload = "https://arcreator.studio/event"
                    )
                )
            )
        },
        DesignTemplateSpec(
            id = "tpl_print_business_card",
            mode = DesignStudioMode.PRINT,
            title = "Business Card w/ QR",
            subtitle = "3.5×2 in @ 300 DPI • 1050×600 px",
            presetId = "print_business_card",
            accentColorArgb = 0xFF0EA5E9
        ) {
            val p = printPresets[2]
            createBlankDocument(p, "Creator Business Card").copy(
                background = DesignBackgroundSpec(DesignBackgroundType.LINEAR_GRADIENT, 0xFF0F172A, 0xFF1E293B, 135f),
                layers = listOf(
                    DesignLayer.TextLayer(
                        name = "Creator Name",
                        xNorm = 0.36f, yNorm = 0.36f, widthNorm = 0.54f, heightNorm = 0.22f,
                        text = "ALAMIN CREATOR", fontSizeNormalized = 0.088f, alignment = DesignTextAlignment.START, textColorArgb = 0xFFFFFFFF, strokeWidthNorm = 0f
                    ),
                    DesignLayer.TextLayer(
                        name = "Contact Details",
                        xNorm = 0.36f, yNorm = 0.64f, widthNorm = 0.54f, heightNorm = 0.26f,
                        text = "Video & Audio Producer\ncontact@example.com", fontSizeNormalized = 0.052f, isBold = false, alignment = DesignTextAlignment.START, textColorArgb = 0xFF38BDF8, strokeWidthNorm = 0f
                    ),
                    DesignLayer.BarcodeLayer(
                        name = "Portfolio QR",
                        xNorm = 0.80f, yNorm = 0.50f, widthNorm = 0.24f, heightNorm = 0.42f,
                        formatName = "QR_CODE", payload = "https://arcreator.studio"
                    )
                )
            )
        },
        DesignTemplateSpec(
            id = "tpl_print_merch_label",
            mode = DesignStudioMode.PRINT,
            title = "Merchandise Label w/ Barcode",
            subtitle = "4×3 in @ 300 DPI • Code 128 SKU label",
            presetId = "print_label",
            accentColorArgb = 0xFF10B981
        ) {
            val p = printPresets[7]
            createBlankDocument(p, "Merchandise Label").copy(
                background = DesignBackgroundSpec(DesignBackgroundType.SOLID, 0xFFFFFFFF, 0xFFFFFFFF, 0f),
                layers = listOf(
                    DesignLayer.TextLayer(
                        name = "Product Title",
                        xNorm = 0.5f, yNorm = 0.24f, widthNorm = 0.84f, heightNorm = 0.20f,
                        text = "STUDIO EDITION TEE", fontSizeNormalized = 0.085f, textColorArgb = 0xFF0F172A, strokeWidthNorm = 0f, shadowRadiusNorm = 0f
                    ),
                    DesignLayer.BarcodeLayer(
                        name = "SKU Barcode",
                        xNorm = 0.5f, yNorm = 0.66f, widthNorm = 0.72f, heightNorm = 0.34f,
                        formatName = "CODE_128", payload = "ARCS-2026-001", includeHumanReadableText = true
                    )
                )
            )
        }
    )

    fun templatesFor(mode: DesignStudioMode): List<DesignTemplateSpec> = when (mode) {
        DesignStudioMode.THUMBNAIL -> thumbnailTemplates
        DesignStudioMode.GRAPHICS -> graphicsTemplates
        DesignStudioMode.PRINT -> printTemplates
    }

    val headlinePresets: List<String> = listOf(
        "STOP DOING THIS!",
        "TOP 5 SECRETS",
        "FULL GUIDE 2026",
        "HONEST REVIEW",
        "BEFORE & AFTER"
    )
}
