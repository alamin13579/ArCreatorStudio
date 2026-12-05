package com.alaminitbd.onecreatorsoft.screenrecord

import android.os.SystemClock
import java.io.File

enum class ScreenRecordQuality(
    val id: String,
    val labelKey: String,
    val maxLongSide: Int,
    val maxShortSide: Int,
    val bitrateBps: Int,
    val fps: Int
) {
    FHD_1080P("1080p", "screen_rec_quality_1080p", 1920, 1080, 10_000_000, 30),
    HD_720P("720p", "screen_rec_quality_720p", 1280, 720, 6_000_000, 30),
    SD_480P("480p", "screen_rec_quality_480p", 854, 480, 3_000_000, 30)
}

enum class ScreenRecordResolution(
    val id: String,
    val labelKey: String,
    val maxLongSide: Int,
    val maxShortSide: Int,
    val legacyQuality: ScreenRecordQuality
) {
    AUTO("auto", "screen_rec_opt_auto", 0, 0, ScreenRecordQuality.FHD_1080P),
    QHD_1440P("1440p", "screen_rec_res_1440p", 2560, 1440, ScreenRecordQuality.FHD_1080P),
    FHD_1080P("1080p", "screen_rec_res_1080p", 1920, 1080, ScreenRecordQuality.FHD_1080P),
    HD_720P("720p", "screen_rec_res_720p", 1280, 720, ScreenRecordQuality.HD_720P),
    QHD_540P("540p", "screen_rec_res_540p", 960, 540, ScreenRecordQuality.HD_720P),
    SD_480P("480p", "screen_rec_res_480p", 854, 480, ScreenRecordQuality.SD_480P),
    LOW_360P("360p", "screen_rec_res_360p", 640, 360, ScreenRecordQuality.SD_480P),
    LOW_240P("240p", "screen_rec_res_240p", 426, 240, ScreenRecordQuality.SD_480P);

    companion object {
        fun fromId(id: String?): ScreenRecordResolution {
            return entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: AUTO
        }
    }
}

enum class ScreenRecordFps(
    val id: String,
    val fps: Int,
    val labelKey: String
) {
    AUTO("auto", -1, "screen_rec_opt_auto"),
    FPS_24("24", 24, "screen_rec_fps_24"),
    FPS_25("25", 25, "screen_rec_fps_25"),
    FPS_30("30", 30, "screen_rec_fps_30"),
    FPS_48("48", 48, "screen_rec_fps_48"),
    FPS_50("50", 50, "screen_rec_fps_50"),
    FPS_60("60", 60, "screen_rec_fps_60");

    companion object {
        fun fromId(id: String?): ScreenRecordFps {
            return entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: AUTO
        }
    }
}

enum class ScreenRecordBitrate(
    val id: String,
    val bitrateBps: Int,
    val labelKey: String
) {
    AUTO("auto", -1, "screen_rec_opt_auto"),
    MBPS_1("1mbps", 1_000_000, "screen_rec_bitrate_1"),
    MBPS_2("2mbps", 2_000_000, "screen_rec_bitrate_2"),
    MBPS_3("3mbps", 3_000_000, "screen_rec_bitrate_3"),
    MBPS_4("4mbps", 4_000_000, "screen_rec_bitrate_4"),
    MBPS_6("6mbps", 6_000_000, "screen_rec_bitrate_6"),
    MBPS_8("8mbps", 8_000_000, "screen_rec_bitrate_8"),
    MBPS_10("10mbps", 10_000_000, "screen_rec_bitrate_10"),
    MBPS_12("12mbps", 12_000_000, "screen_rec_bitrate_12"),
    MBPS_16("16mbps", 16_000_000, "screen_rec_bitrate_16"),
    MBPS_20("20mbps", 20_000_000, "screen_rec_bitrate_20");

    companion object {
        fun fromId(id: String?): ScreenRecordBitrate {
            return entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: AUTO
        }
    }
}

