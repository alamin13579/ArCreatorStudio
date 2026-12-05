package com.alaminitbd.onecreatorsoft.screenrecord

/**
 * Shared monotonic nanosecond timebase for synchronized video and audio MediaMuxer tracks.
 * Guarantees non-negative, strictly monotonic presentation timestamps (microseconds) across
 * start, pause, resume, and stop transitions.
 */
class RecordingTimebase(
    private val nanoClock: () -> Long = { System.nanoTime() }
) {
    private var startNs: Long = 0L
    private var pauseStartNs: Long = 0L
    private var pausedAccumulatorNs: Long = 0L
    private var started: Boolean = false
    private var paused: Boolean = false

    private var lastVideoPtsUs: Long = -1L
    private var lastAudioPtsUs: Long = -1L
    private var audioAnchorUs: Long = -1L
    private var audioAnchorSamples: Long = 0L

    @Synchronized
    fun start(nowNs: Long = nanoClock()) {
        startNs = nowNs
        pauseStartNs = 0L
        pausedAccumulatorNs = 0L
        started = true
        paused = false
        lastVideoPtsUs = -1L
        lastAudioPtsUs = -1L
        audioAnchorUs = -1L
        audioAnchorSamples = 0L
    }

    @Synchronized
    fun pause(nowNs: Long = nanoClock()): Long? {
        if (!started || paused) return null
        pauseStartNs = nowNs
        paused = true
        return activeElapsedNsLocked(pauseStartNs) / 1_000_000L
    }

    @Synchronized
    fun resume(nowNs: Long = nanoClock()): Boolean {
        if (!started || !paused) return false
        val pauseSpan = (nowNs - pauseStartNs).coerceAtLeast(0L)
        pausedAccumulatorNs += pauseSpan
        pauseStartNs = 0L
        paused = false
        // Re-anchor audio sample progression cleanly to the post-pause timeline
        audioAnchorUs = -1L
        audioAnchorSamples = 0L
        return true
    }

    @Synchronized
    fun finalizeStop(nowNs: Long = nanoClock()): Long {
        if (!started) return 0L
        val elapsedNs = if (paused) {
            activeElapsedNsLocked(pauseStartNs)
        } else {
            activeElapsedNsLocked(nowNs)
        }
        return (elapsedNs / 1_000_000L).coerceAtLeast(0L)
    }

    @Synchronized
    fun currentActiveElapsedUs(nowNs: Long = nanoClock()): Long {
        if (!started) return 0L
        val refNs = if (paused) pauseStartNs else nowNs
        return (activeElapsedNsLocked(refNs) / 1_000L).coerceAtLeast(0L)
    }

    @Synchronized
    fun currentActiveElapsedMs(nowNs: Long = nanoClock()): Long {
        return currentActiveElapsedUs(nowNs) / 1_000L
    }

    /**
     * Generates a strictly monotonic, non-negative video presentation timestamp in microseconds
     * anchored to the active recording timebase (excluding paused intervals).
     */
    @Synchronized
    fun nextVideoPtsUs(eventNs: Long = nanoClock()): Long {
        if (!started) start(eventNs)
        val rawUs = (activeElapsedNsLocked(eventNs) / 1_000L).coerceAtLeast(0L)
        val monotonicUs = if (lastVideoPtsUs >= 0L && rawUs <= lastVideoPtsUs) {
            lastVideoPtsUs + 1L
        } else {
            rawUs
        }
        lastVideoPtsUs = monotonicUs
        return monotonicUs
    }

    /**
     * Generates a strictly monotonic, non-negative audio presentation timestamp in microseconds
     * derived from captured sample timing and aligned to the shared monotonic clock.
     * Re-anchors if drift exceeds 120ms (e.g. buffer dropout) while never stepping backward.
     */
    @Synchronized
    fun nextAudioPtsUs(
        frameCount: Int,
        sampleRate: Int,
        captureNs: Long = nanoClock()
    ): Long {
        if (!started) start(captureNs)
        val safeRate = sampleRate.coerceAtLeast(8000)
        val safeFrames = frameCount.coerceAtLeast(0).toLong()
        val clockUs = (activeElapsedNsLocked(captureNs) / 1_000L).coerceAtLeast(0L)

        val candidateUs = if (audioAnchorUs < 0L) {
            audioAnchorUs = clockUs
            audioAnchorSamples = safeFrames
            clockUs
        } else {
            val samplePtsUs = audioAnchorUs + ((audioAnchorSamples * 1_000_000L) / safeRate)
            audioAnchorSamples += safeFrames
            // Re-anchor smoothly if real-time clock drifted ahead/behind > 120ms (e.g., transient stall)
            if (kotlin.math.abs(clockUs - samplePtsUs) > 120_000L) {
                audioAnchorUs = clockUs
                audioAnchorSamples = safeFrames
                clockUs
            } else {
                samplePtsUs
            }
        }

        val monotonicUs = if (lastAudioPtsUs >= 0L && candidateUs <= lastAudioPtsUs) {
            lastAudioPtsUs + 1L
        } else {
            candidateUs.coerceAtLeast(0L)
        }
        lastAudioPtsUs = monotonicUs
        return monotonicUs
    }

    @Synchronized
    fun isPaused(): Boolean = paused

    @Synchronized
    fun reset() {
        startNs = 0L
        pauseStartNs = 0L
        pausedAccumulatorNs = 0L
        started = false
        paused = false
        lastVideoPtsUs = -1L
        lastAudioPtsUs = -1L
        audioAnchorUs = -1L
        audioAnchorSamples = 0L
    }

    private fun activeElapsedNsLocked(refNs: Long): Long {
        return (refNs - startNs - pausedAccumulatorNs).coerceAtLeast(0L)
    }
}
