package com.alaminitbd.onecreatorsoft.camera

import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean

enum class VideoThermalLevel {
    NONE,
    LIGHT,
    MODERATE,
    SEVERE,
    CRITICAL,
    EMERGENCY,
    SHUTDOWN,
    UNSUPPORTED
}

data class VideoThermalState(
    val level: VideoThermalLevel = VideoThermalLevel.NONE,
    val isSupported: Boolean = false,
    val isMonitoringActive: Boolean = false,
    val shouldWarnUser: Boolean = false,
    val isSevereOrAbove: Boolean = false,
    val shouldRecommendGracefulStop: Boolean = false
)

/**
 * Pure JVM-testable thermal status mapper for Android PowerManager APIs (API 29+).
 */
object VideoThermalMapper {

    fun mapAndroidThermalStatus(status: Int?, sdkInt: Int = Build.VERSION.SDK_INT): VideoThermalLevel {
        if (sdkInt < Build.VERSION_CODES.Q || status == null) {
            return VideoThermalLevel.UNSUPPORTED
        }
        return when (status) {
            PowerManager.THERMAL_STATUS_NONE -> VideoThermalLevel.NONE
            PowerManager.THERMAL_STATUS_LIGHT -> VideoThermalLevel.LIGHT
            PowerManager.THERMAL_STATUS_MODERATE -> VideoThermalLevel.MODERATE
            PowerManager.THERMAL_STATUS_SEVERE -> VideoThermalLevel.SEVERE
            PowerManager.THERMAL_STATUS_CRITICAL -> VideoThermalLevel.CRITICAL
            PowerManager.THERMAL_STATUS_EMERGENCY -> VideoThermalLevel.EMERGENCY
            PowerManager.THERMAL_STATUS_SHUTDOWN -> VideoThermalLevel.SHUTDOWN
            else -> VideoThermalLevel.UNSUPPORTED
        }
    }

    fun buildState(
        level: VideoThermalLevel,
        isSupported: Boolean,
        isMonitoringActive: Boolean
    ): VideoThermalState {
        val warn = level == VideoThermalLevel.MODERATE ||
            level == VideoThermalLevel.SEVERE ||
            level == VideoThermalLevel.CRITICAL ||
            level == VideoThermalLevel.EMERGENCY ||
            level == VideoThermalLevel.SHUTDOWN
        val severe = level == VideoThermalLevel.SEVERE ||
            level == VideoThermalLevel.CRITICAL ||
            level == VideoThermalLevel.EMERGENCY ||
            level == VideoThermalLevel.SHUTDOWN
        val criticalStop = level == VideoThermalLevel.CRITICAL ||
            level == VideoThermalLevel.EMERGENCY ||
            level == VideoThermalLevel.SHUTDOWN

        return VideoThermalState(
            level = level,
            isSupported = isSupported,
            isMonitoringActive = isMonitoringActive,
            shouldWarnUser = warn,
            isSevereOrAbove = severe,
            shouldRecommendGracefulStop = criticalStop
        )
    }
}

/**
 * Event-driven thermal status monitor using PowerManager.OnThermalStatusChangedListener (API 29+).
 * Registers only while recording is active and guarantees leak-free removal.
 */
class VideoThermalMonitor(context: Context) {

    private val TAG = "VideoThermalMonitor"
    private val powerManager: PowerManager? = runCatching {
        context.applicationContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
    }.getOrNull()

    private val isListenerSupported: Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && powerManager != null

    private val _thermalState = MutableStateFlow(
        VideoThermalMapper.buildState(
            level = if (isListenerSupported) queryInitialLevel() else VideoThermalLevel.UNSUPPORTED,
            isSupported = isListenerSupported,
            isMonitoringActive = false
        )
    )
    val thermalState: StateFlow<VideoThermalState> = _thermalState.asStateFlow()

    private val listenerRegistered = AtomicBoolean(false)
    private val criticalStopDispatched = AtomicBoolean(false)

    @Volatile
    private var criticalStopCallback: (() -> Unit)? = null

    private val thermalListener: Any? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        PowerManager.OnThermalStatusChangedListener { status ->
            onStatusChanged(status)
        }
    } else null

    private fun queryInitialLevel(): VideoThermalLevel {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || powerManager == null) {
            return VideoThermalLevel.UNSUPPORTED
        }
        return try {
            VideoThermalMapper.mapAndroidThermalStatus(powerManager.currentThermalStatus, Build.VERSION.SDK_INT)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to query current thermal status", e)
            VideoThermalLevel.UNSUPPORTED
        }
    }

    fun startMonitoring(onCriticalThermalStop: () -> Unit) {
        criticalStopCallback = onCriticalThermalStop
        criticalStopDispatched.set(false)

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || powerManager == null) {
            _thermalState.value = VideoThermalMapper.buildState(
                level = VideoThermalLevel.UNSUPPORTED,
                isSupported = false,
                isMonitoringActive = false
            )
            return
        }

        val currentLevel = queryInitialLevel()
        val state = VideoThermalMapper.buildState(
            level = currentLevel,
            isSupported = true,
            isMonitoringActive = true
        )
        _thermalState.value = state

        if (listenerRegistered.compareAndSet(false, true)) {
            try {
                val listener = thermalListener as PowerManager.OnThermalStatusChangedListener
                powerManager.addThermalStatusListener(listener)
            } catch (e: Exception) {
                listenerRegistered.set(false)
                Log.w(TAG, "Failed to register PowerManager thermal listener", e)
                _thermalState.value = state.copy(isMonitoringActive = false)
                return
            }
        }

        if (state.shouldRecommendGracefulStop && criticalStopDispatched.compareAndSet(false, true)) {
            Log.w(TAG, "Critical thermal condition already present (${state.level}); initiating graceful stop")
            onCriticalThermalStop()
        }
    }

    private fun onStatusChanged(status: Int) {
        val level = VideoThermalMapper.mapAndroidThermalStatus(status, Build.VERSION.SDK_INT)
        val state = VideoThermalMapper.buildState(
            level = level,
            isSupported = isListenerSupported,
            isMonitoringActive = listenerRegistered.get()
        )
        _thermalState.value = state

        if (state.shouldRecommendGracefulStop && criticalStopDispatched.compareAndSet(false, true)) {
            Log.w(TAG, "Thermal status escalated to ${state.level}; triggering graceful recording stop")
            criticalStopCallback?.invoke()
        }
    }

    fun stopMonitoring() {
        criticalStopCallback = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && powerManager != null) {
            if (listenerRegistered.compareAndSet(true, false)) {
                try {
                    val listener = thermalListener as PowerManager.OnThermalStatusChangedListener
                    powerManager.removeThermalStatusListener(listener)
                } catch (e: Exception) {
                    Log.w(TAG, "Failed removing thermal status listener", e)
                }
            }
        }
        val level = if (isListenerSupported) queryInitialLevel() else VideoThermalLevel.UNSUPPORTED
        _thermalState.value = VideoThermalMapper.buildState(
            level = level,
            isSupported = isListenerSupported,
            isMonitoringActive = false
        )
    }

    fun release() {
        stopMonitoring()
    }
}
