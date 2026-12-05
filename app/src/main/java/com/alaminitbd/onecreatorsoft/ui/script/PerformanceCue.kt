package com.alaminitbd.onecreatorsoft.ui.script

/**
 * Performance cues for voice artists, recitation, podcasts, gojol/nasheed and narration.
 * Cues instruct the artist during rehearsal and recording without polluting the spoken transcript.
 */
enum class PerformanceCueType(
    val tag: String,
    val displayName: String,
    val description: String,
    val colorHex: Long
) {
    SOFT_TONE("[SOFT TONE]", "Soft Tone", "Speak in a gentle, warm, hushed tone", 0xFF38BDF8),
    HIGH_PITCH("[HIGH PITCH]", "High Pitch", "Raise vocal pitch and melody", 0xFFF43F5E),
    LOW_PITCH("[LOW PITCH]", "Low Pitch", "Drop vocal pitch into chest voice", 0xFFA855F7),
    PAUSE("[PAUSE]", "Pause (2s)", "Take a distinct 1.5–2s dramatic pause", 0xFFF59E0B),
    PAUSE_BREATH("[PAUSE FOR BREATH]", "Breath Pause", "Quick breath reset without audio rush", 0xFF10B981),
    EMPHASIS("[EMPHASIS]", "Emphasis", "Deliver words with punch and focus", 0xFFEAB308),
    SLOW_DELIVERY("[SLOW DELIVERY]", "Slow Delivery", "Decelerate pace for deep reflection", 0xFF06B6D4),
    NORMAL_DELIVERY("[NORMAL DELIVERY]", "Normal Pace", "Resume natural baseline cadence", 0xFF94A3B8);

    companion object {
        fun fromTag(rawTag: String): PerformanceCueType? {
            val clean = rawTag.trim().uppercase()
            return entries.firstOrNull { it.tag.equals(clean, ignoreCase = true) }
        }
    }
}

data class ParsedCue(
    val type: PerformanceCueType,
    val positionIndex: Int,
    val rawTag: String
)

object PerformanceCueParser {
    // Regex matching any supported performance cue tag
    val CUE_REGEX = Regex(
        """\[(SOFT TONE|HIGH PITCH|LOW PITCH|PAUSE|PAUSE FOR BREATH|EMPHASIS|SLOW DELIVERY|NORMAL DELIVERY)\]""",
        RegexOption.IGNORE_CASE
    )

    /**
     * Parses all structured performance cues with their character offsets in the script text.
     */
    fun parseCues(text: String): List<ParsedCue> {
        val matches = CUE_REGEX.findAll(text)
        return matches.mapNotNull { match ->
            val cueType = PerformanceCueType.fromTag(match.value)
            if (cueType != null) {
                ParsedCue(cueType, match.range.first, match.value)
            } else null
        }.toList()
    }

    /**
     * Extracts pure spoken text by stripping all performance cue annotations.
     * Prevents cues from accidentally being merged or read in audio recordings, lyrics or TTS.
     */
    fun extractSpokenText(text: String): String {
        return text.replace(CUE_REGEX, "").replace(Regex("""[ \t]+"""), " ").trim()
    }

    /**
     * Inserts a cue tag at the specified cursor position with natural whitespace padding.
     */
    fun insertCueAt(text: String, cueType: PerformanceCueType, cursorPosition: Int): String {
        val safePos = cursorPosition.coerceIn(0, text.length)
        val prefix = if (safePos > 0 && !text[safePos - 1].isWhitespace()) " " else ""
        val suffix = if (safePos < text.length && !text[safePos].isWhitespace()) " " else ""
        val tagToInsert = "$prefix${cueType.tag}$suffix"
        return text.substring(0, safePos) + tagToInsert + text.substring(safePos)
    }

    /**
     * Removes a specific parsed cue from the text.
     */
    fun removeCueAt(text: String, cue: ParsedCue): String {
        val end = (cue.positionIndex + cue.rawTag.length).coerceAtMost(text.length)
        val before = text.substring(0, cue.positionIndex)
        val after = text.substring(end)
        return (before + after).replace(Regex("""[ \t]{2,}"""), " ")
    }

    /**
     * Serializes cues as lightweight JSON-like metadata for storage in chapterInfo.
     */
    fun serializeCuesToMetadata(text: String): String {
        val cues = parseCues(text)
        if (cues.isEmpty()) return "[]"
        return cues.joinToString(prefix = "[", postfix = "]") {
            """{"type":"${it.type.name}","pos":${it.positionIndex},"tag":"${it.rawTag}"}"""
        }
    }
}
