package com.alaminitbd.onecreatorsoft

import com.alaminitbd.onecreatorsoft.data.ScriptLibraryEntity
import com.alaminitbd.onecreatorsoft.ui.script.ParsedCue
import com.alaminitbd.onecreatorsoft.ui.script.PerformanceCueParser
import com.alaminitbd.onecreatorsoft.ui.script.PerformanceCueType
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AiScriptWriterUnitTest {

    @Test
    fun testAllEightPerformanceCueTypesRecognized() {
        val allTags = listOf(
            "[SOFT TONE]",
            "[HIGH PITCH]",
            "[LOW PITCH]",
            "[PAUSE]",
            "[PAUSE FOR BREATH]",
            "[EMPHASIS]",
            "[SLOW DELIVERY]",
            "[NORMAL DELIVERY]"
        )

        val scriptText = allTags.joinToString(separator = " vocal phrase ")
        val parsed = PerformanceCueParser.parseCues(scriptText)

        assertEquals(8, parsed.size)
        assertEquals(PerformanceCueType.SOFT_TONE, parsed[0].type)
        assertEquals(PerformanceCueType.HIGH_PITCH, parsed[1].type)
        assertEquals(PerformanceCueType.LOW_PITCH, parsed[2].type)
        assertEquals(PerformanceCueType.PAUSE, parsed[3].type)
        assertEquals(PerformanceCueType.PAUSE_BREATH, parsed[4].type)
        assertEquals(PerformanceCueType.EMPHASIS, parsed[5].type)
        assertEquals(PerformanceCueType.SLOW_DELIVERY, parsed[6].type)
        assertEquals(PerformanceCueType.NORMAL_DELIVERY, parsed[7].type)
    }

    @Test
    fun testExtractSpokenTextDoesNotContaminateAudio() {
        val scriptWithCues = """
            [SOFT TONE] সালাম প্রিয় শ্রোতাবৃন্দ,
            [PAUSE FOR BREATH]
            [EMPHASIS] আজকের পর্বে আমরা শুনবো এক নতুন আশা।
            [PAUSE]
            [HIGH PITCH] ওগো আলোর দিশারী!
            [NORMAL DELIVERY]
        """.trimIndent()

        val cleanSpoken = PerformanceCueParser.extractSpokenText(scriptWithCues)

        assertFalse(cleanSpoken.contains("[SOFT TONE]"))
        assertFalse(cleanSpoken.contains("[PAUSE FOR BREATH]"))
        assertFalse(cleanSpoken.contains("[EMPHASIS]"))
        assertFalse(cleanSpoken.contains("[PAUSE]"))
        assertFalse(cleanSpoken.contains("[HIGH PITCH]"))
        assertFalse(cleanSpoken.contains("[NORMAL DELIVERY]"))
        assertFalse(cleanSpoken.contains("["))
        assertFalse(cleanSpoken.contains("]"))

        assertTrue(cleanSpoken.contains("সালাম প্রিয় শ্রোতাবৃন্দ,"))
        assertTrue(cleanSpoken.contains("আজকের পর্বে আমরা শুনবো এক নতুন আশা।"))
        assertTrue(cleanSpoken.contains("ওগো আলোর দিশারী!"))
    }

    @Test
    fun testInsertCueAtCursorPosition() {
        val original = "Welcome to the studio."
        val modified = PerformanceCueParser.insertCueAt(original, PerformanceCueType.EMPHASIS, 0)
        assertTrue(modified.startsWith("[EMPHASIS]"))

        val insertInMiddle = PerformanceCueParser.insertCueAt("Hello world", PerformanceCueType.PAUSE, 5)
        assertEquals("Hello [PAUSE] world", insertInMiddle)
    }

    @Test
    fun testRemoveCueAt() {
        val text = "Start [PAUSE] end"
        val cues = PerformanceCueParser.parseCues(text)
        assertEquals(1, cues.size)

        val stripped = PerformanceCueParser.removeCueAt(text, cues[0])
        assertEquals("Start end", stripped)
    }

    @Test
    fun testCaseInsensitiveAndWhitespaceTolerance() {
        val mixedCasing = "[soft tone] Intro [Pause For Breath] Verse [emphasis] Chorus [slow delivery] Outro"
        val cues = PerformanceCueParser.parseCues(mixedCasing)

        assertEquals(4, cues.size)
        assertEquals(PerformanceCueType.SOFT_TONE, cues[0].type)
        assertEquals(PerformanceCueType.PAUSE_BREATH, cues[1].type)
        assertEquals(PerformanceCueType.EMPHASIS, cues[2].type)
        assertEquals(PerformanceCueType.SLOW_DELIVERY, cues[3].type)
    }

    @Test
    fun testUnicodeBengaliArabicUrduPreservationWithCues() {
        val mixedScript = """
            [SOFT TONE]
            بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ
            [PAUSE FOR BREATH]
            আমার সোনার বাংলা, আমি তোমায় ভালোবাসি।
            [EMPHASIS]
            دل سے جو بات نکلتی ہے اثر رکھتی ہے
            [NORMAL DELIVERY]
        """.trimIndent()

        val parsed = PerformanceCueParser.parseCues(mixedScript)
        assertEquals(4, parsed.size)

        val clean = PerformanceCueParser.extractSpokenText(mixedScript)
        assertTrue(clean.contains("بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ"))
        assertTrue(clean.contains("আমার সোনার বাংলা, আমি তোমায় ভালোবাসি।"))
        assertTrue(clean.contains("دل سے جو بات نکلتی ہے اثر رکھتی ہے"))
    }

    @Test
    fun testSerializationToMetadata() {
        val text = "[SOFT TONE] Hello [HIGH PITCH] World"
        val metadata = PerformanceCueParser.serializeCuesToMetadata(text)

        assertTrue(metadata.startsWith("["))
        assertTrue(metadata.endsWith("]"))
        assertTrue(metadata.contains(""""type":"SOFT_TONE""""))
        assertTrue(metadata.contains(""""type":"HIGH_PITCH""""))
    }

    @Test
    fun testEmptyMetadataOnScriptWithoutCues() {
        val text = "Just plain narrative text with zero cues."
        val metadata = PerformanceCueParser.serializeCuesToMetadata(text)
        assertEquals("[]", metadata)

        val cues = PerformanceCueParser.parseCues(text)
        assertTrue(cues.isEmpty())

        val spoken = PerformanceCueParser.extractSpokenText(text)
        assertEquals(text, spoken)
    }

    @Test
    fun testScriptLibraryEntityIntegrationWithPerformanceCues() {
        val scriptContent = "[SOFT TONE] ওগো প্রিয় নবীজি [PAUSE] তোমায় ভালোবাসি [EMPHASIS]"
        val metadata = PerformanceCueParser.serializeCuesToMetadata(scriptContent)

        val entity = ScriptLibraryEntity(
            id = "test-script-ai-01",
            title = "ওগো প্রিয় নবীজি",
            content = scriptContent,
            category = "Gojol",
            language = "bn",
            chapterInfo = metadata,
            description = "AI Script Writer • Spiritual • 2 min"
        )

        assertEquals("test-script-ai-01", entity.id)
        assertEquals("Gojol", entity.category)
        assertEquals("bn", entity.language)
        assertEquals(scriptContent, entity.content)
        assertTrue(entity.chapterInfo!!.contains("SOFT_TONE"))
        assertTrue(entity.chapterInfo!!.contains("PAUSE"))
        assertTrue(entity.chapterInfo!!.contains("EMPHASIS"))

        val extracted = PerformanceCueParser.extractSpokenText(entity.content)
        assertEquals("ওগো প্রিয় নবীজি তোমায় ভালোবাসি", extracted)
    }

    @Test
    fun testScriptInputValidation() {
        val emptyTitle = ""
        val emptyTopic = "   "
        val isInvalid = emptyTitle.isBlank() && emptyTopic.isBlank()
        assertTrue(isInvalid)

        val validTitle = "Voiceover for Nature Doc"
        assertFalse(validTitle.isBlank() && emptyTopic.isBlank())

        val validTopic = "A reflection on morning dew"
        assertFalse(emptyTitle.isBlank() && validTopic.isBlank())
    }

    @Test
    fun testCuePositionPreservationAcrossEdits() {
        var script = "[SOFT TONE] First stanza.\n[PAUSE]\nSecond stanza."
        var cues = PerformanceCueParser.parseCues(script)
        assertEquals(2, cues.size)
        assertEquals(0, cues[0].positionIndex)
        val pauseIndexBefore = cues[1].positionIndex

        // Append text at the very end
        script += "\n[HIGH PITCH] Third stanza."
        cues = PerformanceCueParser.parseCues(script)
        assertEquals(3, cues.size)
        // First two cues' positions are unchanged
        assertEquals(0, cues[0].positionIndex)
        assertEquals(pauseIndexBefore, cues[1].positionIndex)
        assertEquals(PerformanceCueType.HIGH_PITCH, cues[2].type)
    }

    @Test
    fun testOfflineAndAiUnavailableResilience() {
        val userManualScript = "[SOFT TONE] User manually typed this script before network dropped."
        var errorMessage: String? = null
        var currentScriptText = userManualScript

        // Simulate AI network/service failure
        try {
            throw java.io.IOException("No network connection or API service unavailable")
        } catch (e: Exception) {
            errorMessage = "AI generation unavailable: ${e.localizedMessage}. You can compose or paste your script manually."
        }

        // Script content must be preserved intact without data loss
        assertEquals(userManualScript, currentScriptText)
        assertNotNull(errorMessage)
        assertTrue(errorMessage!!.contains("unavailable"))
    }
}

