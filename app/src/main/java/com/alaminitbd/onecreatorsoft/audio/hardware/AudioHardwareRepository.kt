package com.alaminitbd.onecreatorsoft.audio.hardware

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Shared application-level singleton holding synchronized audio input hardware state
 * across the Audio Studio Dashboard, Audio Studio Workspace, and Microphone Test Screen.
 */
class AudioHardwareRepository private constructor(context: Context) {

    val deviceManager = MicrophoneDeviceManager(context.applicationContext)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _recordingSettings = MutableStateFlow(AudioRecordingSettings())
    val recordingSettings: StateFlow<AudioRecordingSettings> = _recordingSettings.asStateFlow()

    private val _monitoringConfig = MutableStateFlow(MicrophoneMonitoringConfig())
    val monitoringConfig: StateFlow<MicrophoneMonitoringConfig> = _monitoringConfig.asStateFlow()

    private val _resolvedFormat = MutableStateFlow(
        AudioInputRouter.resolveRecordingFormat(deviceManager.selectedDevice.value, preferredChannels = 1, prefer48kHz = true)
    )
    val resolvedFormat: StateFlow<AudioInputRouter.ResolvedRecordingFormat> = _resolvedFormat.asStateFlow()

    private val _confirmedDeviceId = MutableStateFlow<Int?>(null)
    val confirmedDeviceId: StateFlow<Int?> = _confirmedDeviceId.asStateFlow()

    private val _confirmedDeviceName = MutableStateFlow<String?>(null)
    val confirmedDeviceName: StateFlow<String?> = _confirmedDeviceName.asStateFlow()

    init {
        scope.launch {
            deviceManager.selectedDevice.collect { selected ->
                recomputeResolvedFormat(selected, _recordingSettings.value)
            }
        }
    }

    private fun recomputeResolvedFormat(
        selected: MicrophoneDeviceInfo?,
        settings: AudioRecordingSettings
    ) {
        _resolvedFormat.value = AudioInputRouter.resolveRecordingFormat(
            device = selected,
            preferredChannels = settings.preferredChannelCount,
            prefer48kHz = settings.preferredSampleRate == 48000
        )
    }

    fun updatePreferredSettings(sampleRate: Int? = null, channelCount: Int? = null) {
        val updated = _recordingSettings.value.copy(
            preferredSampleRate = sampleRate ?: _recordingSettings.value.preferredSampleRate,
            preferredChannelCount = (channelCount ?: _recordingSettings.value.preferredChannelCount).coerceIn(1, 2)
        )
        _recordingSettings.value = updated
        recomputeResolvedFormat(deviceManager.selectedDevice.value, updated)
    }

    fun markDeviceConfirmed(device: MicrophoneDeviceInfo?) {
        _confirmedDeviceId.value = device?.id
        _confirmedDeviceName.value = device?.name
    }

    companion object {
        @Volatile
        private var INSTANCE: AudioHardwareRepository? = null

        fun getInstance(context: Context): AudioHardwareRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: AudioHardwareRepository(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
}
