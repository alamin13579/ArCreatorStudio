package com.alaminitbd.onecreatorsoft.ui.toolbox

import com.alaminitbd.onecreatorsoft.data.ScriptLibraryEntity
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import java.util.UUID

enum class HookPlatform(val displayName: String) {
    YOUTUBE_LONG("YouTube Long Video"),
    YOUTUBE_SHORTS("YouTube Shorts"),
    INSTAGRAM_REELS("Instagram Reels"),
    TIKTOK("TikTok")
}

enum class HookStyle(val displayName: String) {
    QUESTION("Question"),
    SURPRISING_FACT("Surprising fact"),
    PROBLEM_STATEMENT("Problem statement"),
    CURIOSITY_GAP("Curiosity gap"),
    DIRECT_BENEFIT("Direct benefit"),
    STORY_OPENING("Story opening")
}

enum class HookTone(val displayName: String) {
    ENERGETIC("Energetic"),
    CURIOSITY("Curious"),
    PROFESSIONAL("Professional"),
    STORYTELLING("Storytelling"),
    DIRECT("Direct")
}

data class HookRequest(
    val topic: String,
    val audience: String,
    val platform: HookPlatform,
    val language: AppLanguage,
    val tone: HookTone,
    val styles: List<HookStyle>,
    val variationCount: Int = 5
)

data class GeneratedHookItem(
    val index: Int,
    val styleLabel: String,
    val hookText: String,
    val isOfflineTemplate: Boolean
)

object HookGeneratorEngine {

    fun validateRequest(request: HookRequest): String? {
        if (request.topic.trim().isEmpty()) {
            return "Please enter a video topic or idea first."
        }
        if (request.styles.isEmpty()) {
            return "Select at least one hook style."
        }
        return null
    }

    fun buildGeminiPrompt(request: HookRequest): String {
        val stylesList = request.styles.joinToString(", ") { it.displayName }
        val langInstruction = when (request.language) {
            AppLanguage.BANGLA -> "Bengali (bn)"
            AppLanguage.ENGLISH -> "English (en)"
            AppLanguage.HINDI -> "Hindi (hi)"
            AppLanguage.ARABIC -> "Arabic (ar)"
            AppLanguage.URDU -> "Urdu (ur)"
        }
        val count = request.variationCount.coerceIn(1, 8)
        return """
            You are an experienced script editor helping a creator write concise 3-second opening spoken hooks.
            Generate exactly $count spoken opening hooks (1 to 2 punchy sentences max, designed to be spoken within ~3 seconds).

            Specifications:
            - Topic / Idea: ${request.topic.trim()}
            - Target Audience: ${request.audience.trim().ifBlank { "General viewers" }}
            - Platform: ${request.platform.displayName}
            - Output Language: $langInstruction (Write EVERY hook completely in this language.)
            - Tone: ${request.tone.displayName}
            - Requested Hook Styles: $stylesList

            Strict Rules:
            1. Do NOT invent fake statistics, fake percentages, or promise viral results.
            2. Return each hook on its own numbered line in this exact format:
               1. [Style Name] Hook sentence here
               2. [Style Name] Hook sentence here
            3. Do not include markdown headers, intro text, or disclaimers.
        """.trimIndent()
    }

    fun parseAiHookResponse(rawText: String, fallbackStyle: HookStyle): List<GeneratedHookItem> {
        val cleanedLines = rawText
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .mapNotNull { line ->
                val withoutNumber = line.replaceFirst(Regex("""^\d+[\.\)\-:]\s*"""), "").trim()
                if (withoutNumber.isBlank()) return@mapNotNull null

                val styleMatch = Regex("""^\[([^\]]+)]\s*(.+)$""").find(withoutNumber)
                if (styleMatch != null) {
                    val style = styleMatch.groupValues[1].trim()
                    val text = styleMatch.groupValues[2].trim().trim('"')
                    if (text.isBlank()) null else style to text
                } else {
                    val text = withoutNumber.removePrefix("- ").removePrefix("* ").trim().trim('"')
                    if (text.isBlank()) null else fallbackStyle.displayName to text
                }
            }
            .toList()

        return cleanedLines.mapIndexed { idx, (style, text) ->
            GeneratedHookItem(
                index = idx + 1,
                styleLabel = style,
                hookText = text,
                isOfflineTemplate = false
            )
        }
    }

    fun generateOfflineTemplates(request: HookRequest): List<GeneratedHookItem> {
        val topic = request.topic.trim().ifBlank { "this topic" }
        val audience = request.audience.trim().ifBlank { "creators" }
        val stylesToUse = if (request.styles.isNotEmpty()) request.styles else listOf(HookStyle.QUESTION)
        val count = request.variationCount.coerceIn(1, 6)

        return (0 until count).map { idx ->
            val style = stylesToUse[idx % stylesToUse.size]
            val text = formatOfflineTemplate(style, topic, audience, request.language)
            GeneratedHookItem(
                index = idx + 1,
                styleLabel = style.displayName,
                hookText = text,
                isOfflineTemplate = true
            )
        }
    }

