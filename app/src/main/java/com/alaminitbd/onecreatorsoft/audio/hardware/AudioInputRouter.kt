package com.alaminitbd.onecreatorsoft.audio.hardware

import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.os.Build
import android.util.Log
import com.alaminitbd.onecreatorsoft.audio.model.AudioRecordingConfig

/**
 * Handles genuine Android AudioRecord input routing, route verification, sample-rate selection,
 * and built-in microphone fallback. Never fabricates a verified route if Android does not expose it.
 */
object AudioInputRouter {

    private const val TAG = "AudioInputRouter"

    data class RouteAttemptResult(
        val preferredAccepted: Boolean,
        val routeStatus: InputRouteStatus,
        val routedDeviceId: Int?,
        val routedDeviceType: MicrophoneDeviceType?,
        val routedDeviceName: String?
    )

    data class ResolvedRecordingFormat(
        val sampleRate: Int,
        val channelCount: Int,
        val bufferSizeBytes: Int,
        val bitDepth: Int = 16,
        val encodingName: String = "PCM 16-bit"
    )

    /**
     * Resolves the best verified sample rate and channel configuration for the target device.
     * Prefers 48,000 Hz when supported; safely falls back to 44,100 Hz or next supported rate.
     */
    fun resolveRecordingFormat(
        device: MicrophoneDeviceInfo?,
        preferredChannels: Int = 1,
        prefer48kHz: Boolean = true
    ): ResolvedRecordingFormat {
        val candidateRates = buildList {
            if (prefer48kHz) add(48000)
            add(44100)
            if (!prefer48kHz) add(48000)
            device?.sampleRates?.forEach { rate ->
                if (rate in 8000..192000 && !contains(rate)) add(rate)
            }
        }

        val supportedDeviceRates = device?.sampleRates ?: emptyList()
        val channelToTry = resolveSupportedChannelCount(device, preferredChannels)

        for (rate in candidateRates) {
            if (supportedDeviceRates.isNotEmpty() && !supportedDeviceRates.contains(rate)) {
                continue
            }
            val channelMask = if (channelToTry == 2) AudioFormat.CHANNEL_IN_STEREO else AudioFormat.CHANNEL_IN_MONO
            val minBuf = try {
                AudioRecord.getMinBufferSize(rate, channelMask, AudioFormat.ENCODING_PCM_16BIT)
            } catch (e: Exception) {
                AudioRecord.ERROR
            }
            if (minBuf > 0) {
                return ResolvedRecordingFormat(
                    sampleRate = rate,
                    channelCount = channelToTry,
                    bufferSizeBytes = (minBuf * 2).coerceAtLeast(4096)
                )
            }
        }

        // Safe fallback to 44.1 kHz Mono PCM 16-bit
        val fallbackMin = try {
            AudioRecord.getMinBufferSize(44100, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        } catch (e: Exception) {
            -1
        }
        return ResolvedRecordingFormat(
            sampleRate = if (fallbackMin > 0) 44100 else (device?.bestSampleRate ?: 48000),
            channelCount = 1,
            bufferSizeBytes = if (fallbackMin > 0) (fallbackMin * 2).coerceAtLeast(4096) else 8192
        )
    }

    /**
     * Pure capability resolver usable in unit tests without native AudioRecord HAL calls.
     */
    fun selectBestSampleRateFromCapabilities(
        deviceSampleRates: List<Int>,
        prefer48kHz: Boolean = true
    ): Int {
        if (deviceSampleRates.isEmpty()) {
            return if (prefer48kHz) 48000 else 44100
        }
        if (prefer48kHz && deviceSampleRates.contains(48000)) return 48000
        if (deviceSampleRates.contains(44100)) return 44100
        if (deviceSampleRates.contains(48000)) return 48000
        return deviceSampleRates.filter { it in 8000..96000 }.maxOrNull() ?: 44100
    }

    fun resolveSupportedChannelCount(
        device: MicrophoneDeviceInfo?,
        requestedChannels: Int
    ): Int {
        val clamped = requestedChannels.coerceIn(1, 2)
        val deviceChannels = device?.channelCounts ?: emptyList()
        if (deviceChannels.isEmpty()) return clamped
        if (deviceChannels.contains(clamped)) return clamped
        return if (deviceChannels.contains(1)) 1 else if (deviceChannels.contains(2)) 2 else 1
    }

    /**
     * Applies preferred input device routing and immediately checks AudioRecord.routedDevice.
     */
    fun applyAndVerifyRoute(
        audioRecord: AudioRecord,
        preferredDevice: MicrophoneDeviceInfo?,
        sdkInt: Int = Build.VERSION.SDK_INT
    ): RouteAttemptResult {
        if (sdkInt < Build.VERSION_CODES.M) {
            return RouteAttemptResult(
                preferredAccepted = false,
                routeStatus = InputRouteStatus.PREFERRED_APPLIED_UNVERIFIED,
                routedDeviceId = null,
                routedDeviceType = null,
                routedDeviceName = null
            )
        }

        var preferredAccepted = false
        if (preferredDevice?.rawAudioDeviceInfo != null) {
            try {
                preferredAccepted = audioRecord.setPreferredDevice(preferredDevice.rawAudioDeviceInfo)
                Log.i(TAG, "setPreferredDevice(${preferredDevice.name}) -> $preferredAccepted")
            } catch (e: Exception) {
                Log.w(TAG, "setPreferredDevice failed", e)
            }
        }

        return verifyCurrentRoute(audioRecord, preferredDevice, preferredAccepted, sdkInt)
    }

    /**
     * Inspects AudioRecord.routedDevice honestly. Never invents verification when routedDevice is null.
     */
    fun verifyCurrentRoute(
        audioRecord: AudioRecord,
        preferredDevice: MicrophoneDeviceInfo?,
        preferredAccepted: Boolean = true,
        sdkInt: Int = Build.VERSION.SDK_INT
    ): RouteAttemptResult {
        if (sdkInt < Build.VERSION_CODES.M) {
            return RouteAttemptResult(
                preferredAccepted = preferredAccepted,
                routeStatus = InputRouteStatus.PREFERRED_APPLIED_UNVERIFIED,
                routedDeviceId = null,
                routedDeviceType = null,
                routedDeviceName = null
            )
        }

        val routed: AudioDeviceInfo? = try {
            audioRecord.routedDevice
        } catch (e: Exception) {
            Log.w(TAG, "Failed reading AudioRecord.routedDevice", e)
            null
        }

        if (routed == null) {
            return RouteAttemptResult(
                preferredAccepted = preferredAccepted,
                routeStatus = InputRouteStatus.PREFERRED_APPLIED_UNVERIFIED,
                routedDeviceId = null,
                routedDeviceType = null,
                routedDeviceName = null
            )
        }

        val routedType = MicrophoneDeviceType.fromAudioDeviceInfo(routed)
        val routedName = resolveHonestDeviceName(
            productName = if (sdkInt >= Build.VERSION_CODES.P) routed.productName?.toString() else null,
            type = routedType
        )

        val status = evaluateRouteMatch(
            preferredDeviceId = preferredDevice?.id,
            preferredIsSynthetic = preferredDevice?.isSyntheticFallback == true,
            actualRoutedDeviceId = routed.id
        )

        return RouteAttemptResult(
            preferredAccepted = preferredAccepted,
            routeStatus = status,
            routedDeviceId = routed.id,
            routedDeviceType = routedType,
            routedDeviceName = routedName
        )
    }

    /**
     * Pure state evaluation logic for route verification, testable in JVM unit tests.
     */
    fun evaluateRouteMatch(
        preferredDeviceId: Int?,
        preferredIsSynthetic: Boolean,
        actualRoutedDeviceId: Int?
    ): InputRouteStatus {
        if (actualRoutedDeviceId == null) {
            return InputRouteStatus.PREFERRED_APPLIED_UNVERIFIED
        }
        if (preferredDeviceId == null || preferredIsSynthetic) {
            return InputRouteStatus.ROUTE_VERIFIED
        }
        return if (preferredDeviceId == actualRoutedDeviceId) {
            InputRouteStatus.ROUTE_VERIFIED
        } else {
            InputRouteStatus.ROUTE_MISMATCH
        }
    }

    /**
     * Honestly formats an audio input name. Never guesses "BOYA BY-M1" unless the hardware
     * explicitly reports BOYA / BY-M1 in its product string.
     */
    fun resolveHonestDeviceName(productName: String?, type: MicrophoneDeviceType): String {
        val clean = productName?.trim().orEmpty()
        return when (type) {
            MicrophoneDeviceType.BUILTIN_MIC -> {
                if (clean.isNotBlank() && !clean.equals("default", ignoreCase = true)) {
                    "Built-in Mic ($clean)"
                } else {
                    "Built-in Phone Microphone"
                }
            }
            MicrophoneDeviceType.WIRED_HEADSET_35MM -> {
                if (clean.isNotBlank() && !clean.equals("default", ignoreCase = true)) {
                    "3.5mm Wired Headset ($clean)"
                } else {
                    "3.5mm Wired Headset Mic"
                }
            }
            MicrophoneDeviceType.USB_MICROPHONE -> {
                if (clean.isNotBlank()) "USB Mic ($clean)" else "USB-C Microphone"
            }
            MicrophoneDeviceType.USB_AUDIO_INTERFACE -> {
                if (clean.isNotBlank()) "USB Interface ($clean)" else "USB Audio Interface"
            }
            MicrophoneDeviceType.BLUETOOTH_WIRELESS -> {
                if (clean.isNotBlank()) "Wireless Mic ($clean)" else "Bluetooth Wireless Mic"
            }
            MicrophoneDeviceType.UNKNOWN_EXTERNAL -> {
                if (clean.isNotBlank()) clean else "External Audio Input"
            }
        }
    }
}