enum class ScreenRecordOrientation(
    val id: String,
    val labelKey: String
) {
    AUTO("auto", "screen_rec_opt_auto"),
    PORTRAIT("portrait", "screen_rec_ori_portrait"),
    LANDSCAPE("landscape", "screen_rec_ori_landscape");

    companion object {
        fun fromId(id: String?): ScreenRecordOrientation {
            return entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: AUTO
        }
    }
}

enum class ScreenRecordCountdown(
    val id: String,
    val seconds: Int,
    val labelKey: String
) {
    OFF("off", 0, "screen_rec_countdown_off"),
    SEC_3("3s", 3, "screen_rec_countdown_3s"),
    SEC_5("5s", 5, "screen_rec_countdown_5s"),
    SEC_10("10s", 10, "screen_rec_countdown_10s");

    companion object {
        fun fromId(id: String?): ScreenRecordCountdown {
            return entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: SEC_3
        }
    }
}

enum class ScreenRecordAudioMode(val labelKey: String) {
    VIDEO_ONLY("screen_rec_audio_none"),
    MICROPHONE("screen_rec_audio_mic"),
    INTERNAL_AUDIO_ONLY("screen_rec_audio_internal"),
    INTERNAL_AUDIO_AND_MICROPHONE("screen_rec_audio_internal_mic");

    val usesInternalAudio: Boolean
        get() = this == INTERNAL_AUDIO_ONLY || this == INTERNAL_AUDIO_AND_MICROPHONE

    val usesMicrophoneInput: Boolean
        get() = this == MICROPHONE || this == INTERNAL_AUDIO_AND_MICROPHONE

    val requiresRecordAudioPermission: Boolean
        get() = this != VIDEO_ONLY

    val requiresApi29: Boolean
        get() = usesInternalAudio

    val usesCustomMuxerPipeline: Boolean
        get() = usesInternalAudio

    companion object {
        fun fromName(name: String?): ScreenRecordAudioMode {
            if (name.equals("MICROPHONE_ONLY", ignoreCase = true)) return MICROPHONE
            return entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: VIDEO_ONLY
        }
    }
}

data class AudioModeAvailability(
    val mode: ScreenRecordAudioMode,
    val isSupportedOnDevice: Boolean,
    val hasRequiredPermission: Boolean,
    val hasAacEncoder: Boolean,
    val unavailabilityReasonKey: String? = null
) {
    val isReadyToRecord: Boolean
        get() = isSupportedOnDevice && hasAacEncoder
}

data class AudioTelemetrySnapshot(
    val internalLevel: Float = 0f,
    val micLevel: Float = 0f,
    val combinedLevel: Float = 0f,
    val peakLevel: Float = 0f,
    val combinedDb: Float = -96.0f,
    val isClipping: Boolean = false,
    val isInternalSilent: Boolean = false,
    val isMicSilent: Boolean = false,
    val isCombinedSilent: Boolean = true,
    val isDualFallbackToSingle: Boolean = false
)

