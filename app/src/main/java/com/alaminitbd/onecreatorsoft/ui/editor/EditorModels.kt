package com.alaminitbd.onecreatorsoft.ui.editor

import com.alaminitbd.onecreatorsoft.data.MediaType

enum class ClipTransitionType(val label: String) {
    CUT("Cut"),
    FADE_IN("Fade In"),
    FADE_OUT("Fade Out"),
    DIP_TO_BLACK("Dip to Black");

    companion object {
        fun fromValue(raw: String?): ClipTransitionType {
            return when (raw?.trim()?.lowercase()) {
                "fade", "fade_in", "fade in" -> FADE_IN
                "fade_out", "fade out" -> FADE_OUT
                "dip", "dip_to_black", "dip to black", "fade_both", "fade both" -> DIP_TO_BLACK
                else -> CUT
            }
        }
    }
}

enum class VideoFilterPreset(val id: String, val label: String) {
    NONE("None", "None"),
    GRAYSCALE("Grayscale", "B&W"),
    WARM("Warm", "Warm"),
    COOL("Cool", "Cool"),
    VIBRANT("Vibrant", "Vibrant"),
    MUTED("Muted", "Muted"),
    INVERT("Invert", "Invert");

    companion object {
        fun fromValue(raw: String?): VideoFilterPreset {
            return entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) } ?: NONE
        }
    }
}

data class TimelineClip(
    val id: String,
    val mediaAssetId: String,
    val mediaUri: String,
    val displayName: String,
    val mediaType: MediaType = MediaType.VIDEO,
    val startTimeMs: Long = 0L,
    val endTimeMs: Long = 5000L,
    val timelineStartMs: Long = 0L,
    val durationMs: Long = 5000L,
    val speed: Float = 1.0f,
    val rotation: Int = 0,
    val cropRatio: String = "16:9",
    val volume: Float = 1.0f,
    val isMuted: Boolean = false,
    val transition: String = "Cut",
    val brightness: Float = 0f,          // -0.5f .. 0.5f
    val contrast: Float = 0f,            // -0.5f .. 0.5f
    val saturation: Float = 0f,          // -100f .. 100f (Media3 HslAdjustment scale)
    val colorFilter: String = "None",    // VideoFilterPreset.id
    val transitionDurationMs: Long = 500L
)

data class TextOverlay(
    val id: String,
    val text: String,
    val startMs: Long,
    val endMs: Long,
    val xPos: Float = 0.5f,
    val yPos: Float = 0.8f,
    val fontSize: Float = 24f,
    val textColor: Long = 0xFFFFFFFF,
    val backgroundColor: Long = 0x80000000,
    val alignment: String = "center"
)

data class ImageOverlayItem(
    val id: String,
    val imageUri: String,
    val displayName: String,
    val startMs: Long,
    val endMs: Long,
    val xPos: Float = 0.82f,
    val yPos: Float = 0.16f,
    val scale: Float = 0.25f,
    val alpha: Float = 1.0f
)

data class SubtitleSegment(
    val id: String,
    val text: String,
    val startMs: Long,
    val endMs: Long
)

data class AudioTrackItem(
    val id: String,
    val mediaUri: String,
    val displayName: String,
    val timelineStartMs: Long = 0L,
    val durationMs: Long = 5000L,
    val volume: Float = 0.8f,
    val isMuted: Boolean = false,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = 0L,
    val loopToMatchTimeline: Boolean = true
)
