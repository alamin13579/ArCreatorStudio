package com.alaminitbd.onecreatorsoft.ui.toolbox

import com.alaminitbd.onecreatorsoft.data.ScriptLibraryEntity
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import java.util.UUID

enum class FormatterPlatform(
    val displayName: String,
    val shortLabel: String,
    val defaultTags: String
) {
    YOUTUBE_LONG("YouTube Long Video", "YT Long", "#YouTube #VideoEssay"),
    YOUTUBE_SHORTS("YouTube Shorts", "YT Shorts", "#Shorts #CreatorTips"),
    INSTAGRAM_REELS("Instagram Reels", "IG Reels", "#Reels #Creators"),
    TIKTOK("TikTok", "TikTok", "#TikTok #CreatorWorkflow")
}

data class ScriptFormattingDiff(
    val originalLineCount: Int,
    val formattedLineCount: Int,
    val originalParagraphCount: Int,
    val formattedParagraphCount: Int,
    val originalWordCount: Int,
    val formattedWordCount: Int,
    val appliedChanges: List<String>
)

data class FormattedScriptResult(
    val platform: FormatterPlatform,
    val originalText: String,
    val formattedText: String,
    val diff: ScriptFormattingDiff,
    val isAiRewrite: Boolean = false
)

object ScriptFormatterEngine {

    fun validateSource(sourceScript: String): String? {
        if (sourceScript.trim().isEmpty()) {
            return "Please enter, paste, or load a script to format."
        }
        return null
    }

    fun formatOffline(
        sourceScript: String,
        platform: FormatterPlatform,
        language: AppLanguage = AppLanguage.ENGLISH
    ): FormattedScriptResult {
        val original = sourceScript
        val normalized = original
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .lines()
            .joinToString("\n") { it.trimEnd() }
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()

        if (normalized.isEmpty()) {
            val emptyDiff = buildDiff(original, "", listOf("No readable text found in source script"))
            return FormattedScriptResult(platform, original, "", emptyDiff, isAiRewrite = false)
        }

        val sentences = splitIntoSentences(normalized)
        val changes = mutableListOf<String>()

        if (normalized.lines().size != original.replace("\r\n", "\n").lines().size ||
            original != normalized
        ) {
            changes += "Cleaned extra blank lines and trailing whitespace"
        }

        val hookSentences = sentences.take(1).ifEmpty { listOf(normalized) }
        val remaining = if (sentences.size > 1) sentences.drop(1) else emptyList()
        val ctaLine = if (remaining.size >= 2) remaining.last() else defaultPlatformCta(platform, language)
        val bodySentences = if (remaining.size >= 2) remaining.dropLast(1) else remaining

        val formatted = buildString {
            when (platform) {
                FormatterPlatform.YOUTUBE_LONG -> {
                    appendLine("[HOOK]")
                    appendLine(hookSentences.joinToString(" "))
                    appendLine()
                    appendLine("[MAIN BODY]")
                    if (bodySentences.isEmpty()) {
                        appendLine(normalized)
                    } else {
                        bodySentences.chunked(2).forEachIndexed { idx, pair ->
                            appendLine("Section ${idx + 1}:")
                            appendLine(pair.joinToString(" "))
                            appendLine()
                        }
                    }
                    appendLine("[OUTRO & CTA]")
                    appendLine(ctaLine)
                    appendLine()
                    appendLine("[DESCRIPTION & TAGS]")
                    appendLine(buildCaptionSummary(hookSentences.firstOrNull().orEmpty(), platform))
                    changes += "Structured into [HOOK], 2-sentence [MAIN BODY] sections, [OUTRO & CTA], and [DESCRIPTION & TAGS]"
                }
                FormatterPlatform.YOUTUBE_SHORTS -> {
                    appendLine("[0-3s HOOK]")
                    appendLine(hookSentences.joinToString("\n"))
                    appendLine()
                    appendLine("[CORE BEATS]")
                    val beats = if (bodySentences.isEmpty()) listOf(normalized) else splitLongLines(bodySentences, maxWords = 14)
                    beats.forEach { beat -> appendLine("• $beat") }
                    appendLine()
                    appendLine("[PAYOFF & CTA]")
                    appendLine(ctaLine)
                    appendLine()
                    appendLine("[SHORTS CAPTION]")
                    appendLine(buildCaptionSummary(hookSentences.firstOrNull().orEmpty(), platform))
                    changes += "Split script into concise Shorts spoken beats with [0-3s HOOK] and [SHORTS CAPTION]"
                }
                FormatterPlatform.INSTAGRAM_REELS -> {
                    appendLine("[REELS HOOK]")
                    appendLine(hookSentences.joinToString(" "))
                    appendLine()
                    appendLine("[SCENE FLOW]")
                    val beats = if (bodySentences.isEmpty()) listOf(normalized) else splitLongLines(bodySentences, maxWords = 16)
                    beats.forEachIndexed { idx, beat -> appendLine("${idx + 1}. $beat") }
                    appendLine()
                    appendLine("[SAVE / SHARE CTA]")
                    appendLine(ctaLine)
                    appendLine()
                    appendLine("[IG CAPTION]")
                    appendLine(buildCaptionSummary(hookSentences.firstOrNull().orEmpty(), platform))
                    changes += "Organized into numbered Reels cues with [SAVE / SHARE CTA] and [IG CAPTION]"
                }
                FormatterPlatform.TIKTOK -> {
                    appendLine("[PATTERN INTERRUPT HOOK]")
                    appendLine(hookSentences.joinToString(" "))
                    appendLine()
                    appendLine("[RAPID SPOKEN LINES]")
                    val beats = if (bodySentences.isEmpty()) listOf(normalized) else splitLongLines(bodySentences, maxWords = 12)
                    beats.forEach { beat -> appendLine("- $beat") }
                    appendLine()
                    appendLine("[COMMENT PROMPT CTA]")
                    appendLine(ctaLine)
                    appendLine()
                    appendLine("[TIKTOK CAPTION]")
                    appendLine(buildCaptionSummary(hookSentences.firstOrNull().orEmpty(), platform))
                    changes += "Paced into rapid 12-word spoken lines with [COMMENT PROMPT CTA] and [TIKTOK CAPTION]"
                }
            }
        }.trim()

        val diff = buildDiff(original, formatted, changes)
        return FormattedScriptResult(
            platform = platform,
            originalText = original,
            formattedText = formatted,
            diff = diff,
            isAiRewrite = false
        )
    }

