package com.alaminitbd.onecreatorsoft.screenrecord

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

/**
 * Process-scoped state coordinator between [ScreenRecorderService] and [ScreenRecorderScreen].
 * Enforces single-session mutual exclusion and valid Pause/Resume/Stop state transitions.
 */
object ScreenRecorderStateHolder {

    private val _state = MutableStateFlow(ScreenRecordState.IDLE)
    val state: StateFlow<ScreenRecordState> = _state.asStateFlow()

    private val _elapsedMs = MutableStateFlow(0L)
    val elapsedMs: StateFlow<Long> = _elapsedMs.asStateFlow()

    private val _countdownRemainingSec = MutableStateFlow(0)
    val countdownRemainingSec: StateFlow<Int> = _countdownRemainingSec.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _completedRecording = MutableStateFlow<CompletedScreenRecording?>(null)
    val completedRecording: StateFlow<CompletedScreenRecording?> = _completedRecording.asStateFlow()

    private val _activeProjectId = MutableStateFlow<String?>(null)
    val activeProjectId: StateFlow<String?> = _activeProjectId.asStateFlow()

    private val _activeSessionId = MutableStateFlow<String?>(null)
    val activeSessionId: StateFlow<String?> = _activeSessionId.asStateFlow()

    private val _activeConfigSummary = MutableStateFlow("")
    val activeConfigSummary: StateFlow<String> = _activeConfigSummary.asStateFlow()

    private val _audioTelemetry = MutableStateFlow(AudioTelemetrySnapshot())
    val audioTelemetry: StateFlow<AudioTelemetrySnapshot> = _audioTelemetry.asStateFlow()

    private val _runtimeAudioNotice = MutableStateFlow<String?>(null)
    val runtimeAudioNotice: StateFlow<String?> = _runtimeAudioNotice.asStateFlow()

    @Synchronized
    fun canStartNewSession(): Boolean {
        return when (_state.value) {
            ScreenRecordState.IDLE,
            ScreenRecordState.COMPLETED,
            ScreenRecordState.ERROR -> true
            ScreenRecordState.COUNTDOWN,
            ScreenRecordState.PREPARING,
            ScreenRecordState.RECORDING,
            ScreenRecordState.PAUSED,
            ScreenRecordState.FINALIZING -> false
        }
    }

    @Synchronized
    fun tryAcquireSession(projectId: String): Boolean {
        if (!canStartNewSession()) return false
        _activeProjectId.value = projectId
        _activeSessionId.value = UUID.randomUUID().toString()
        _errorMessage.value = null
        _completedRecording.value = null
        _elapsedMs.value = 0L
        _countdownRemainingSec.value = 0
        _activeConfigSummary.value = ""
        _audioTelemetry.value = AudioTelemetrySnapshot()
        _runtimeAudioNotice.value = null
        _state.value = ScreenRecordState.PREPARING
        return true
    }

    @Synchronized
    fun tryStartCountdown(projectId: String, countdownSeconds: Int): Boolean {
        if (countdownSeconds <= 0) return tryAcquireSession(projectId)
        if (!canStartNewSession()) return false
        _activeProjectId.value = projectId
        _activeSessionId.value = UUID.randomUUID().toString()
        _errorMessage.value = null
        _completedRecording.value = null
        _elapsedMs.value = 0L
        _countdownRemainingSec.value = countdownSeconds
        _activeConfigSummary.value = ""
        _audioTelemetry.value = AudioTelemetrySnapshot()
        _runtimeAudioNotice.value = null
        _state.value = ScreenRecordState.COUNTDOWN
        return true
    }

    @Synchronized
    fun updateCountdownSeconds(remainingSeconds: Int) {
        if (_state.value == ScreenRecordState.COUNTDOWN) {
            _countdownRemainingSec.value = remainingSeconds.coerceAtLeast(0)
        }
    }

    @Synchronized
    fun transitionCountdownToPreparing(): Boolean {
        if (_state.value != ScreenRecordState.COUNTDOWN) return false
        _countdownRemainingSec.value = 0
        _state.value = ScreenRecordState.PREPARING
        return true
    }

    @Synchronized
    fun cancelCountdown(): Boolean {
        if (_state.value != ScreenRecordState.COUNTDOWN) return false
        _countdownRemainingSec.value = 0
        _activeProjectId.value = null
        _activeSessionId.value = null
        _state.value = ScreenRecordState.IDLE
        return true
    }

    @Synchronized
    fun markRecording(configSummary: String = "") {
        _errorMessage.value = null
        _countdownRemainingSec.value = 0
        if (configSummary.isNotBlank()) {
            _activeConfigSummary.value = configSummary
        }
        _state.value = ScreenRecordState.RECORDING
    }

    fun updateElapsed(ms: Long) {
        _elapsedMs.value = ms.coerceAtLeast(0L)
    }

    @Synchronized
    fun canPause(): Boolean = _state.value == ScreenRecordState.RECORDING

    @Synchronized
    fun canResume(): Boolean = _state.value == ScreenRecordState.PAUSED

    @Synchronized
    fun markPaused(frozenElapsedMs: Long): Boolean {
        if (_state.value != ScreenRecordState.RECORDING) return false
        _elapsedMs.value = frozenElapsedMs.coerceAtLeast(0L)
        _state.value = ScreenRecordState.PAUSED
        return true
    }

    @Synchronized
    fun markResumed(): Boolean {
        if (_state.value != ScreenRecordState.PAUSED) return false
        _state.value = ScreenRecordState.RECORDING
        return true
    }

    @Synchronized
    fun markFinalizing(): Boolean {
        return when (_state.value) {
            ScreenRecordState.RECORDING,
            ScreenRecordState.PAUSED,
            ScreenRecordState.PREPARING -> {
                _state.value = ScreenRecordState.FINALIZING
                true
            }
            else -> false
        }
    }

    @Synchronized
    fun markCompleted(recording: CompletedScreenRecording) {
        _errorMessage.value = null
        _completedRecording.value = recording
        _countdownRemainingSec.value = 0
        _state.value = ScreenRecordState.COMPLETED
    }

    @Synchronized
    fun markError(message: String) {
        _errorMessage.value = message
        _completedRecording.value = null
        _countdownRemainingSec.value = 0
        _state.value = ScreenRecordState.ERROR
    }

    fun updateAudioTelemetry(snapshot: AudioTelemetrySnapshot) {
        _audioTelemetry.value = snapshot
    }

    fun updateRuntimeAudioNotice(notice: String?) {
        _runtimeAudioNotice.value = notice
    }

    @Synchronized
    fun clearCompletedAndReset() {
        _completedRecording.value = null
        _errorMessage.value = null
        _elapsedMs.value = 0L
        _countdownRemainingSec.value = 0
        _activeProjectId.value = null
        _activeSessionId.value = null
        _activeConfigSummary.value = ""
        _audioTelemetry.value = AudioTelemetrySnapshot()
        _runtimeAudioNotice.value = null
        _state.value = ScreenRecordState.IDLE
    }
}
