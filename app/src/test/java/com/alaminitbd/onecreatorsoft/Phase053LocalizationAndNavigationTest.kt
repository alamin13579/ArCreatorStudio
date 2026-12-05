package com.alaminitbd.onecreatorsoft

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.alaminitbd.onecreatorsoft.data.AppDatabase
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import com.alaminitbd.onecreatorsoft.ui.screens.buildHomeTools
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase053LocalizationAndNavigationTest {

    private val phase053Keys = listOf(
        "filter_offline",
        "after_label",
        "ai_rewrite_online",
        "apply_checksum",
        "apply_resize_compress",
        "aspect_ratio_lock",
        "barcode_1d_mode_tab",
        "barcode_color_safe",
        "barcode_empty_hint",
        "barcode_format_label",
        "barcode_saved_pictures",
        "before_label",
        "camera_unavailable_error",
        "change_image",
        "compression_section_title",
        "confirm_delete_file_msg",
        "confirm_delete_file_title",
        "confirm_open_scanned_url_desc",
        "confirm_open_scanned_url_title",
        "copy_content",
        "corner_radius_label",
        "device_available_storage",
        "dimensions_label",
        "drop_shadow_label",
        "export_failed",
        "file_name_label",
        "format_label",
        "format_offline",
        "formatted_preview",
        "formatter_ai_empty_error",
        "formatter_ai_error",
        "formatter_offline_notice",
        "formatter_saved_copy_success",
        "formatting_diff_summary",
        "generate_ai_hooks",
        "height_px",
        "hook_ai_empty_error",
        "hook_ai_error",
        "hook_generator_subtitle",
        "hook_generator_title",
        "hook_offline_fallback_notice",
        "hook_styles_label",
        "hook_topic_hint",
        "hook_topic_label",
        "hook_variations_heading",
        "image_info_heading",
        "image_invalid_dimensions",
        "image_load_error",
        "image_preview",
        "image_process_error",
        "image_saved_separately",
        "image_tools_empty_desc",
        "image_tools_empty_title",
        "image_tools_subtitle",
        "image_tools_title",
        "import_txt_docx",
        "larger_label",
        "lines_label",
        "load_from_library",
        "low_contrast_scan_warning",
        "managed_storage_total",
        "mockup_background_label",
        "mockup_caption_optional",
        "mockup_empty_desc",
        "mockup_empty_title",
        "mockup_layout_label",
        "mockup_lightweight_note",
        "mockup_preview",
        "mockup_short",
        "mockup_tools_title",
        "no_label",
        "no_scripts_found",
        "offline_template_badge",
        "offline_templates",
        "open_app_settings",
        "open_link",
        "original_label",
        "original_preserved_preview",
        "original_size_label",
        "output_size_label",
        "padding_label",
        "paragraphs_label",
        "pick_library_script_title",
        "platform_label",
        "png_lossless_note",
        "qr_color_label",
        "qr_content_type",
        "qr_empty_hint",
        "qr_mode_tab",
        "quality_label",
        "quiet_zone_label",
        "resize_section_title",
        "save_as_new_script",
        "save_as_png",
        "save_copy",
        "saved_new_file_note",
        "scan_again",
        "scan_from_image",
        "scan_now",
        "scanner_image_error",
        "scanner_no_code_in_image",
        "scanner_permission_rationale",
        "scanner_subtitle",
        "scanner_supported_formats_hint",
        "scanner_title",
        "script_formatter_subtitle",
        "script_formatter_title",
        "select_image",
        "share",
        "share_code",
        "show_human_readable_digits",
        "size_change_label",
        "smaller_label",
        "source_script_hint",
        "source_script_label",
        "storage_categories_heading",
        "storage_file_missing",
        "storage_files_unit",
        "storage_inspector_subtitle",
        "storage_inspector_title",
        "storage_largest_files",
        "storage_measurement_unavailable",
        "storage_no_files",
        "toggle_torch",
        "transparency_label",
        "use_offline_templates_instead",
        "width_px",
        "wifi_manual_connect_note",
        "wifi_network_label",
        "wifi_security_label",
        "words_label",
        "yes_label"
    )

    @Test
    fun allPhase053StringsResolveNonBlankInAllFiveLanguages() {
        for (lang in AppLanguage.values()) {
            for (key in phase053Keys) {
                val resolved = Strings.get(lang, key)
                assertTrue("Blank string for $key in $lang", resolved.isNotBlank())
                assertNotEquals("Unresolved key fallback for $key in $lang", key, resolved)
            }
        }
    }

    @Test
    fun homeToolsIncludeAllPhase053FeaturesWithoutComingSoonFlag() {
        val expectedIds = listOf(
            "qr_code",
            "qr_scanner",
            "image_tools",
            "image_mockup",
            "storage_inspector",
            "hook_generator",
            "script_formatter",
            "script_lib"
        )
        for (lang in AppLanguage.values()) {
            val tools = buildHomeTools(lang).associateBy { it.id }
            for (id in expectedIds) {
                val item = tools[id]
                assertTrue("Missing $id in buildHomeTools($lang)", item != null)
                assertFalse("$id must NOT be ComingSoon", item!!.isSoon)
            }
        }
    }

    @Test
    fun rtlFlagsAndRoomSchemaVersionRemainsV5() {
        assertTrue(AppLanguage.ARABIC.isRtl)
        assertTrue(AppLanguage.URDU.isRtl)
        assertFalse(AppLanguage.BANGLA.isRtl)
        assertFalse(AppLanguage.ENGLISH.isRtl)
        assertFalse(AppLanguage.HINDI.isRtl)

        val db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            AppDatabase::class.java
        ).allowMainThreadQueries().build()
        try {
            assertTrue(db.openHelper.readableDatabase.version >= 5)
        } finally {
            db.close()
        }
    }
}