data class ScreenRecordSettings(
    val resolution: ScreenRecordResolution = ScreenRecordResolution.FHD_1080P,
    val fps: ScreenRecordFps = ScreenRecordFps.FPS_30,
    val bitrate: ScreenRecordBitrate = ScreenRecordBitrate.MBPS_10,
    val audioMode: ScreenRecordAudioMode = ScreenRecordAudioMode.VIDEO_ONLY,
    val orientation: ScreenRecordOrientation = ScreenRecordOrientation.AUTO,
    val countdown: ScreenRecordCountdown = ScreenRecordCountdown.SEC_3,
    val internalGainPercent: Int = 100,
    val micGainPercent: Int = 100
) {
    val sanitizedInternalGainPercent: Int
        get() = internalGainPercent.coerceIn(0, 100)

    val sanitizedMicGainPercent: Int
        get() = micGainPercent.coerceIn(0, 100)
    fun matchingQualityPreset(): ScreenRecordQuality? {
        return when {
            resolution == ScreenRecordResolution.FHD_1080P &&
                (fps == ScreenRecordFps.FPS_30 || fps == ScreenRecordFps.AUTO) &&
                (bitrate == ScreenRecordBitrate.MBPS_10 || bitrate == ScreenRecordBitrate.AUTO) -> ScreenRecordQuality.FHD_1080P
            resolution == ScreenRecordResolution.HD_720P &&
                (fps == ScreenRecordFps.FPS_30 || fps == ScreenRecordFps.AUTO) &&
                (bitrate == ScreenRecordBitrate.MBPS_6 || bitrate == ScreenRecordBitrate.AUTO) -> ScreenRecordQuality.HD_720P
            resolution == ScreenRecordResolution.SD_480P &&
                (fps == ScreenRecordFps.FPS_30 || fps == ScreenRecordFps.AUTO) &&
                (bitrate == ScreenRecordBitrate.MBPS_3 || bitrate == ScreenRecordBitrate.AUTO) -> ScreenRecordQuality.SD_480P
            else -> null
        }
    }

    companion object {
        fun fromQualityPreset(
            quality: ScreenRecordQuality,
            audioMode: ScreenRecordAudioMode = ScreenRecordAudioMode.VIDEO_ONLY,
            orientation: ScreenRecordOrientation = ScreenRecordOrientation.AUTO,
            countdown: ScreenRecordCountdown = ScreenRecordCountdown.SEC_3
        ): ScreenRecordSettings {
            return when (quality) {
                ScreenRecordQuality.FHD_1080P -> ScreenRecordSettings(
                    resolution = ScreenRecordResolution.FHD_1080P,
                    fps = ScreenRecordFps.FPS_30,
                    bitrate = ScreenRecordBitrate.MBPS_10,
                    audioMode = audioMode,
                    orientation = orientation,
                    countdown = countdown
                )
                ScreenRecordQuality.HD_720P -> ScreenRecordSettings(
                    resolution = ScreenRecordResolution.HD_720P,
                    fps = ScreenRecordFps.FPS_30,
                    bitrate = ScreenRecordBitrate.MBPS_6,
                    audioMode = audioMode,
                    orientation = orientation,
                    countdown = countdown
                )
                ScreenRecordQuality.SD_480P -> ScreenRecordSettings(
                    resolution = ScreenRecordResolution.SD_480P,
                    fps = ScreenRecordFps.FPS_30,
                    bitrate = ScreenRecordBitrate.MBPS_3,
                    audioMode = audioMode,
                    orientation = orientation,
                    countdown = countdown
                )
            }
        }
    }
}

enum class ScreenRecordState {
    IDLE,
    COUNTDOWN,
    PREPARING,
    RECORDING,
    PAUSED,
    FINALIZING,
    COMPLETED,
    ERROR
}

data class CompletedScreenRecording(
    val file: File,
    val projectId: String,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val fileSizeBytes: Long,
    val hadMicrophoneAudio: Boolean,
    val fps: Int = 30,
    val bitrateBps: Int = 10_000_000,
    val hadInternalAudio: Boolean = false,
    val audioModeUsed: ScreenRecordAudioMode = if (hadMicrophoneAudio) ScreenRecordAudioMode.MICROPHONE else ScreenRecordAudioMode.VIDEO_ONLY,
    val noAudioCapturedWarning: Boolean = false
)

/**
 * Deterministic monotonic recording timer that excludes paused intervals.
 */
