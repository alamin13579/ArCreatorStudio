package com.alaminitbd.onecreatorsoft.ui.camera

import com.alaminitbd.onecreatorsoft.audio.hardware.MicrophoneDeviceInfo
import com.alaminitbd.onecreatorsoft.audio.hardware.MicrophoneDeviceType

/**
 * Honestly classifies how CameraX [androidx.camera.video.Recorder] handles external microphone
 * routing on Android, because CameraX wraps its own internal AudioSource (CAMCORDER) and does
 * not expose AudioRecord.setPreferredDevice() or AudioRecord.routedDevice.
 */
enum class CameraAudioRouteSupportLevel {
    SILENT_OR_UNPERMITTED,
    BUILTIN_SYSTEM_DEFAULT,
    SYSTEM_POLICY_WIRED_EXTERNAL,
    LIMITED_BLUETOOTH_BEST_EFFORT
}

data class CameraAudioRoutingState(
    val isAudioEnabled: Boolean = true,
    val hasAudioPermission: Boolean = false,
    val availableDevices: List<MicrophoneDeviceInfo> = emptyList(),
    val selectedDevice: MicrophoneDeviceInfo? = null,
    val supportLevel: CameraAudioRouteSupportLevel = CameraAudioRouteSupportLevel.BUILTIN_SYSTEM_DEFAULT,
    val statusLabelKey: String = "camera_mic_status_builtin",
    val limitationNoticeKey: String? = "camera_mic_policy_note",
    val disconnectAlertDeviceName: String? = null
)

object CameraAudioRoutingResolver {

    fun resolve(
        isAudioEnabled: Boolean,
        hasAudioPermission: Boolean,
        availableDevices: List<MicrophoneDeviceInfo>,
        selectedDevice: MicrophoneDeviceInfo?,
        disconnectWarning: String?
    ): CameraAudioRoutingState {
        if (!isAudioEnabled || !hasAudioPermission) {
            return CameraAudioRoutingState(
                isAudioEnabled = isAudioEnabled,
                hasAudioPermission = hasAudioPermission,
                availableDevices = availableDevices,
                selectedDevice = selectedDevice,
                supportLevel = CameraAudioRouteSupportLevel.SILENT_OR_UNPERMITTED,
                statusLabelKey = if (!hasAudioPermission && isAudioEnabled) "camera_mic_permission_needed" else "camera_mic_silent",
                limitationNoticeKey = null,
                disconnectAlertDeviceName = disconnectWarning
            )
        }

        val activeDevice = selectedDevice
            ?: availableDevices.firstOrNull { it.type == MicrophoneDeviceType.BUILTIN_MIC }
            ?: availableDevices.firstOrNull()

        val (level, statusKey, limitKey) = when (activeDevice?.type) {
            MicrophoneDeviceType.USB_MICROPHONE,
            MicrophoneDeviceType.USB_AUDIO_INTERFACE,
            MicrophoneDeviceType.WIRED_HEADSET_35MM,
            MicrophoneDeviceType.UNKNOWN_EXTERNAL -> Triple(
                CameraAudioRouteSupportLevel.SYSTEM_POLICY_WIRED_EXTERNAL,
                "camera_mic_status_external_policy",
                "camera_mic_policy_note"
            )
            MicrophoneDeviceType.BLUETOOTH_WIRELESS -> Triple(
                CameraAudioRouteSupportLevel.LIMITED_BLUETOOTH_BEST_EFFORT,
                "camera_mic_status_bluetooth_limited",
                "camera_mic_bluetooth_limitation"
            )
            MicrophoneDeviceType.BUILTIN_MIC,
            null -> Triple(
                CameraAudioRouteSupportLevel.BUILTIN_SYSTEM_DEFAULT,
                "camera_mic_status_builtin",
                "camera_mic_policy_note"
            )
        }

        return CameraAudioRoutingState(
            isAudioEnabled = true,
            hasAudioPermission = true,
            availableDevices = availableDevices,
            selectedDevice = activeDevice,
            supportLevel = level,
            statusLabelKey = statusKey,
            limitationNoticeKey = limitKey,
            disconnectAlertDeviceName = disconnectWarning
        )
    }
}
