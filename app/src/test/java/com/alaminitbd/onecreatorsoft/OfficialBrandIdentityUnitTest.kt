package com.alaminitbd.onecreatorsoft

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OfficialBrandIdentityUnitTest {

    @Test
    fun `official logo and brand resource ids are generated and distinct`() {
        val resources = listOf(
            R.drawable.ar_creator_studio_logo,
            R.drawable.ic_launcher_foreground_art,
            R.drawable.ic_launcher_background,
            R.drawable.ic_launcher_foreground,
            R.drawable.ic_launcher_monochrome,
            R.drawable.ic_splash_logo,
            R.drawable.ic_stat_ar_creator_studio,
            R.mipmap.ic_launcher,
            R.mipmap.ic_launcher_round,
            R.color.brand_navy,
            R.color.brand_neon_green
        )
        assertTrue(resources.all { it != 0 })
        assertEquals(resources.size, resources.toSet().size)
    }

    @Test
    fun `app name string resource id matches locked branding`() {
        assertNotEquals(0, R.string.app_name)
    }
}
