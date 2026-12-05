package com.alaminitbd.onecreatorsoft.camera

import androidx.camera.video.AudioStats
import kotlin.math.sqrt

enum class VideoAudioCaptureState {
    ACTIVE,
    MUTED,
    SOURCE_SILENCED,
    DISABLED,
    UNAVAILABLE,
    UNKNOWN
}

data class VideoAudioMeterState(
    val amplitudeLinear: Float = 0f,
    val visualLevel: Float = 0f,
    val audioState: VideoAudioCaptureState = VideoAudioCaptureState.UNKNOWN,
    val isAvailable: Boolean = false,
    val isRecordingActive: Boolean = false
)

/**
 * Pure JVM-testable converter for CameraX AudioStats -> UI audio meter state.
 */
object VideoAudioMeterCalculator {

    private const val NOISE_FLOOR = 0.015f

    fun mapCameraXAudioState(
        audioStatsState: Int,
        isAudioEnabledByApp: Boolean,
        hasAudioPermission: Boolean
    ): VideoAudioCaptureState {
        if (!isAudioEnabledByApp) return VideoAudioCaptureState.DISABLED
        if (!hasAudioPermission) return VideoAudioCaptureState.UNAVAILABLE
        return when (audioStatsState) {
            AudioStats.AUDIO_STATE_ACTIVE -> VideoAudioCaptureState.ACTIVE
            AudioStats.AUDIO_STATE_MUTED -> VideoAudioCaptureState.MUTED
            AudioStats.AUDIO_STATE_SOURCE_SILENCED -> VideoAudioCaptureState.SOURCE_SILENCED
            AudioStats.AUDIO_STATE_DISABLED -> VideoAudioCaptureState.DISABLED
            AudioStats.AUDIO_STATE_ENCODER_ERROR,
            AudioStats.AUDIO_STATE_SOURCE_ERROR -> VideoAudioCaptureState.UNAVAILABLE
            else -> VideoAudioCaptureState.UNKNOWN
        }
    }

    fun normalizeAmplitude(rawAmplitude: Double): Float {
        if (rawAmplitude.isNaN() || rawAmplitude.isInfinite() || rawAmplitude <= 0.0) {
            return 0f
        }
        return rawAmplitude.toFloat().coerceIn(0f, 1f)
    }

    fun toVisualLevel(
        rawAmplitude: Double,
        captureState: VideoAudioCaptureState
    ): Float {
        if (captureState != VideoAudioCaptureState.ACTIVE) return 0f
        val linear = normalizeAmplitude(rawAmplitude)
        if (linear <= NOISE_FLOOR) return 0f
        // Perceptual curve (sqrt) maps quiet speech naturally while preserving peak dynamics
        val normalizedAboveFloor = ((linear - NOISE_FLOOR) / (1f - NOISE_FLOOR)).coerceIn(0f, 1f)
        return sqrt(normalizedAboveFloor.toDouble()).toFloat().coerceIn(0f, 1f)
    }

    fun evaluate(
        rawAmplitude: Double,
        captureState: VideoAudioCaptureState,
        isRecordingActive: Boolean
    ): VideoAudioMeterState {
        val linear = if (captureState == VideoAudioCaptureState.ACTIVE) normalizeAmplitude(rawAmplitude) else 0f
        val visual = toVisualLevel(rawAmplitude, captureState)
        val available = captureState == VideoAudioCaptureState.ACTIVE ||
            captureState == VideoAudioCaptureState.MUTED ||
            captureState == VideoAudioCaptureState.SOURCE_SILENCED
        return VideoAudioMeterState(
            amplitudeLinear = linear,
            visualLevel = visual,
            audioState = captureState,
            isAvailable = available,
            isRecordingActive = isRecordingActive
        )
    }

    fun idleState(isAudioEnabled: Boolean, hasAudioPermission: Boolean): VideoAudioMeterState {
        val state = when {
            !isAudioEnabled -> VideoAudioCaptureState.DISABLED
            !hasAudioPermission -> VideoAudioCaptureState.UNAVAILABLE
            else -> VideoAudioCaptureState.UNKNOWN
        }
        return VideoAudioMeterState(
            amplitudeLinear = 0f,
            visualLevel = 0f,
            audioState = state,
            isAvailable = isAudioEnabled && hasAudioPermission,
            isRecordingActive = false
        )
    }
}
