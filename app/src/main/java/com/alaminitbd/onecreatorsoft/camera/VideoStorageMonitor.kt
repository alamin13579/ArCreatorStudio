package com.alaminitbd.onecreatorsoft.camera

import android.os.StatFs
import android.util.Log
import com.alaminitbd.onecreatorsoft.ui.camera.CameraQuality
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

enum class VideoStorageSeverity {
    NORMAL,
    LOW,
    CRITICAL,
    UNAVAILABLE
}

enum class BitrateEstimateSource {
    MEASURED_RECORDING,
    UNKNOWN
}

data class VideoStorageThresholds(
    val lowStorageMinBytes: Long = 500L * 1024L * 1024L,
    val criticalStorageMinBytes: Long = 150L * 1024L * 1024L,
    val uhdLowStorageMinBytes: Long = 1024L * 1024L * 1024L,
    val uhdCriticalStorageMinBytes: Long = 300L * 1024L * 1024L,
    val lowRemainingSecondsThreshold: Long = 180L,
    val criticalRemainingSecondsThreshold: Long = 30L,
    val pollIntervalMs: Long = 2000L
)

data class VideoStorageSnapshot(
    val availableBytes: Long = 0L,
    val severity: VideoStorageSeverity = VideoStorageSeverity.NORMAL,
    val estimatedRemainingSeconds: Long? = null,
    val bitrateSource: BitrateEstimateSource = BitrateEstimateSource.UNKNOWN,
    val isMonitoringActive: Boolean = false
)

/**
 * Pure JVM-testable storage evaluator for active video recording.
 * Never fabricates remaining recording time when throughput/bitrate is unknown.
 */
object VideoStorageCalculator {

    private const val THROUGHPUT_SAFETY_MARGIN = 1.15

    fun resolveByteThresholds(
        quality: CameraQuality,
        thresholds: VideoStorageThresholds = VideoStorageThresholds()
    ): Pair<Long, Long> {
        return if (quality == CameraQuality.UHD_4K) {
            thresholds.uhdLowStorageMinBytes to thresholds.uhdCriticalStorageMinBytes
        } else {
            thresholds.lowStorageMinBytes to thresholds.criticalStorageMinBytes
        }
    }

    fun computeMeasuredBitrateBps(
        bytesRecorded: Long,
        durationMs: Long,
        minSampleDurationMs: Long = 3000L
    ): Long? {
        if (bytesRecorded <= 0L || durationMs < minSampleDurationMs) return null
        val bits = bytesRecorded.toDouble() * 8.0
        val seconds = durationMs.toDouble() / 1000.0
        val bps = (bits / seconds).toLong()
        return bps.takeIf { it > 0L }
    }

    fun evaluate(
        availableBytes: Long,
        quality: CameraQuality,
        measuredOrKnownBitrateBps: Long?,
        thresholds: VideoStorageThresholds = VideoStorageThresholds(),
        isMonitoringActive: Boolean = false
    ): VideoStorageSnapshot {
        if (availableBytes < 0L) {
            return VideoStorageSnapshot(
                availableBytes = -1L,
                severity = VideoStorageSeverity.UNAVAILABLE,
                estimatedRemainingSeconds = null,
                bitrateSource = BitrateEstimateSource.UNKNOWN,
                isMonitoringActive = isMonitoringActive
            )
        }

        val (lowThresholdBytes, criticalThresholdBytes) = resolveByteThresholds(quality, thresholds)

        val validBitrate = measuredOrKnownBitrateBps?.takeIf { it > 0L }
        val estimatedSeconds = if (validBitrate != null) {
            val usableBytes = (availableBytes - criticalThresholdBytes).coerceAtLeast(0L)
            val safeBytesPerSec = (validBitrate.toDouble() / 8.0) * THROUGHPUT_SAFETY_MARGIN
            if (safeBytesPerSec > 0.0) {
                (usableBytes.toDouble() / safeBytesPerSec).toLong().coerceAtLeast(0L)
            } else null
        } else {
            null
        }

        val severity = when {
            availableBytes <= criticalThresholdBytes -> VideoStorageSeverity.CRITICAL
            estimatedSeconds != null && estimatedSeconds <= thresholds.criticalRemainingSecondsThreshold -> VideoStorageSeverity.CRITICAL
            availableBytes <= lowThresholdBytes -> VideoStorageSeverity.LOW
            estimatedSeconds != null && estimatedSeconds <= thresholds.lowRemainingSecondsThreshold -> VideoStorageSeverity.LOW
            else -> VideoStorageSeverity.NORMAL
        }

        return VideoStorageSnapshot(
            availableBytes = availableBytes,
            severity = severity,
            estimatedRemainingSeconds = estimatedSeconds,
            bitrateSource = if (validBitrate != null) BitrateEstimateSource.MEASURED_RECORDING else BitrateEstimateSource.UNKNOWN,
            isMonitoringActive = isMonitoringActive
        )
    }

