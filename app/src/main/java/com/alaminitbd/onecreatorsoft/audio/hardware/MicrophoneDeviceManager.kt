package com.alaminitbd.onecreatorsoft.audio.hardware

import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.AudioRecord
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Universal manager for audio input devices and hardware routing.
 * Uses Android native AudioManager and AudioDeviceInfo APIs.
 * Never infers external microphone connection from FEATURE_MICROPHONE alone.
 */
class MicrophoneDeviceManager(private val context: Context) {

    private val TAG = "MicrophoneDeviceManager"
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private val _availableInputDevices = MutableStateFlow<List<MicrophoneDeviceInfo>>(emptyList())
    val availableInputDevices: StateFlow<List<MicrophoneDeviceInfo>> = _availableInputDevices.asStateFlow()

    private val _selectedDevice = MutableStateFlow<MicrophoneDeviceInfo?>(null)
    val selectedDevice: StateFlow<MicrophoneDeviceInfo?> = _selectedDevice.asStateFlow()

    private val _activeRoutedDevice = MutableStateFlow<MicrophoneDeviceInfo?>(null)
    val activeRoutedDevice: StateFlow<MicrophoneDeviceInfo?> = _activeRoutedDevice.asStateFlow()

    private val _routeStatus = MutableStateFlow(InputRouteStatus.DEVICE_DETECTED)
    val routeStatus: StateFlow<InputRouteStatus> = _routeStatus.asStateFlow()

    private val _isExternalMicConnected = MutableStateFlow(false)
    val isExternalMicConnected: StateFlow<Boolean> = _isExternalMicConnected.asStateFlow()

