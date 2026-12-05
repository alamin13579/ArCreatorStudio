package com.alaminitbd.onecreatorsoft

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.alaminitbd.onecreatorsoft.data.ScriptLibraryDao
import com.alaminitbd.onecreatorsoft.data.ScriptLibraryEntity
import com.alaminitbd.onecreatorsoft.data.ScriptLibraryRepository
import com.alaminitbd.onecreatorsoft.ui.script.ScriptImportExportUtil
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ScriptLibraryUnitTest {

    @Test
    fun testScriptLibraryEntityCreationAndDefaults() {
        val entity = ScriptLibraryEntity(
            title = "Test Gojol",
            content = "Salam ya salam...",
            category = "Gojol",
            language = "bn",
            author = "Alamin",
            isFavorite = true,
            tags = "gojol, islamic"
        )

        assertNotNull(entity.id)
        assertEquals("Test Gojol", entity.title)
        assertEquals("Salam ya salam...", entity.content)
        assertEquals("Gojol", entity.category)
        assertEquals("bn", entity.language)
        assertEquals("Alamin", entity.author)
        assertTrue(entity.isFavorite)
        assertEquals("gojol, islamic", entity.tags)
        assertEquals(0f, entity.lastReadPosition, 0.001f)
    }

    @Test
    fun testLrcTimestampParsing() {
        val lrcContent = """
            [00:12.34]First line of lyrics
            [01:05.50]Second line with Arabic ترحيب
            [02:10.00]Third line with Bengali সালাম
        """.trimIndent()

        val parsed = ScriptImportExportUtil.parseLrcContent(lrcContent)
        assertEquals(3, parsed.size)
        assertEquals(12340L, parsed[0].timeMs)
        assertEquals("First line of lyrics", parsed[0].text)
        assertEquals(65500L, parsed[1].timeMs)
        assertEquals("Second line with Arabic ترحيب", parsed[1].text)
        assertEquals(130000L, parsed[2].timeMs)
        assertEquals("Third line with Bengali সালাম", parsed[2].text)
    }

    @Test
    fun testUnicodePreservationBengaliArabicUrdu() {
        val bnText = "আমার সোনার বাংলা, আমি তোমায় ভালোবাসি।"
        val arText = "الْحَمْدُ لِلَّهِ رَبِّ الْعَالَمِينَ"
        val urText = "اردو ادب اور شاعری کی دنیا میں خوش آمدید"

        val entity = ScriptLibraryEntity(
            title = "Unicode Test",
            content = "$bnText\n$arText\n$urText",
            language = "bn"
        )

        assertTrue(entity.content.contains(bnText))
        assertTrue(entity.content.contains(arText))
        assertTrue(entity.content.contains(urText))
    }

    @Test
    fun testTeleprompterScrollPositionRestorationAndCalculations() {
        val content = (1..100).joinToString("\n") { "Line number $it text content for scrolling test" }
        val entity = ScriptLibraryEntity(
            title = "Long Prompter Script",
            content = content,
            lastReadPosition = 0.45f
        )

        assertEquals(0.45f, entity.lastReadPosition, 0.001f)

        // Simulate speed & position updates
        val scrollMax = 2000f
        val currentScroll = scrollMax * entity.lastReadPosition
        assertEquals(900f, currentScroll, 0.1f)
    }

    @Test
    fun testScriptFilteringAndSearchLogic() {
        val s1 = ScriptLibraryEntity(title = "Morning Podcast Intro", content = "Welcome tech", category = "Podcast", tags = "tech, podcast")
        val s2 = ScriptLibraryEntity(title = "Gojol Al-Badar", content = "Badarer prantore...", category = "Gojol", tags = "gojol, nasheed")
        val s3 = ScriptLibraryEntity(title = "Poetry Night", content = "Sajher akashe...", category = "Poetry", tags = "poetry")

        val list = listOf(s1, s2, s3)

        // Search query
        val searchResult = list.filter { it.title.contains("Podcast", true) || it.content.contains("Podcast", true) }
        assertEquals(1, searchResult.size)
        assertEquals("Morning Podcast Intro", searchResult[0].title)

        // Category filter
        val gojolFilter = list.filter { it.category.equals("Gojol", true) }
        assertEquals(1, gojolFilter.size)
        assertEquals("Gojol Al-Badar", gojolFilter[0].title)
    }

    @Test
    fun testFavoriteToggleAndCrudSimulation() {
        var script = ScriptLibraryEntity(title = "Initial Title", content = "Content")
        assertFalse(script.isFavorite)

        // Toggle Favorite
        script = script.copy(isFavorite = true, updatedAt = System.currentTimeMillis())
        assertTrue(script.isFavorite)

        // Update Title & Content
        script = script.copy(title = "Updated Title", content = "Updated Content")
        assertEquals("Updated Title", script.title)
        assertEquals("Updated Content", script.content)
    }

    @Test
    fun testDefaultScriptSeedingIdempotencyAcrossMultipleInvocations() = runBlocking {
        // In-memory fake DAO for testing repository seeding logic
        val storedScripts = mutableMapOf<String, ScriptLibraryEntity>()
        val fakeDao = object : ScriptLibraryDao {
            override fun getAllScripts() = flowOf(storedScripts.values.toList())
            override suspend fun getScriptById(id: String): ScriptLibraryEntity? = storedScripts[id]
            override fun getScriptsByCategory(category: String) = flowOf(storedScripts.values.filter { it.category == category })
            override fun getFavoriteScripts() = flowOf(storedScripts.values.filter { it.isFavorite })
            override fun searchScripts(query: String) = flowOf(storedScripts.values.filter { it.title.contains(query) })
            override suspend fun insertScript(script: ScriptLibraryEntity) { storedScripts[script.id] = script }
            override suspend fun updateScript(script: ScriptLibraryEntity) { storedScripts[script.id] = script }
            override suspend fun setFavorite(id: String, isFavorite: Boolean, updatedAt: Long) {
                storedScripts[id]?.let { storedScripts[id] = it.copy(isFavorite = isFavorite, updatedAt = updatedAt) }
            }
            override suspend fun updateLastReadPosition(id: String, position: Float, updatedAt: Long) {
                storedScripts[id]?.let { storedScripts[id] = it.copy(lastReadPosition = position, updatedAt = updatedAt) }
            }
            override suspend fun deleteScript(script: ScriptLibraryEntity) { storedScripts.remove(script.id) }
            override suspend fun deleteScriptById(id: String) { storedScripts.remove(id) }
        }

        val repository = ScriptLibraryRepository(fakeDao)

        // 1. Initial Seeding
        repository.seedDefaultScriptsIfNeeded()
        assertEquals(4, storedScripts.size)

        // 2. Simulate User modifying one of the seeded scripts
        val modifiedGojol = storedScripts["default-gojol-bn-01"]!!.copy(content = "User customized Gojol lines")
        storedScripts["default-gojol-bn-01"] = modifiedGojol

        // 3. Repeated Seeding invocations (e.g. user visits the screen 10 times)
        for (i in 1..10) {
            repository.seedDefaultScriptsIfNeeded()
        }

        // Must still have exactly 4 scripts (NO duplicate scripts created)
        assertEquals(4, storedScripts.size)
        // User customization MUST be preserved
        assertEquals("User customized Gojol lines", storedScripts["default-gojol-bn-01"]?.content)
    }

    @Test
    fun testUnicodePdfExportBengaliArabicUrduAndMixedLanguage() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        // 1. Bengali Test Script (with conjuncts)
        val bnScript = ScriptLibraryEntity(
            id = "test_bn_pdf",
            title = "বাংলা গজল ও কবিতা",
            content = "সালাম সালাম হাজার সালাম সকল শহীদ স্মরণে।\nযুক্তবর্ণ পরীক্ষা: ক্ষ, ঙ্গ, ঞ্চ, ঞ্জ, ত্ত, ষ্ণ, ষ্ঠ।\nবাংলার মাটি বাংলার জল, সুন্দর গো মোদের আশা।",
            category = "Gojol",
            language = "bn",
            author = "কাজী নজরুল ইসলাম"
        )
        val bnPdf = ScriptImportExportUtil.exportToPdf(context, bnScript)
        assertNotNull(bnPdf)
        assertTrue(bnPdf!!.exists())
        assertTrue(bnPdf.length() > 0)

        // 2. Arabic Test Script (with tashkeel and ligatures)
        val arScript = ScriptLibraryEntity(
            id = "test_ar_pdf",
            title = "تطلعات الصباح والبودكاست",
            content = "بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ\nالْحَمْدُ لِلَّهِ رَبِّ الْعَالَمِينَ الرَّحْمَٰنِ الرَّحِيمِ مَالِكِ يَوْمِ الدِّينِ.\nمرحباً بكم في حلقة البودكاست الرقمية.",
            category = "Podcast",
            language = "ar",
            author = "أمين"
        )
        val arPdf = ScriptImportExportUtil.exportToPdf(context, arScript)
        assertNotNull(arPdf)
        assertTrue(arPdf!!.exists())
        assertTrue(arPdf.length() > 0)

        // 3. Urdu Test Script
        val urScript = ScriptLibraryEntity(
            id = "test_ur_pdf",
            title = "اردو شاعری اور نعت",
            content = "دل میں ہو یاد تیری گوشہ تنہائی ہو\nپھر تو خلوت میں عجب انجمن آرائی ہو۔\nاردو حروف: ٹ, ڈ, ڑ, ے, ں۔",
            category = "Poetry",
            language = "ur",
            author = "علامہ اقبال"
        )
        val urPdf = ScriptImportExportUtil.exportToPdf(context, urScript)
        assertNotNull(urPdf)
        assertTrue(urPdf!!.exists())
        assertTrue(urPdf.length() > 0)

        // 4. Multipage Mixed Bilingual Test Script
        val longContent = buildString {
            append("Bilingual Multipage Script Test:\n\n")
            for (i in 1..40) {
                append("Verse $i: আমার সোনার বাংলা আমি তোমায় ভালোবাসি (Verse $i)\n")
                append("البيت $i: مرحبا بكم في الأستوديو الرقمي العربي\n")
            }
        }
        val mixedScript = ScriptLibraryEntity(
            id = "test_mixed_pdf",
            title = "Multipage Mixed Script",
            content = longContent,
            category = "General Scripts",
            language = "en"
        )
        val mixedPdf = ScriptImportExportUtil.exportToPdf(context, mixedScript)
        assertNotNull(mixedPdf)
        assertTrue(mixedPdf!!.exists())
        assertTrue(mixedPdf.length() > 0)

        // Clean up
        bnPdf.delete()
        arPdf.delete()
        urPdf.delete()
        mixedPdf.delete()
    }

    @Test
    fun testTeleprompterFrameBasedScrollCalculations() {
        val basePixelsPerSec = 50f
        val speedMultiplier = 2.0f
        val dtSeconds = 0.016f // ~60 FPS frame time (16ms)

        val distance = dtSeconds * speedMultiplier * basePixelsPerSec
        assertEquals(1.6f, distance, 0.01f)

        // Test debounce threshold
        val lastPersistTime = 1000L
        val immediateNextFrameTime = 1016L
        assertFalse((immediateNextFrameTime - lastPersistTime) >= 1000L)

        val oneSecondLaterTime = 2050L
        assertTrue((oneSecondLaterTime - lastPersistTime) >= 1000L)
    }
}