    fun formatStorageSize(bytes: Long): String {
        if (bytes < 0L) return "--"
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 1024.0) {
            String.format(java.util.Locale.US, "%.1f GB", mb / 1024.0)
        } else {
            String.format(java.util.Locale.US, "%.0f MB", mb)
        }
    }

    fun formatRemainingTime(seconds: Long?): String? {
        if (seconds == null || seconds < 0L) return null
        val hrs = seconds / 3600L
        val mins = (seconds % 3600L) / 60L
        val secs = seconds % 60L
        return if (hrs > 0L) {
            String.format(java.util.Locale.US, "%d:%02d:%02d", hrs, mins, secs)
        } else {
            String.format(java.util.Locale.US, "%02d:%02d", mins, secs)
        }
    }
}

/**
 * Lightweight, lifecycle-safe continuous storage monitor for Camera Studio recording.
 * Executes StatFs checks on Dispatchers.IO without blocking the main thread.
 */
class VideoStorageMonitor(
    private val scope: CoroutineScope,
    private val thresholds: VideoStorageThresholds = VideoStorageThresholds()
) {
    private val TAG = "VideoStorageMonitor"

    private val _snapshot = MutableStateFlow(VideoStorageSnapshot())
    val snapshot: StateFlow<VideoStorageSnapshot> = _snapshot.asStateFlow()

    private var monitorJob: Job? = null
    private val criticalStopTriggered = AtomicBoolean(false)

    @Volatile
    private var latestMeasuredBitrateBps: Long? = null

    fun refreshOnce(targetDirectory: File, quality: CameraQuality): VideoStorageSnapshot {
        val available = readAvailableBytes(targetDirectory)
        val evaluated = VideoStorageCalculator.evaluate(
            availableBytes = available,
            quality = quality,
            measuredOrKnownBitrateBps = latestMeasuredBitrateBps,
            thresholds = thresholds,
            isMonitoringActive = monitorJob?.isActive == true
        )
        _snapshot.value = evaluated
        return evaluated
    }

    fun resetSessionMetrics() {
        latestMeasuredBitrateBps = null
        criticalStopTriggered.set(false)
    }

    fun updateRecordingProgress(bytesRecorded: Long, durationMs: Long) {
        val measured = VideoStorageCalculator.computeMeasuredBitrateBps(bytesRecorded, durationMs)
        if (measured != null) {
            latestMeasuredBitrateBps = measured
        }
    }

    fun startMonitoring(
        targetDirectory: File,
        qualityProvider: () -> CameraQuality,
        onCriticalStorageReached: () -> Unit
    ) {
        stopMonitoring()
        criticalStopTriggered.set(false)
        monitorJob = scope.launch(Dispatchers.IO) {
            while (isActive) {
                val quality = qualityProvider()
                val available = readAvailableBytes(targetDirectory)
                val snap = VideoStorageCalculator.evaluate(
                    availableBytes = available,
                    quality = quality,
                    measuredOrKnownBitrateBps = latestMeasuredBitrateBps,
                    thresholds = thresholds,
                    isMonitoringActive = true
                )
                _snapshot.value = snap

                if (snap.severity == VideoStorageSeverity.CRITICAL &&
                    criticalStopTriggered.compareAndSet(false, true)
                ) {
                    Log.w(TAG, "Critical storage threshold reached (${snap.availableBytes} bytes free); requesting graceful stop")
                    onCriticalStorageReached()
                    break
                }
                delay(thresholds.pollIntervalMs.coerceAtLeast(1000L))
            }
        }
    }

    fun stopMonitoring() {
        monitorJob?.cancel()
        monitorJob = null
        val cur = _snapshot.value
        if (cur.isMonitoringActive) {
            _snapshot.value = cur.copy(isMonitoringActive = false)
        }
    }

    private fun readAvailableBytes(targetDirectory: File): Long {
        return try {
            val probeDir = if (targetDirectory.exists()) targetDirectory else (targetDirectory.parentFile ?: targetDirectory)
            val stat = StatFs(probeDir.absolutePath)
            stat.availableBlocksLong * stat.blockSizeLong
        } catch (e: Exception) {
            Log.w(TAG, "StatFs failed while probing storage", e)
            -1L
        }
    }
}