    private val _hasSystemMicFeature = MutableStateFlow(
        appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_MICROPHONE)
    )
    val hasSystemMicFeature: StateFlow<Boolean> = _hasSystemMicFeature.asStateFlow()

    private val _disconnectWarning = MutableStateFlow<String?>(null)
    val disconnectWarning: StateFlow<String?> = _disconnectWarning.asStateFlow()

    private var audioDeviceCallback: AudioDeviceCallback? = null
    private var isMonitoring = false

    init {
        refreshAvailableDevices()
        startMonitoring()
    }

    /**
     * Enumerates currently available audio input devices from AudioManager.
     * Strictly checks info.isSource so output sinks (speakers/A2DP playback) are excluded.
     */
    fun refreshAvailableDevices() {
        _hasSystemMicFeature.value = appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_MICROPHONE)
        val am = audioManager ?: return
        try {
            val devices = am.getDevices(AudioManager.GET_DEVICES_INPUTS)
            val mappedList = mutableListOf<MicrophoneDeviceInfo>()
            var hasBuiltin = false

            for (info in devices) {
                if (!info.isSource) continue
                val type = MicrophoneDeviceType.fromAudioDeviceInfo(info)
                if (type == MicrophoneDeviceType.BUILTIN_MIC) {
                    hasBuiltin = true
                }

                val sampleRates = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    info.sampleRates.toList()
                } else emptyList()

                val channelCounts = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    info.channelCounts.toList()
                } else emptyList()

                val productName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    info.productName?.toString()
                } else null

                val deviceName = AudioInputRouter.resolveHonestDeviceName(productName, type)

                mappedList.add(
                    MicrophoneDeviceInfo(
                        id = info.id,
                        name = deviceName,
                        type = type,
                        isSource = true,
                        channelCounts = channelCounts,
                        sampleRates = sampleRates,
                        isSyntheticFallback = false,
                        rawAudioDeviceInfo = info
                    )
                )
            }

            // Fallback synthetic entry ONLY when system array returned no input sources (e.g. Robolectric/minimal emulator)
            // Marked isSyntheticFallback=true so UI & router never falsely claim hardware route verification on it.
            if (!hasBuiltin && mappedList.isEmpty() && _hasSystemMicFeature.value) {
                mappedList.add(
                    MicrophoneDeviceInfo(
                        id = 0,
                        name = "Built-in Phone Microphone",
                        type = MicrophoneDeviceType.BUILTIN_MIC,
                        isSource = true,
                        channelCounts = listOf(1, 2),
                        sampleRates = listOf(48000, 44100),
                        isSyntheticFallback = true,
                        rawAudioDeviceInfo = null
                    )
                )
            }

            val hasExternal = mappedList.any { it.type.isExternal }
            _isExternalMicConnected.value = hasExternal
            _availableInputDevices.value = mappedList

            val currentSelected = _selectedDevice.value
            if (mappedList.isEmpty()) {
                _selectedDevice.value = null
                _routeStatus.value = InputRouteStatus.NO_INPUT_DEVICE
            } else if (currentSelected != null && mappedList.none { it.id == currentSelected.id }) {
                Log.w(TAG, "Selected device ${currentSelected.name} disconnected. Reverting to built-in fallback.")
                _disconnectWarning.value = currentSelected.name
                val fallback = getBestDefaultDevice(mappedList)
                _selectedDevice.value = fallback
                _activeRoutedDevice.value = null
                _routeStatus.value = InputRouteStatus.DISCONNECTED
            } else if (currentSelected == null) {
                val defaultDev = getBestDefaultDevice(mappedList)
                _selectedDevice.value = defaultDev
                _routeStatus.value = if (defaultDev != null) InputRouteStatus.DEVICE_SELECTED else InputRouteStatus.NO_INPUT_DEVICE
            } else {
                // Refresh metadata reference for already selected ID
                val refreshedSelected = mappedList.firstOrNull { it.id == currentSelected.id }
                if (refreshedSelected != null) {
                    _selectedDevice.value = refreshedSelected
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error enumerating audio input devices", e)
        }
    }

    /**
     * Selects an input device for future AudioRecord sessions.
     */
    fun selectDevice(device: MicrophoneDeviceInfo?) {
        _selectedDevice.value = device
        _disconnectWarning.value = null
        _routeStatus.value = if (device != null) InputRouteStatus.DEVICE_SELECTED else InputRouteStatus.NO_INPUT_DEVICE
        Log.i(TAG, "User selected input device: ${device?.name ?: "System Default"}")
    }

    fun dismissDisconnectWarning() {
        _disconnectWarning.value = null
        val selected = _selectedDevice.value
        _routeStatus.value = if (selected != null) InputRouteStatus.DEVICE_SELECTED else InputRouteStatus.NO_INPUT_DEVICE
    }

    fun notifyDisconnectDuringCapture(disconnectedDeviceName: String?) {
        val warningName = disconnectedDeviceName ?: _selectedDevice.value?.name ?: "External Microphone"
        refreshAvailableDevices()
        _disconnectWarning.value = warningName
        _routeStatus.value = InputRouteStatus.DISCONNECTED
    }

    fun updateRouteVerification(result: AudioInputRouter.RouteAttemptResult) {
        _routeStatus.value = result.routeStatus
        if (result.routedDeviceId != null) {
            val match = _availableInputDevices.value.firstOrNull { it.id == result.routedDeviceId }
            if (match != null) {
                _activeRoutedDevice.value = match.copy(isRouted = true)
            } else if (result.routedDeviceName != null && result.routedDeviceType != null) {
                _activeRoutedDevice.value = MicrophoneDeviceInfo(
                    id = result.routedDeviceId,
                    name = result.routedDeviceName,
                    type = result.routedDeviceType,
                    isSource = true,
                    channelCounts = listOf(1),
                    sampleRates = listOf(48000, 44100),
                    isRouted = true
                )
            }
        }
    }

    /**
     * Determines the best default device (prefers USB -> 3.5mm Wired -> Built-in).
     */
    fun getBestDefaultDevice(devices: List<MicrophoneDeviceInfo> = _availableInputDevices.value): MicrophoneDeviceInfo? {
        val usb = devices.firstOrNull { it.isUsbDevice }
        if (usb != null) return usb
        val wired = devices.firstOrNull { it.isWiredHeadset }
        if (wired != null) return wired
        return devices.firstOrNull { it.type == MicrophoneDeviceType.BUILTIN_MIC } ?: devices.firstOrNull()
    }

    /**
     * Detects optimal sample rate based on device capabilities: prefers 48000 Hz, falls back to 44100 Hz.
     */
    fun detectOptimalSampleRate(device: MicrophoneDeviceInfo? = _selectedDevice.value): Int {
        return AudioInputRouter.selectBestSampleRateFromCapabilities(device?.sampleRates ?: emptyList(), prefer48kHz = true)
    }

    /**
     * Applies preferred device routing and verifies AudioRecord.routedDevice.
     */
    fun applyRouting(audioRecord: AudioRecord, preferredDevice: MicrophoneDeviceInfo? = _selectedDevice.value): AudioInputRouter.RouteAttemptResult {
        val result = AudioInputRouter.applyAndVerifyRoute(audioRecord, preferredDevice)
        updateRouteVerification(result)
        return result
    }

    /**
     * Checks and verifies the actual routed device on an active AudioRecord instance.
     */
    fun checkActualRoutedDevice(audioRecord: AudioRecord, preferredDevice: MicrophoneDeviceInfo? = _selectedDevice.value): AudioInputRouter.RouteAttemptResult {
        val result = AudioInputRouter.verifyCurrentRoute(audioRecord, preferredDevice)
        updateRouteVerification(result)
        return result
    }

    /**
     * Starts listening for hardware device insertion / removal events.
     */
    fun startMonitoring() {
        if (isMonitoring || audioManager == null) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            audioDeviceCallback = object : AudioDeviceCallback() {
                override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                    val hasSourceAdded = addedDevices?.any { it.isSource } == true
                    if (hasSourceAdded) {
                        Log.i(TAG, "Audio input device attached")
                        refreshAvailableDevices()
                    }
                }

                override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
                    val removedSources = removedDevices?.filter { it.isSource }.orEmpty()
                    if (removedSources.isNotEmpty()) {
                        val activeOrSelectedId = _activeRoutedDevice.value?.id ?: _selectedDevice.value?.id
                        val lostActive = removedSources.firstOrNull { it.id == activeOrSelectedId }
                        if (lostActive != null) {
                            val type = MicrophoneDeviceType.fromAudioDeviceInfo(lostActive)
                            val productName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                                lostActive.productName?.toString()
                            } else null
                            _disconnectWarning.value = AudioInputRouter.resolveHonestDeviceName(productName, type)
                            _routeStatus.value = InputRouteStatus.DISCONNECTED
                        }
                        Log.i(TAG, "Audio input device detached")
                        refreshAvailableDevices()
                    }
                }
            }
            audioManager.registerAudioDeviceCallback(audioDeviceCallback, Handler(Looper.getMainLooper()))
            isMonitoring = true
        }
    }

    /**
     * Stops listening and cleans up callback resources.
     */
    fun stopMonitoring() {
        if (!isMonitoring || audioManager == null) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && audioDeviceCallback != null) {
            audioManager.unregisterAudioDeviceCallback(audioDeviceCallback)
            audioDeviceCallback = null
            isMonitoring = false
        }
    }
}
