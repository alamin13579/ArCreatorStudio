package com.alaminitbd.onecreatorsoft.audio.hardware

import android.media.AudioDeviceInfo
import com.alaminitbd.onecreatorsoft.audio.model.AudioRecordingConfig

/**
 * Universal classification of audio input hardware supported by Android devices.
 */
enum class MicrophoneDeviceType(
    val id: String,
    val displayNameKey: String,
    val defaultIconName: String,
    val isExternal: Boolean
) {
    BUILTIN_MIC("builtin_mic", "mic_type_builtin", "phone_android", false),
    WIRED_HEADSET_35MM("wired_headset", "mic_type_wired_35mm", "headphones", true),
    USB_MICROPHONE("usb_mic", "mic_type_usb_mic", "usb", true),
    USB_AUDIO_INTERFACE("usb_interface", "mic_type_usb_interface", "album", true),
    BLUETOOTH_WIRELESS("bluetooth_mic", "mic_type_bluetooth", "bluetooth_audio", true),
    UNKNOWN_EXTERNAL("unknown_external", "mic_type_unknown_external", "mic", true);

    companion object {
        fun fromAudioDeviceInfo(info: AudioDeviceInfo): MicrophoneDeviceType {
            return fromAndroidTypeCode(info.type, info.isSource)
        }

        fun fromAndroidTypeCode(typeCode: Int, isSource: Boolean): MicrophoneDeviceType {
            if (!isSource) return BUILTIN_MIC
            return when (typeCode) {
                AudioDeviceInfo.TYPE_BUILTIN_MIC -> BUILTIN_MIC
                AudioDeviceInfo.TYPE_WIRED_HEADSET -> WIRED_HEADSET_35MM
                AudioDeviceInfo.TYPE_USB_DEVICE,
                AudioDeviceInfo.TYPE_USB_HEADSET -> USB_MICROPHONE
                AudioDeviceInfo.TYPE_USB_ACCESSORY -> USB_AUDIO_INTERFACE
                AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                AudioDeviceInfo.TYPE_BLE_HEADSET -> BLUETOOTH_WIRELESS
                else -> UNKNOWN_EXTERNAL
            }
        }
    }
}

/**
 * Explicit distinction between capability, selection, initialization, preferred routing, and verified routing.
 */
enum class InputRouteStatus(val labelKey: String) {
    NO_INPUT_DEVICE("route_status_no_device"),
    DEVICE_DETECTED("route_status_detected"),
    DEVICE_SELECTED("route_status_selected"),
    INITIALIZING("route_status_initializing"),
    INIT_FAILED("route_status_init_failed"),
    PREFERRED_APPLIED_UNVERIFIED("route_status_unverified"),
    ROUTE_VERIFIED("route_status_verified"),
    ROUTE_MISMATCH("route_status_mismatch"),
    DISCONNECTED("route_status_disconnected")
}

enum class AudioRecordInitStatus(val labelKey: String) {
    IDLE("init_status_idle"),
    INITIALIZED("init_status_initialized"),
    FAILED("init_status_failed")
}

enum class SignalHealthStatus(val labelKey: String) {
    IDLE("signal_status_idle"),
    VALID_SIGNAL("signal_status_valid"),
    NO_SIGNAL_SILENCE("signal_status_silence"),
    CLIPPING("signal_status_clipping"),
    DISCONNECTED("signal_status_disconnected")
}

/**
 * Structured, immutable representation of a physical audio input device.
 */
data class MicrophoneDeviceInfo(
    val id: Int,
    val name: String,
    val type: MicrophoneDeviceType,
    val isSource: Boolean,
    val channelCounts: List<Int>,
    val sampleRates: List<Int>,
    val isPreferred: Boolean = false,
    val isRouted: Boolean = false,
    val isSyntheticFallback: Boolean = false,
    val rawAudioDeviceInfo: AudioDeviceInfo? = null
) {
    val isWiredHeadset: Boolean
        get() = type == MicrophoneDeviceType.WIRED_HEADSET_35MM

    val isUsbDevice: Boolean
        get() = type == MicrophoneDeviceType.USB_MICROPHONE || type == MicrophoneDeviceType.USB_AUDIO_INTERFACE

    val supports48kHz: Boolean
        get() = sampleRates.isEmpty() || sampleRates.contains(48000)

    val supportsStereo: Boolean
        get() = channelCounts.isEmpty() || channelCounts.contains(2)

    val bestSampleRate: Int
        get() = when {
            sampleRates.isEmpty() -> 48000
            sampleRates.contains(48000) -> 48000
            sampleRates.contains(44100) -> 44100
            else -> sampleRates.maxOrNull() ?: 44100
        }

    val bestChannelCount: Int
        get() = if (channelCounts.contains(1)) 1 else if (channelCounts.contains(2)) 2 else 1
}

/**
 * Configurable settings for recording hardware & monitoring thresholds.
 */
data class AudioRecordingSettings(
    val preferredSampleRate: Int = 48000,
    val preferredChannelCount: Int = 1,
    val encodingName: String = "PCM 16-bit",
    val bitDepth: Int = 16,
    val bufferMultiplier: Int = 2
) {
    fun toRecordingConfig(resolvedSampleRate: Int, resolvedChannels: Int): AudioRecordingConfig {
        return AudioRecordingConfig(
            sampleRate = resolvedSampleRate,
            channelCount = resolvedChannels.coerceIn(1, 2),
            format = "WAV_PCM",
            bitDepth = 16 // Always genuine 16-bit PCM until verified 24-bit capture path exists
        )
    }
}

data class MicrophoneMonitoringConfig(
    val clipThresholdSample: Int = 32760,   // ~ -0.002 dBFS in signed 16-bit PCM
    val silenceThresholdDb: Float = -55.0f, // Silence floor in dBFS
    val silenceDurationMs: Long = 2000L,    // Window required to classify prolonged silence
    val clipHoldMs: Long = 1500L
)

/**
 * Telemetry snapshot of live microphone audio input signal and verification status.
 */
data class MicrophoneSignalTelemetry(
    val rmsNormalized: Float = 0f,
    val rmsDb: Float = -96f,
    val peakNormalized: Float = 0f,
    val peakDb: Float = -96f,
    val isClipping: Boolean = false,
    val isSilent: Boolean = false,
    val hasReceivedSignal: Boolean = false,
    val sampleRate: Int = 48000,
    val channelCount: Int = 1,
    val audioFormat: String = "PCM 16-bit",
    val bufferSizeBytes: Int = 0,
    val initStatus: AudioRecordInitStatus = AudioRecordInitStatus.IDLE,
    val routeStatus: InputRouteStatus = InputRouteStatus.DEVICE_DETECTED,
    val signalStatus: SignalHealthStatus = SignalHealthStatus.IDLE,
    val isRouteVerified: Boolean = false,
    val activeDeviceName: String = "",
    val activeDeviceType: MicrophoneDeviceType = MicrophoneDeviceType.BUILTIN_MIC,
    val routedDeviceName: String? = null,
    val disconnectWarning: String? = null,
    val lastTestConfirmed: Boolean? = null
)
