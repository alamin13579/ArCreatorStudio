package com.alaminitbd.onecreatorsoft

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.alaminitbd.onecreatorsoft.ui.toolbox.ImageMockupEngine
import com.alaminitbd.onecreatorsoft.ui.toolbox.MockupLayoutPreset
import com.alaminitbd.onecreatorsoft.ui.toolbox.MockupRenderConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase053MockupUnitTest {

    @Test
    fun allMockupLayoutsRenderExactDimensionsAndSaveValidPng() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val sample = Bitmap.createBitmap(640, 360, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(56, 189, 248))
        }

        for (preset in MockupLayoutPreset.values()) {
            val rendered = ImageMockupEngine.renderMockup(
                sourceImage = sample,
                config = MockupRenderConfig(
                    layout = preset,
                    background = ImageMockupEngine.backgrounds.last(),
                    paddingPx = 48,
                    cornerRadiusPx = 28,
                    dropShadow = true,
                    captionText = "Creator Preview"
                )
            )
            assertEquals(preset.outputWidth, rendered.width)
            assertEquals(preset.outputHeight, rendered.height)

            val savedFile = ImageMockupEngine.saveMockupPng(context, rendered, preset).getOrThrow()
            assertTrue(savedFile.exists())
            assertTrue(savedFile.length() > 100L)

            val header = savedFile.inputStream().use { stream ->
                ByteArray(4).also { stream.read(it) }
            }
            assertEquals(0x89.toByte(), header[0])
            assertEquals('P'.code.toByte(), header[1])
            assertEquals('N'.code.toByte(), header[2])
            assertEquals('G'.code.toByte(), header[3])

            val decoded = BitmapFactory.decodeFile(savedFile.absolutePath)
            assertNotNull(decoded)
            assertEquals(preset.outputWidth, decoded.width)
            assertEquals(preset.outputHeight, decoded.height)
            decoded.recycle()

            savedFile.delete()
            rendered.recycle()
        }
        sample.recycle()
    }
}