    private fun formatOfflineTemplate(
        style: HookStyle,
        topic: String,
        audience: String,
        language: AppLanguage
    ): String {
        return when (language) {
            AppLanguage.BANGLA -> when (style) {
                HookStyle.QUESTION -> "$topic নিয়ে আপনি কি এখনো এই ভুলটি করছেন?"
                HookStyle.SURPRISING_FACT -> "$topic সম্পর্কে একটি সহজ পরিবর্তন আপনার পুরো ফলাফল বদলে দিতে পারে।"
                HookStyle.PROBLEM_STATEMENT -> "$audience-দের জন্য $topic সামলানো কঠিন মনে হলে এই ধাপগুলো দেখুন।"
                HookStyle.CURIOSITY_GAP -> "$topic শুরু করার আগে এই গুরুত্বপূর্ণ অংশটি মিস করবেন না।"
                HookStyle.DIRECT_BENEFIT -> "পরবর্তী কয়েক মিনিটে $topic শেখার সবচেয়ে পরিষ্কার উপায় জেনে নিন।"
                HookStyle.STORY_OPENING -> "যখন আমি প্রথম $topic নিয়ে কাজ শুরু করি, তখন একটি বিষয়ই সবচেয়ে বড় পার্থক্য গড়েছিল।"
            }
            AppLanguage.HINDI -> when (style) {
                HookStyle.QUESTION -> "क्या आप भी $topic में यही आम गलती कर रहे हैं?"
                HookStyle.SURPRISING_FACT -> "$topic से जुड़ा एक छोटा बदलाव आपका पूरा तरीका बदल सकता है।"
                HookStyle.PROBLEM_STATEMENT -> "अगर $audience को $topic में परेशानी हो रही है, तो यह तरीका ध्यान से देखें।"
                HookStyle.CURIOSITY_GAP -> "$topic शुरू करने से पहले यह जरूरी बात जानना मत भूलें।"
                HookStyle.DIRECT_BENEFIT -> "अगले कुछ मिनटों में $topic को आसान बनाने का सीधा तरीका जानें।"
                HookStyle.STORY_OPENING -> "जब मैंने पहली बार $topic पर काम शुरू किया, एक बात ने सब कुछ बदल दिया।"
            }
            AppLanguage.ARABIC -> when (style) {
                HookStyle.QUESTION -> "هل ما زلت تقع في هذا الخطأ عند التعامل مع $topic؟"
                HookStyle.SURPRISING_FACT -> "تفصيلة بسيطة في $topic قد تغيّر النتيجة بالكامل."
                HookStyle.PROBLEM_STATEMENT -> "إذا كان $topic يسبب تحدياً لـ $audience، فإليك الحل المباشر."
                HookStyle.CURIOSITY_GAP -> "قبل أن تبدأ في $topic، انتبه لهذه النقطة الأساسية أولاً."
                HookStyle.DIRECT_BENEFIT -> "تعلّم في دقائق خطوات عملية واضحة لإتقان $topic."
                HookStyle.STORY_OPENING -> "عندما بدأت العمل على $topic لأول مرة، كانت هذه الخطوة هي نقطة التحول."
            }
            AppLanguage.URDU -> when (style) {
                HookStyle.QUESTION -> "کیا آپ بھی $topic کے معاملے میں یہی عام غلطی کر رہے ہیں؟"
                HookStyle.SURPRISING_FACT -> "$topic میں ایک چھوٹی سی تبدیلی آپ کا پورا نتیجہ بدل سکتی ہے۔"
                HookStyle.PROBLEM_STATEMENT -> "اگر $audience کے لیے $topic مشکل لگتا ہے تو یہ آسان طریقہ دیکھیں۔"
                HookStyle.CURIOSITY_GAP -> "$topic شروع کرنے سے پہلے یہ اہم نکتہ ہرگز نظرانداز نہ کریں۔"
                HookStyle.DIRECT_BENEFIT -> "اگلے چند لمحوں میں $topic کو بہتر بنانے کا واضح طریقہ سیکھیں۔"
                HookStyle.STORY_OPENING -> "جب میں نے پہلی بار $topic پر کام شروع کیا تو اس ایک بات نے سب کچھ بدل دیا۔"
            }
            AppLanguage.ENGLISH -> when (style) {
                HookStyle.QUESTION -> "Are you still making this common mistake with $topic?"
                HookStyle.SURPRISING_FACT -> "One overlooked detail in $topic changes how everything comes together."
                HookStyle.PROBLEM_STATEMENT -> "If $topic feels overwhelming for $audience, start with this clear fix."
                HookStyle.CURIOSITY_GAP -> "Before you try $topic again, look closely at what happens right here."
                HookStyle.DIRECT_BENEFIT -> "Here is a clear, practical way to improve $topic in your next project."
                HookStyle.STORY_OPENING -> "When I first tested $topic, one small adjustment changed my entire workflow."
            }
        }
    }

    fun buildLibraryScriptEntity(
        topic: String,
        platform: HookPlatform,
        language: AppLanguage,
        hooks: List<GeneratedHookItem>
    ): ScriptLibraryEntity {
        val cleanTopic = topic.trim().ifBlank { "Opening Hooks" }
        val formattedContent = hooks.joinToString("\n\n") { item ->
            "[${item.styleLabel}]\n${item.hookText}"
        }
        return ScriptLibraryEntity(
            id = UUID.randomUUID().toString(),
            title = "Hooks: ${cleanTopic.take(45)}",
            content = formattedContent,
            category = "Hooks",
            language = language.code,
            description = "${platform.displayName} • ${hooks.size} variations",
            tags = "hooks,${platform.name.lowercase()},${language.code}",
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )
    }
}
