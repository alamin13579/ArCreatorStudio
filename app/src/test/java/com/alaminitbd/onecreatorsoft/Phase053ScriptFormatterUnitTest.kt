package com.alaminitbd.onecreatorsoft

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.alaminitbd.onecreatorsoft.data.AppDatabase
import com.alaminitbd.onecreatorsoft.data.ScriptLibraryEntity
import com.alaminitbd.onecreatorsoft.data.ScriptLibraryRepository
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.ui.toolbox.FormatterPlatform
import com.alaminitbd.onecreatorsoft.ui.toolbox.ScriptFormatterEngine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class Phase053ScriptFormatterUnitTest {

    private val sampleScript = """
        Here is why most creator videos lose attention in three seconds.    
        
        
        First, start with a clear visual subject instead of a slow greeting. Second, keep audio crisp and close to the mic. Third, cut dead pauses before uploading so pacing stays tight.   
        Try this checklist on your next upload!
    """.trimIndent()

    @Test
    fun validateSourceRejectsBlankAndAcceptsValidText() {
        assertNotNull(ScriptFormatterEngine.validateSource("   \n  "))
        assertNull(ScriptFormatterEngine.validateSource(sampleScript))
    }

    @Test
    fun formatOfflineSupportsAllFourPlatformsAndPreservesOriginalVerbatim() {
        val youtubeLong = ScriptFormatterEngine.formatOffline(sampleScript, FormatterPlatform.YOUTUBE_LONG)
        assertEquals(sampleScript, youtubeLong.originalText)
        assertTrue(youtubeLong.formattedText.contains("[HOOK]"))
        assertTrue(youtubeLong.formattedText.contains("[MAIN BODY]"))
        assertTrue(youtubeLong.formattedText.contains("[DESCRIPTION & TAGS]"))
        assertFalse(youtubeLong.isAiRewrite)

        val shorts = ScriptFormatterEngine.formatOffline(sampleScript, FormatterPlatform.YOUTUBE_SHORTS)
        assertEquals(sampleScript, shorts.originalText)
        assertTrue(shorts.formattedText.contains("[0-3s HOOK]"))
        assertTrue(shorts.formattedText.contains("[CORE BEATS]"))
        assertTrue(shorts.formattedText.contains("[SHORTS CAPTION]"))

        val reels = ScriptFormatterEngine.formatOffline(sampleScript, FormatterPlatform.INSTAGRAM_REELS)
        assertEquals(sampleScript, reels.originalText)
        assertTrue(reels.formattedText.contains("[REELS HOOK]"))
        assertTrue(reels.formattedText.contains("[SCENE FLOW]"))
        assertTrue(reels.formattedText.contains("[IG CAPTION]"))

        val tiktok = ScriptFormatterEngine.formatOffline(sampleScript, FormatterPlatform.TIKTOK)
        assertEquals(sampleScript, tiktok.originalText)
        assertTrue(tiktok.formattedText.contains("[PATTERN INTERRUPT HOOK]"))
        assertTrue(tiktok.formattedText.contains("[RAPID SPOKEN LINES]"))
        assertTrue(tiktok.formattedText.contains("[TIKTOK CAPTION]"))
    }

    @Test
    fun formatOfflineProducesAccurateDiffCounts() {
        val result = ScriptFormatterEngine.formatOffline(sampleScript, FormatterPlatform.YOUTUBE_SHORTS)
        assertTrue(result.diff.originalWordCount > 0)
        assertTrue(result.diff.formattedWordCount >= result.diff.originalWordCount)
        assertTrue(result.diff.formattedLineCount > result.diff.originalLineCount)
        assertTrue(result.diff.appliedChanges.isNotEmpty())
    }

    @Test
    fun buildAiRewritePromptContainsPlatformLanguageAndNoFakeClaimsRule() {
        val prompt = ScriptFormatterEngine.buildAiRewritePrompt(
            sourceScript = sampleScript,
            platform = FormatterPlatform.INSTAGRAM_REELS,
            language = AppLanguage.URDU
        )
        assertTrue(prompt.contains("Instagram Reels"))
        assertTrue(prompt.contains("Urdu (ur)"))
        assertTrue(prompt.contains("Do not invent fake metrics"))
        assertTrue(prompt.contains("loose attention") || prompt.contains("three seconds"))
    }

    @Test
    fun saveFormattedCopyCreatesNewEntityWithoutModifyingOriginalInRoom() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = ScriptLibraryRepository(db.scriptLibraryDao())
            val original = ScriptLibraryEntity(
                id = "orig-script-1",
                title = "Lighting Basics",
                content = sampleScript,
                category = "General Scripts",
                language = "en"
            )
            repo.saveScript(original)

            val formatted = ScriptFormatterEngine.formatOffline(sampleScript, FormatterPlatform.TIKTOK)
            val newCopy = ScriptFormatterEngine.buildNewFormattedScriptEntity(
                originalTitle = original.title,
                originalCategory = original.category,
                platform = FormatterPlatform.TIKTOK,
                language = AppLanguage.ENGLISH,
                formattedText = formatted.formattedText
            )
            repo.saveScript(newCopy)

            val all = repo.allScripts.first()
            assertEquals(2, all.size)
            val fetchedOrig = all.first { it.id == "orig-script-1" }
            val fetchedCopy = all.first { it.id == newCopy.id }
            assertEquals(sampleScript, fetchedOrig.content)
            assertNotEquals(original.id, fetchedCopy.id)
            assertTrue(fetchedCopy.title.contains("TikTok"))
            assertTrue(fetchedCopy.content.contains("[PATTERN INTERRUPT HOOK]"))
        } finally {
            db.close()
        }
    }
}
