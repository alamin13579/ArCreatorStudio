package com.alaminitbd.onecreatorsoft.ui.design

import android.content.Context
import com.alaminitbd.onecreatorsoft.ai.GeminiAiService
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.services.NetworkService
import org.json.JSONArray
import org.json.JSONObject

data class ThumbnailAiSuggestion(
    val concepts: List<String> = emptyList(),
    val headlines: List<String> = emptyList(),
    val layoutIdeas: List<String> = emptyList(),
    val colorPalettes: List<Pair<Long, Long>> = emptyList()
)

object DesignAiAssistant {

    suspend fun generateThumbnailSuggestions(
        context: Context,
        topic: String,
        language: AppLanguage
    ): Result<ThumbnailAiSuggestion> {
        val cleanTopic = topic.trim()
        if (cleanTopic.isEmpty()) {
            return Result.failure(IllegalArgumentException("Enter a video topic first"))
        }
        if (!NetworkService.isOnline(context)) {
            return Result.failure(IllegalStateException("Offline: AI suggestions require internet. Continue offline editing freely."))
        }

        return runCatching {
            val prompt = """
                You are a YouTube & social video thumbnail art director.
                Generate thumbnail design suggestions for topic: "$cleanTopic" in language "${language.name}".
                Respond strictly with a single valid JSON object (no markdown fences) with these exact keys:
                {
                  "concepts": ["concept 1", "concept 2", "concept 3"],
                  "headlines": ["SHORT 2-4 WORD HOOK 1", "HOOK 2", "HOOK 3"],
                  "layoutIdeas": ["layout tip 1", "layout tip 2"],
                  "palettes": [
                    {"primary": "#0F172A", "secondary": "#EF4444"},
                    {"primary": "#1E1B4B", "secondary": "#06B6D4"},
                    {"primary": "#18181B", "secondary": "#F59E0B"}
                  ]
                }
            """.trimIndent()

            val raw = GeminiAiService.generateContent(prompt)
            parseAiJson(raw)
        }
    }

    internal fun parseAiJson(raw: String): ThumbnailAiSuggestion {
        val cleaned = raw.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val start = cleaned.indexOf('{')
        val end = cleaned.lastIndexOf('}')
        if (start < 0 || end <= start) {
            throw IllegalStateException("AI returned an unexpected format. Please try again.")
        }
        val obj = JSONObject(cleaned.substring(start, end + 1))

        fun readList(key: String): List<String> {
            val arr: JSONArray = obj.optJSONArray(key) ?: return emptyList()
            return buildList {
                for (i in 0 until arr.length()) {
                    arr.optString(i).trim().takeIf { it.isNotBlank() }?.let { add(it) }
                }
            }
        }

        val palettesArr = obj.optJSONArray("palettes")
        val palettes = buildList {
            if (palettesArr != null) {
                for (i in 0 until palettesArr.length()) {
                    val pObj = palettesArr.optJSONObject(i) ?: continue
                    val p1 = parseHexColor(pObj.optString("primary")) ?: continue
                    val p2 = parseHexColor(pObj.optString("secondary")) ?: continue
                    add(p1 to p2)
                }
            }
        }

        return ThumbnailAiSuggestion(
            concepts = readList("concepts"),
            headlines = readList("headlines"),
            layoutIdeas = readList("layoutIdeas"),
            colorPalettes = palettes
        )
    }

    private fun parseHexColor(hex: String): Long? {
        val cleaned = hex.trim()
        if (!cleaned.startsWith("#")) return null
        return runCatching {
            android.graphics.Color.parseColor(cleaned).toLong() and 0xFFFFFFFFL
        }.getOrNull()
    }
}