    fun buildAiRewritePrompt(
        sourceScript: String,
        platform: FormatterPlatform,
        language: AppLanguage
    ): String {
        val langLabel = when (language) {
            AppLanguage.BANGLA -> "Bengali (bn)"
            AppLanguage.ENGLISH -> "English (en)"
            AppLanguage.HINDI -> "Hindi (hi)"
            AppLanguage.ARABIC -> "Arabic (ar)"
            AppLanguage.URDU -> "Urdu (ur)"
        }
        return """
            You are a script formatter adapting a creator's existing script without altering its factual claims.
            Target Platform: ${platform.displayName}
            Output Language: $langLabel

            Instructions:
            1. Preserve the creator's topic and core points accurately. Do not invent fake metrics or viral claims.
            2. Reformat clearly with labeled sections suited for ${platform.displayName}: [HOOK], [BODY], [CTA], and [CAPTION].
            3. Keep spoken sentences concise, natural, and easy to read on a teleprompter.
            4. Return only the formatted script text.

            Source Script:
            ${sourceScript.trim()}
        """.trimIndent()
    }

    fun buildDiff(
        original: String,
        formatted: String,
        appliedChanges: List<String>
    ): ScriptFormattingDiff {
        return ScriptFormattingDiff(
            originalLineCount = countNonEmptyLines(original),
            formattedLineCount = countNonEmptyLines(formatted),
            originalParagraphCount = countParagraphs(original),
            formattedParagraphCount = countParagraphs(formatted),
            originalWordCount = countWords(original),
            formattedWordCount = countWords(formatted),
            appliedChanges = appliedChanges
        )
    }