class RecordingTimerTracker(
    private val clockMs: () -> Long = { SystemClock.elapsedRealtime() }
) {
    private var startTimeMs: Long = 0L
    private var pauseStartTimeMs: Long = 0L
    private var pausedAccumulatorMs: Long = 0L
    private var started: Boolean = false
    private var paused: Boolean = false

    fun start() {
        startTimeMs = clockMs()
        pauseStartTimeMs = 0L
        pausedAccumulatorMs = 0L
        started = true
        paused = false
    }

    /**
     * Transitions from running to paused and returns the frozen elapsed duration in ms,
     * or null if not currently actively recording.
     */
    fun pause(): Long? {
        if (!started || paused) return null
        pauseStartTimeMs = clockMs()
        paused = true
        return (pauseStartTimeMs - startTimeMs - pausedAccumulatorMs).coerceAtLeast(0L)
    }

    /**
     * Resumes after pause, accumulating paused duration so elapsed excludes pause intervals.
     */
    fun resume(): Boolean {
        if (!started || !paused) return false
        val now = clockMs()
        pausedAccumulatorMs += (now - pauseStartTimeMs).coerceAtLeast(0L)
        pauseStartTimeMs = 0L
        paused = false
        return true
    }

    fun currentElapsedMs(): Long {
        if (!started) return 0L
        val refTime = if (paused) pauseStartTimeMs else clockMs()
        return (refTime - startTimeMs - pausedAccumulatorMs).coerceAtLeast(0L)
    }

    fun reset() {
        startTimeMs = 0L
        pauseStartTimeMs = 0L
        pausedAccumulatorMs = 0L
        started = false
        paused = false
    }

    fun isPaused(): Boolean = paused
}

object ScreenRecorderDimensionHelper {
    const val MIN_REQUIRED_STORAGE_BYTES: Long = 50L * 1024L * 1024L // 50 MB

    fun hasSufficientStorage(availableBytes: Long): Boolean {
        return availableBytes >= MIN_REQUIRED_STORAGE_BYTES
    }

    /**
     * Scales display dimensions down proportionally to fit the selected quality envelope
     * while preserving portrait/landscape orientation and rounding both dimensions to
     * H.264 encoder-safe multiples of 16.
     */
    fun computeAlignedSize(
        displayWidth: Int,
        displayHeight: Int,
        quality: ScreenRecordQuality
    ): Pair<Int, Int> {
        val resolution = when (quality) {
            ScreenRecordQuality.FHD_1080P -> ScreenRecordResolution.FHD_1080P
            ScreenRecordQuality.HD_720P -> ScreenRecordResolution.HD_720P
            ScreenRecordQuality.SD_480P -> ScreenRecordResolution.SD_480P
        }
        return computeAlignedSize(
            displayWidth = displayWidth,
            displayHeight = displayHeight,
            resolution = resolution,
            orientation = ScreenRecordOrientation.AUTO
        )
    }

    fun computeAlignedSize(
        displayWidth: Int,
        displayHeight: Int,
        resolution: ScreenRecordResolution,
        orientation: ScreenRecordOrientation = ScreenRecordOrientation.AUTO
    ): Pair<Int, Int> {
        val rawW = displayWidth.coerceAtLeast(240)
        val rawH = displayHeight.coerceAtLeast(240)

        val (orientedW, orientedH) = when (orientation) {
            ScreenRecordOrientation.AUTO -> rawW to rawH
            ScreenRecordOrientation.PORTRAIT -> minOf(rawW, rawH) to maxOf(rawW, rawH)
            ScreenRecordOrientation.LANDSCAPE -> maxOf(rawW, rawH) to minOf(rawW, rawH)
        }

        val isPortrait = orientedH >= orientedW
        val scale = if (resolution == ScreenRecordResolution.AUTO) {
            1.0f
        } else {
            val targetMaxW = if (isPortrait) resolution.maxShortSide else resolution.maxLongSide
            val targetMaxH = if (isPortrait) resolution.maxLongSide else resolution.maxShortSide
            val scaleW = targetMaxW.toFloat() / orientedW.toFloat()
            val scaleH = targetMaxH.toFloat() / orientedH.toFloat()
            minOf(1.0f, scaleW, scaleH)
        }

        val rawScaledW = (orientedW * scale).toInt().coerceAtLeast(16)
        val rawScaledH = (orientedH * scale).toInt().coerceAtLeast(16)

        val alignedW = ((rawScaledW / 16) * 16).coerceAtLeast(16)
        val alignedH = ((rawScaledH / 16) * 16).coerceAtLeast(16)
        return alignedW to alignedH
    }
}
