package com.alaminitbd.onecreatorsoft.screenrecord

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.projection.MediaProjection
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat

data class InternalAudioCaptureConfig(
    val preferredSampleRates: List<Int> = listOf(48000, 44100),
    val preferredChannelCount: Int = 2
)

enum class InternalAudioCaptureState {
    IDLE,
    PREPARING,
    CAPTURING,
    PAUSED,
    STOPPED,
    UNAVAILABLE,
    ERROR
}

sealed class InternalAudioCaptureResult {
    data class Ready(
        val sampleRate: Int,
        val channelCount: Int,
        val bufferSizeBytes: Int
    ) : InternalAudioCaptureResult()

    data class Failure(
        val errorKey: String,
        val detailMessage: String,
        val canFallbackToMic: Boolean = true
    ) : InternalAudioCaptureResult()
}

/**
 * Genuine Android 10+ (API 29+) internal playback audio capture engine built strictly on
 * AudioPlaybackCaptureConfiguration + AudioRecord.
 * Never bypasses Android DRM, VoIP, or ALLOW_CAPTURE_BY_NONE restrictions.
 */
class AudioPlaybackCaptureEngine(
    private val context: Context
) {
    private val TAG = "AudioPlaybackCapture"

    @Volatile
    var state: InternalAudioCaptureState = InternalAudioCaptureState.IDLE
        private set

    private var audioRecord: AudioRecord? = null
    private var resolvedSampleRate: Int = 48000
    private var resolvedChannelCount: Int = 2
    private var resolvedBufferBytes: Int = 8192

    val sampleRate: Int get() = resolvedSampleRate
    val channelCount: Int get() = resolvedChannelCount
    val bufferSizeBytes: Int get() = resolvedBufferBytes

    fun prepare(
        mediaProjection: MediaProjection?,
        config: InternalAudioCaptureConfig = InternalAudioCaptureConfig()
    ): InternalAudioCaptureResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            state = InternalAudioCaptureState.UNAVAILABLE
            return InternalAudioCaptureResult.Failure(
                errorKey = "screen_rec_internal_api29_required",
                detailMessage = "Internal audio capture requires Android 10 (API 29) or higher.",
                canFallbackToMic = true
            )
        }

        val hasRecordAudioPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasRecordAudioPerm) {
            state = InternalAudioCaptureState.UNAVAILABLE
            return InternalAudioCaptureResult.Failure(
                errorKey = "screen_rec_mic_permission_required",
                detailMessage = "RECORD_AUDIO permission is required for Android internal playback capture.",
                canFallbackToMic = false
            )
        }

        if (mediaProjection == null) {
            state = InternalAudioCaptureState.ERROR
            return InternalAudioCaptureResult.Failure(
                errorKey = "screen_rec_consent_denied",
                detailMessage = "Active MediaProjection session is missing for playback capture.",
                canFallbackToMic = true
            )
        }

        release()
        state = InternalAudioCaptureState.PREPARING
        return prepareApi29(mediaProjection, config)
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    @SuppressLint("MissingPermission")
    private fun prepareApi29(
        mediaProjection: MediaProjection,
        config: InternalAudioCaptureConfig
    ): InternalAudioCaptureResult {
        val candidateChannels = if (config.preferredChannelCount >= 2) listOf(2, 1) else listOf(1, 2)

        for (rate in config.preferredSampleRates) {
            for (ch in candidateChannels) {
                val channelMask = if (ch == 2) AudioFormat.CHANNEL_IN_STEREO else AudioFormat.CHANNEL_IN_MONO
                val minBuf = try {
                    AudioRecord.getMinBufferSize(rate, channelMask, AudioFormat.ENCODING_PCM_16BIT)
                } catch (_: Throwable) {
                    AudioRecord.ERROR
                }
                if (minBuf <= 0) continue

                val bufferBytes = (minBuf * 2).coerceAtLeast(4096)
                val record = try {
                    val playbackConfig = AudioPlaybackCaptureConfiguration.Builder(mediaProjection)
                        .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                        .addMatchingUsage(AudioAttributes.USAGE_GAME)
                        .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                        .build()

                    val audioFormat = AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(rate)
                        .setChannelMask(channelMask)
                        .build()

                    AudioRecord.Builder()
                        .setAudioFormat(audioFormat)
                        .setBufferSizeInBytes(bufferBytes)
                        .setAudioPlaybackCaptureConfig(playbackConfig)
                        .build()
                } catch (se: SecurityException) {
                    Log.e(TAG, "AudioPlaybackCapture SecurityException", se)
                    state = InternalAudioCaptureState.UNAVAILABLE
                    return InternalAudioCaptureResult.Failure(
                        errorKey = "screen_rec_audio_capture_not_allowed",
                        detailMessage = se.localizedMessage ?: "Audio playback capture permission denied.",
                        canFallbackToMic = true
                    )
                } catch (t: Throwable) {
                    Log.w(TAG, "Failed constructing playback AudioRecord at ${rate}Hz ${ch}ch", t)
                    null
                }

                if (record != null && record.state == AudioRecord.STATE_INITIALIZED) {
                    audioRecord = record
                    resolvedSampleRate = rate
                    resolvedChannelCount = ch
                    resolvedBufferBytes = bufferBytes
                    return InternalAudioCaptureResult.Ready(
                        sampleRate = rate,
                        channelCount = ch,
                        bufferSizeBytes = bufferBytes
                    )
                } else {
                    runCatching { record?.release() }
                }
            }
        }

        state = InternalAudioCaptureState.ERROR
        return InternalAudioCaptureResult.Failure(
            errorKey = "screen_rec_audio_capture_not_allowed",
            detailMessage = "Unable to initialize AudioPlaybackCapture AudioRecord on this device.",
            canFallbackToMic = true
        )
    }

    fun startRecording(): Boolean {
        val rec = audioRecord ?: return false
        return try {
            rec.startRecording()
            if (rec.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                state = InternalAudioCaptureState.CAPTURING
                true
            } else {
                state = InternalAudioCaptureState.ERROR
                false
            }
        } catch (t: Throwable) {
            Log.e(TAG, "AudioPlaybackCapture startRecording failed", t)
            state = InternalAudioCaptureState.ERROR
            false
        }
    }

    fun markPaused() {
        if (state == InternalAudioCaptureState.CAPTURING) {
            state = InternalAudioCaptureState.PAUSED
        }
    }

    fun markResumed() {
        if (state == InternalAudioCaptureState.PAUSED) {
            state = InternalAudioCaptureState.CAPTURING
        }
    }

    /**
     * Reads signed 16-bit PCM bytes. Returns >= 0 byte count or negative AudioRecord error code.
     */
    fun readPcmBlocking(buffer: ByteArray): Int {
        val rec = audioRecord ?: return AudioRecord.ERROR_INVALID_OPERATION
        return try {
            rec.read(buffer, 0, buffer.size)
        } catch (t: Throwable) {
            Log.w(TAG, "AudioPlaybackCapture read failed", t)
            AudioRecord.ERROR_DEAD_OBJECT
        }
    }

    fun release() {
        val rec = audioRecord
        audioRecord = null
        if (rec != null) {
            runCatching {
                if (rec.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    rec.stop()
                }
            }
            runCatching { rec.release() }
        }
        if (state != InternalAudioCaptureState.UNAVAILABLE && state != InternalAudioCaptureState.ERROR) {
            state = InternalAudioCaptureState.STOPPED
        }
    }
}
