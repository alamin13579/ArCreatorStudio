package com.alaminitbd.onecreatorsoft.audio.hardware

import kotlin.math.abs

/**
 * Stateful PCM signal analyzer with configurable clipping tolerance and time-windowed silence detection.
 * Deterministic and platform-independent so unit tests can drive exact sample buffers and timestamps.
 */
class MicrophoneMonitor(
    private val config: MicrophoneMonitoringConfig = MicrophoneMonitoringConfig()
) {
    private var lastClipTimestampMs: Long = 0L
    private var silenceWindowStartMs: Long = 0L
    private var hasInitializedClock: Boolean = false
    private var signalReceivedInSession: Boolean = false

    fun reset(nowMs: Long = 0L) {
        lastClipTimestampMs = 0L
        silenceWindowStartMs = nowMs
        hasInitializedClock = nowMs > 0L
        signalReceivedInSession = false
    }

    data class WindowAnalysis(
        val rmsNormalized: Float,
        val rmsDb: Float,
        val peakNormalized: Float,
        val peakDb: Float,
        val isInstantClipping: Boolean,
        val isStickyClipping: Boolean,
        val isProlongedSilence: Boolean,
        val hasReceivedSignal: Boolean,
        val signalStatus: SignalHealthStatus
    )

    fun analyzeWindow(
        samples: ShortArray,
        sampleCount: Int = samples.size,
        nowMs: Long = System.currentTimeMillis()
    ): WindowAnalysis {
        if (!hasInitializedClock) {
            silenceWindowStartMs = nowMs
            hasInitializedClock = true
        }

        if (samples.isEmpty() || sampleCount <= 0) {
            val prolonged = (nowMs - silenceWindowStartMs) >= config.silenceDurationMs
            return WindowAnalysis(
                rmsNormalized = 0f,
                rmsDb = MicrophoneSignalCalculator.MIN_DB,
                peakNormalized = 0f,
                peakDb = MicrophoneSignalCalculator.MIN_DB,
                isInstantClipping = false,
                isStickyClipping = lastClipTimestampMs > 0L && (nowMs - lastClipTimestampMs) < config.clipHoldMs,
                isProlongedSilence = prolonged,
                hasReceivedSignal = signalReceivedInSession,
                signalStatus = if (prolonged) SignalHealthStatus.NO_SIGNAL_SILENCE else SignalHealthStatus.IDLE
            )
        }

        val rms = MicrophoneSignalCalculator.calculateRms(samples, sampleCount)
        val rmsDb = MicrophoneSignalCalculator.amplitudeToDb(rms)
        val peak = MicrophoneSignalCalculator.calculatePeak(samples, sampleCount)
        val peakDb = MicrophoneSignalCalculator.amplitudeToDb(peak)

        val instantClip = MicrophoneSignalCalculator.checkClipping(samples, sampleCount, config.clipThresholdSample)
        if (instantClip) {
            lastClipTimestampMs = nowMs
        }
        val stickyClip = lastClipTimestampMs > 0L && (nowMs - lastClipTimestampMs) < config.clipHoldMs

        val isBelowSilence = MicrophoneSignalCalculator.checkSilence(rmsDb, config.silenceThresholdDb)
        if (!isBelowSilence) {
            silenceWindowStartMs = nowMs
            signalReceivedInSession = true
        }
        val prolongedSilence = (nowMs - silenceWindowStartMs) >= config.silenceDurationMs

        val status = when {
            stickyClip -> SignalHealthStatus.CLIPPING
            prolongedSilence -> SignalHealthStatus.NO_SIGNAL_SILENCE
            !isBelowSilence -> SignalHealthStatus.VALID_SIGNAL
            signalReceivedInSession -> SignalHealthStatus.VALID_SIGNAL
            else -> SignalHealthStatus.IDLE
        }

        return WindowAnalysis(
            rmsNormalized = rms,
            rmsDb = rmsDb,
            peakNormalized = peak,
            peakDb = peakDb,
            isInstantClipping = instantClip,
            isStickyClipping = stickyClip,
            isProlongedSilence = prolongedSilence,
            hasReceivedSignal = signalReceivedInSession,
            signalStatus = status
        )
    }
}