    fun buildNewFormattedScriptEntity(
        originalTitle: String?,
        originalCategory: String?,
        platform: FormatterPlatform,
        language: AppLanguage,
        formattedText: String
    ): ScriptLibraryEntity {
        val cleanBase = originalTitle?.trim()?.takeIf { it.isNotEmpty() } ?: "Creator Script"
        return ScriptLibraryEntity(
            id = UUID.randomUUID().toString(),
            title = "${cleanBase.take(40)} (${platform.shortLabel})",
            content = formattedText,
            category = originalCategory?.takeIf { it.isNotBlank() } ?: "General Scripts",
            language = language.code,
            description = "Formatted for ${platform.displayName}",
            tags = "formatted,${platform.name.lowercase()},${language.code}",
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )
    }

    private fun splitIntoSentences(text: String): List<String> {
        val out = mutableListOf<String>()
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val splitter = Regex("""(?<=[.!?।؟۔])\s+""")
        for (line in lines) {
            val parts = line.split(splitter).map { it.trim() }.filter { it.isNotEmpty() }
            out.addAll(parts)
        }
        return out
    }

    private fun splitLongLines(sentences: List<String>, maxWords: Int): List<String> {
        val chunks = mutableListOf<String>()
        for (sentence in sentences) {
            val words = sentence.split(Regex("""\s+""")).filter { it.isNotEmpty() }
            if (words.size <= maxWords) {
                chunks += sentence
            } else {
                words.chunked(maxWords).forEach { part ->
                    chunks += part.joinToString(" ")
                }
            }
        }
        return chunks
    }

    private fun defaultPlatformCta(platform: FormatterPlatform, language: AppLanguage): String {
        return when (language) {
            AppLanguage.BANGLA -> when (platform) {
                FormatterPlatform.YOUTUBE_LONG -> "আপনার মতামত কমেন্টে জানান এবং পরবর্তী পর্বের জন্য সাবস্ক্রাইব করুন।"
                else -> "টিপসটি কাজে লাগলে সেভ করুন এবং আপনার প্রশ্ন কমেন্টে লিখুন।"
            }
            AppLanguage.HINDI -> when (platform) {
                FormatterPlatform.YOUTUBE_LONG -> "अपनी राय कमेंट में लिखें और अगले वीडियो के लिए सब्सक्राइब करें।"
                else -> "पसंद आए तो सेव करें और अगला टॉपिक कमेंट में बताएं।"
            }
            AppLanguage.ARABIC -> when (platform) {
                FormatterPlatform.YOUTUBE_LONG -> "شاركنا رأيك في التعليقات واشترك لمتابعة الأجزاء القادمة."
                else -> "احفظ المقطع للرجوع إليه واكتب سؤالك في التعليقات."
            }
            AppLanguage.URDU -> when (platform) {
                FormatterPlatform.YOUTUBE_LONG -> "اپنی رائے کمنٹ میں لکھیں اور اگلی ویڈیو کے لیے سبسکرائب کریں۔"
                else -> "مفید لگے تو محفوظ کریں اور اپنا سوال کمنٹ میں پوچھیں۔"
            }
            AppLanguage.ENGLISH -> when (platform) {
                FormatterPlatform.YOUTUBE_LONG -> "Share your thoughts in the comments and subscribe for the next breakdown."
                FormatterPlatform.YOUTUBE_SHORTS -> "Save this breakdown for your next edit and comment what topic you want next."
                FormatterPlatform.INSTAGRAM_REELS -> "Save this reel for your shoot checklist and drop a question below."
                FormatterPlatform.TIKTOK -> "Let me know in the comments which part you want broken down next."
            }
        }
    }

    private fun buildCaptionSummary(hookLine: String, platform: FormatterPlatform): String {
        val conciseHook = hookLine.take(110).trim()
        return if (conciseHook.isEmpty()) {
            platform.defaultTags
        } else {
            "$conciseHook\n${platform.defaultTags}"
        }
    }

    private fun countNonEmptyLines(text: String): Int =
        text.lines().count { it.trim().isNotEmpty() }

    private fun countParagraphs(text: String): Int {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return 0
        return trimmed.split(Regex("""\n\s*\n""")).count { it.trim().isNotEmpty() }
    }

    private fun countWords(text: String): Int {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return 0
        return trimmed.split(Regex("""\s+""")).count { it.isNotEmpty() }
    }
}
