package com.alaminitbd.onecreatorsoft

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.alaminitbd.onecreatorsoft.data.AppDatabase
import com.alaminitbd.onecreatorsoft.data.ScriptLibraryRepository
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.ui.toolbox.GeneratedHookItem
import com.alaminitbd.onecreatorsoft.ui.toolbox.HookGeneratorEngine
import com.alaminitbd.onecreatorsoft.ui.toolbox.HookPlatform
import com.alaminitbd.onecreatorsoft.ui.toolbox.HookRequest
import com.alaminitbd.onecreatorsoft.ui.toolbox.HookStyle
import com.alaminitbd.onecreatorsoft.ui.toolbox.HookTone
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class Phase053HookGeneratorUnitTest {

    @Test
    fun validateRequestRejectsBlankTopicAndEmptyStyles() {
        val blankTopicReq = HookRequest(
            topic = "   ",
            audience = "Creators",
            platform = HookPlatform.YOUTUBE_SHORTS,
            language = AppLanguage.ENGLISH,
            tone = HookTone.CURIOSITY,
            styles = listOf(HookStyle.QUESTION)
        )
        assertNotNull(HookGeneratorEngine.validateRequest(blankTopicReq))

        val noStylesReq = blankTopicReq.copy(topic = "Lighting setup", styles = emptyList())
        assertNotNull(HookGeneratorEngine.validateRequest(noStylesReq))

        val validReq = blankTopicReq.copy(topic = "Lighting setup")
        assertNull(HookGeneratorEngine.validateRequest(validReq))
    }

    @Test
    fun buildGeminiPromptIncludesAllRequestFieldsAndSafetyRules() {
        val req = HookRequest(
            topic = "Mobile audio cleanup",
            audience = "Beginner vloggers",
            platform = HookPlatform.YOUTUBE_LONG,
            language = AppLanguage.BANGLA,
            tone = HookTone.PROFESSIONAL,
            styles = listOf(HookStyle.QUESTION, HookStyle.DIRECT_BENEFIT),
            variationCount = 4
        )
        val prompt = HookGeneratorEngine.buildGeminiPrompt(req)
        assertTrue(prompt.contains("Mobile audio cleanup"))
        assertTrue(prompt.contains("Beginner vloggers"))
        assertTrue(prompt.contains("YouTube Long Video"))
        assertTrue(prompt.contains("Bengali (bn)"))
        assertTrue(prompt.contains("Professional"))
        assertTrue(prompt.contains("Question, Direct benefit"))
        assertTrue(prompt.contains("exactly 4"))
        assertTrue(prompt.contains("Do NOT invent fake statistics"))
    }

    @Test
    fun parseAiHookResponseHandlesNumberedStyleBracketsAndPlainBullets() {
        val raw = """
            1. [Question] Why does your dialogue echo even with an expensive mic?
            2) [Direct benefit] Fix room reverb in twenty seconds using one blanket.
            - Try placing the microphone closer than one hand-width away.
        """.trimIndent()

        val parsed = HookGeneratorEngine.parseAiHookResponse(raw, HookStyle.CURIOSITY_GAP)
        assertEquals(3, parsed.size)
        assertEquals("Question", parsed[0].styleLabel)
        assertEquals("Why does your dialogue echo even with an expensive mic?", parsed[0].hookText)
        assertFalse(parsed[0].isOfflineTemplate)

        assertEquals("Direct benefit", parsed[1].styleLabel)
        assertEquals("Curiosity gap", parsed[2].styleLabel)
        assertTrue(parsed[2].hookText.contains("hand-width away"))
    }

    @Test
    fun generateOfflineTemplatesProducesLocalizedDraftsForAllFiveLanguages() {
        AppLanguage.values().forEach { language ->
            val req = HookRequest(
                topic = "Color Grading",
                audience = "Filmmakers",
                platform = HookPlatform.INSTAGRAM_REELS,
                language = language,
                tone = HookTone.STORYTELLING,
                styles = HookStyle.values().toList(),
                variationCount = 6
            )
            val hooks = HookGeneratorEngine.generateOfflineTemplates(req)
            assertEquals(6, hooks.size)
            assertTrue(hooks.all { it.isOfflineTemplate })
            assertTrue(hooks.all { it.hookText.contains("Color Grading") })
        }
    }

    @Test
    fun buildLibraryScriptEntitySavesCleanlyToScriptLibraryRepository() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = ScriptLibraryRepository(db.scriptLibraryDao())
            val hooks = listOf(
                GeneratedHookItem(1, "Question", "Ready to sharpen every outdoor shot?", false),
                GeneratedHookItem(2, "Curiosity gap", "Watch the shadow edge on frame three.", false)
            )
            val entity = HookGeneratorEngine.buildLibraryScriptEntity(
                topic = "Outdoor sharpness",
                platform = HookPlatform.TIKTOK,
                language = AppLanguage.ENGLISH,
                hooks = hooks
            )
            repo.saveScript(entity)
            val savedList = repo.allScripts.first()
            assertEquals(1, savedList.size)
            assertEquals("Hooks", savedList.first().category)
            assertTrue(savedList.first().title.contains("Outdoor sharpness"))
            assertTrue(savedList.first().content.contains("Ready to sharpen every outdoor shot?"))
        } finally {
            db.close()
        }
    }
}
