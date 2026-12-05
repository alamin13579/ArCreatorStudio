package com.alaminitbd.onecreatorsoft.camera

import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import kotlin.math.abs

/**
 * Pure-JVM representation of relevant Camera2 TotalCaptureResult telemetry fields.
 * Keeps telemetry confirmation and throttling 100% unit-testable without Android hardware.
 */
data class VideoCaptureResultSnapshot(
    val frameNumber: Long? = null,
    val elapsedRealtimeMs: Long = 0L,
    val sensorSensitivity: Int? = null,
    val sensorExposureTimeNs: Long? = null,
    val lensFocusDistance: Float? = null,
    val controlAeMode: Int? = null,
    val controlAeState: Int? = null,
    val controlAeLock: Boolean? = null,
    val controlAfMode: Int? = null,
    val controlAfState: Int? = null,
    val controlAwbMode: Int? = null,
    val controlVideoStabilizationMode: Int? = null
)

object VideoProTelemetryExtractor {
    fun fromTotalCaptureResult(
        result: TotalCaptureResult,
        elapsedRealtimeMs: Long
    ): VideoCaptureResultSnapshot {
        return VideoCaptureResultSnapshot(
            frameNumber = runCatching { result.frameNumber }.getOrNull(),
            elapsedRealtimeMs = elapsedRealtimeMs,
            sensorSensitivity = runCatching { result.get(CaptureResult.SENSOR_SENSITIVITY) }.getOrNull(),
            sensorExposureTimeNs = runCatching { result.get(CaptureResult.SENSOR_EXPOSURE_TIME) }.getOrNull(),
            lensFocusDistance = runCatching { result.get(CaptureResult.LENS_FOCUS_DISTANCE) }.getOrNull(),
            controlAeMode = runCatching { result.get(CaptureResult.CONTROL_AE_MODE) }.getOrNull(),
            controlAeState = runCatching { result.get(CaptureResult.CONTROL_AE_STATE) }.getOrNull(),
            controlAeLock = runCatching { result.get(CaptureResult.CONTROL_AE_LOCK) }.getOrNull(),
            controlAfMode = runCatching { result.get(CaptureResult.CONTROL_AF_MODE) }.getOrNull(),
            controlAfState = runCatching { result.get(CaptureResult.CONTROL_AF_STATE) }.getOrNull(),
            controlAwbMode = runCatching { result.get(CaptureResult.CONTROL_AWB_MODE) }.getOrNull(),
            controlVideoStabilizationMode = runCatching {
                result.get(CaptureResult.CONTROL_VIDEO_STABILIZATION_MODE)
            }.getOrNull()
        )
    }
}

/**
 * Observes CaptureResult snapshots, caches last valid metered ISO/shutter for companion EV pairing,
 * verifies requested vs confirmed Camera2 hardware state, and throttles StateFlow emissions (~140ms)
 * unless confirmation statuses change immediately.
 */
class VideoProTelemetryTracker(
    private val throttleIntervalMs: Long = DEFAULT_THROTTLE_MS
) {
    companion object {
        const val DEFAULT_THROTTLE_MS = 140L
    }

    private data class ConfirmSignature(
        val isoConfirm: VideoProTelemetryConfirmStatus,
        val shutterConfirm: VideoProTelemetryConfirmStatus,
        val focusConfirm: VideoProTelemetryConfirmStatus,
        val aeLockConfirm: VideoProTelemetryConfirmStatus,
        val afLockConfirm: VideoProTelemetryConfirmStatus,
        val wbConfirm: VideoProTelemetryConfirmStatus,
        val observedAeMode: Int?,
        val observedAfMode: Int?,
        val observedAwbMode: Int?,
        val observedAeLock: Boolean?
    )

    private var lastValidMeteredIso: Int? = null
    private var lastValidMeteredExposureNs: Long? = null
    private var hasEmitted: Boolean = false
    private var lastEmittedAtMs: Long = 0L
    private var lastSignature: ConfirmSignature? = null
    private var lastSnapshot: VideoProTelemetrySnapshot = VideoProTelemetrySnapshot()

    fun latestMeteredIso(): Int? = lastValidMeteredIso

    fun latestMeteredExposureNs(): Long? = lastValidMeteredExposureNs

    fun currentSnapshot(): VideoProTelemetrySnapshot = lastSnapshot

    fun processCaptureResult(
        snapshot: VideoCaptureResultSnapshot,
        activeRequest: VideoProCaptureRequest?
    ): VideoProTelemetrySnapshot? {
        // Always update metered reference on non-manual-AE frames even if UI emission is throttled
        if (snapshot.controlAeMode != null && snapshot.controlAeMode != CaptureRequest.CONTROL_AE_MODE_OFF) {
            snapshot.sensorSensitivity?.takeIf { it > 0 }?.let { lastValidMeteredIso = it }
            snapshot.sensorExposureTimeNs?.takeIf { it > 0L }?.let { lastValidMeteredExposureNs = it }
        }

        val isoConfirm = evaluateIsoConfirm(snapshot, activeRequest)
        val shutterConfirm = evaluateShutterConfirm(snapshot, activeRequest)
        val focusConfirm = evaluateFocusConfirm(snapshot, activeRequest)
        val aeLockConfirm = evaluateAeLockConfirm(snapshot, activeRequest)
        val afLockConfirm = evaluateAfLockConfirm(snapshot, activeRequest)
        val wbConfirm = evaluateWhiteBalanceConfirm(snapshot, activeRequest)

        val signature = ConfirmSignature(
            isoConfirm = isoConfirm,
            shutterConfirm = shutterConfirm,
            focusConfirm = focusConfirm,
            aeLockConfirm = aeLockConfirm,
            afLockConfirm = afLockConfirm,
            wbConfirm = wbConfirm,
            observedAeMode = snapshot.controlAeMode,
            observedAfMode = snapshot.controlAfMode,
            observedAwbMode = snapshot.controlAwbMode,
            observedAeLock = snapshot.controlAeLock
        )

        val statusChanged = !hasEmitted || signature != lastSignature
        val elapsedSinceLast = snapshot.elapsedRealtimeMs - lastEmittedAtMs
        val intervalElapsed = elapsedSinceLast >= throttleIntervalMs || elapsedSinceLast < 0L

        if (!statusChanged && !intervalElapsed) {
            return null
        }

        hasEmitted = true
        lastEmittedAtMs = snapshot.elapsedRealtimeMs
        lastSignature = signature

        val built = VideoProTelemetrySnapshot(
            observedAtElapsedMs = snapshot.elapsedRealtimeMs,
            frameNumber = snapshot.frameNumber,
            observedIso = snapshot.sensorSensitivity,
            observedExposureTimeNs = snapshot.sensorExposureTimeNs,
            observedFocusDiopters = snapshot.lensFocusDistance,
            observedAeMode = snapshot.controlAeMode,
            observedAeState = snapshot.controlAeState,
            observedAeLocked = snapshot.controlAeLock,
            observedAfMode = snapshot.controlAfMode,
            observedAfState = snapshot.controlAfState,
            observedAwbMode = snapshot.controlAwbMode,
            observedVideoStabilizationMode = snapshot.controlVideoStabilizationMode,
            isoConfirmStatus = isoConfirm,
            shutterConfirmStatus = shutterConfirm,
            focusConfirmStatus = focusConfirm,
            aeLockConfirmStatus = aeLockConfirm,
            afLockConfirmStatus = afLockConfirm,
            whiteBalanceConfirmStatus = wbConfirm,
            lastValidMeteredIso = lastValidMeteredIso,
            lastValidMeteredExposureNs = lastValidMeteredExposureNs,
            hasReceivedAnyResult = true
        )
        lastSnapshot = built
        return built
    }

    fun reset() {
        lastValidMeteredIso = null
        lastValidMeteredExposureNs = null
        hasEmitted = false
        lastEmittedAtMs = 0L
        lastSignature = null
        lastSnapshot = VideoProTelemetrySnapshot()
    }

    private fun evaluateIsoConfirm(
        snapshot: VideoCaptureResultSnapshot,
        request: VideoProCaptureRequest?
    ): VideoProTelemetryConfirmStatus {
        if (request == null || !request.isManualExposureRequested) {
            return if (snapshot.controlAeMode == null && snapshot.sensorSensitivity == null) {
                VideoProTelemetryConfirmStatus.UNKNOWN
            } else {
                VideoProTelemetryConfirmStatus.AUTO
            }
        }
        val aeMode = snapshot.controlAeMode ?: return VideoProTelemetryConfirmStatus.UNKNOWN
        if (aeMode != CaptureRequest.CONTROL_AE_MODE_OFF) {
            return VideoProTelemetryConfirmStatus.REQUESTED_PENDING
        }
        val requestedIso = request.sensorSensitivity ?: return VideoProTelemetryConfirmStatus.UNKNOWN
        val observedIso = snapshot.sensorSensitivity ?: return VideoProTelemetryConfirmStatus.UNKNOWN
        val tolerance = (requestedIso * 0.2f).coerceAtLeast(25f)
        return if (abs(observedIso - requestedIso) <= tolerance) {
            VideoProTelemetryConfirmStatus.CONFIRMED
        } else {
            VideoProTelemetryConfirmStatus.MISMATCH
        }
    }

    private fun evaluateShutterConfirm(
        snapshot: VideoCaptureResultSnapshot,
        request: VideoProCaptureRequest?
    ): VideoProTelemetryConfirmStatus {
        if (request == null || !request.isManualExposureRequested) {
            return if (snapshot.controlAeMode == null && snapshot.sensorExposureTimeNs == null) {
                VideoProTelemetryConfirmStatus.UNKNOWN
            } else {
                VideoProTelemetryConfirmStatus.AUTO
            }
        }
        val aeMode = snapshot.controlAeMode ?: return VideoProTelemetryConfirmStatus.UNKNOWN
        if (aeMode != CaptureRequest.CONTROL_AE_MODE_OFF) {
            return VideoProTelemetryConfirmStatus.REQUESTED_PENDING
        }
        val requestedNs = request.sensorExposureTimeNs ?: return VideoProTelemetryConfirmStatus.UNKNOWN
        val observedNs = snapshot.sensorExposureTimeNs ?: return VideoProTelemetryConfirmStatus.UNKNOWN
        val tolerance = (requestedNs * 0.2).coerceAtLeast(150_000.0)
        return if (abs(observedNs - requestedNs) <= tolerance) {
            VideoProTelemetryConfirmStatus.CONFIRMED
        } else {
            VideoProTelemetryConfirmStatus.MISMATCH
        }
    }

    private fun evaluateFocusConfirm(
        snapshot: VideoCaptureResultSnapshot,
        request: VideoProCaptureRequest?
    ): VideoProTelemetryConfirmStatus {
        if (request == null || !request.isManualFocusRequested) {
            return if (snapshot.controlAfMode == null) {
                VideoProTelemetryConfirmStatus.UNKNOWN
            } else {
                VideoProTelemetryConfirmStatus.AUTO
            }
        }
        val afMode = snapshot.controlAfMode ?: return VideoProTelemetryConfirmStatus.UNKNOWN
        if (afMode != CaptureRequest.CONTROL_AF_MODE_OFF) {
            return VideoProTelemetryConfirmStatus.REQUESTED_PENDING
        }
        val requestedDist = request.lensFocusDistance
        val observedDist = snapshot.lensFocusDistance
        return if (requestedDist != null && observedDist != null) {
            if (abs(observedDist - requestedDist) <= 0.35f) {
                VideoProTelemetryConfirmStatus.CONFIRMED
            } else {
                VideoProTelemetryConfirmStatus.MISMATCH
            }
        } else {
            VideoProTelemetryConfirmStatus.CONFIRMED
        }
    }

    private fun evaluateAeLockConfirm(
        snapshot: VideoCaptureResultSnapshot,
        request: VideoProCaptureRequest?
    ): VideoProTelemetryConfirmStatus {
        if (request == null || !request.aeLock) {
            return if (snapshot.controlAeLock == null && snapshot.controlAeMode == null) {
                VideoProTelemetryConfirmStatus.UNKNOWN
            } else {
                VideoProTelemetryConfirmStatus.AUTO
            }
        }
        val observedLock = snapshot.controlAeLock ?: return VideoProTelemetryConfirmStatus.UNKNOWN
        return if (observedLock) {
            VideoProTelemetryConfirmStatus.CONFIRMED
        } else {
            VideoProTelemetryConfirmStatus.REQUESTED_PENDING
        }
    }

    private fun evaluateAfLockConfirm(
        snapshot: VideoCaptureResultSnapshot,
        request: VideoProCaptureRequest?
    ): VideoProTelemetryConfirmStatus {
        val lockRequested = request != null &&
            request.effectiveSettings.controlMode == VideoControlMode.PRO &&
            request.effectiveSettings.afLocked &&
            !request.isManualFocusRequested
        if (!lockRequested) {
            return if (snapshot.controlAfState == null && snapshot.controlAfMode == null) {
                VideoProTelemetryConfirmStatus.UNKNOWN
            } else {
                VideoProTelemetryConfirmStatus.AUTO
            }
        }
        val afState = snapshot.controlAfState
        if (afState == CaptureResult.CONTROL_AF_STATE_FOCUSED_LOCKED ||
            afState == CaptureResult.CONTROL_AF_STATE_NOT_FOCUSED_LOCKED
        ) {
            return VideoProTelemetryConfirmStatus.CONFIRMED
        }
        if (snapshot.controlAfMode == CaptureRequest.CONTROL_AF_MODE_AUTO &&
            afState != null &&
            afState != CaptureResult.CONTROL_AF_STATE_ACTIVE_SCAN
        ) {
            return VideoProTelemetryConfirmStatus.CONFIRMED
        }
        return if (afState == null && snapshot.controlAfMode == null) {
            VideoProTelemetryConfirmStatus.UNKNOWN
        } else {
            VideoProTelemetryConfirmStatus.REQUESTED_PENDING
        }
    }

    private fun evaluateWhiteBalanceConfirm(
        snapshot: VideoCaptureResultSnapshot,
        request: VideoProCaptureRequest?
    ): VideoProTelemetryConfirmStatus {
        val observedAwb = snapshot.controlAwbMode ?: return VideoProTelemetryConfirmStatus.UNKNOWN
        val targetAwb = request?.awbMode ?: return VideoProTelemetryConfirmStatus.AUTO
        if (targetAwb == CaptureRequest.CONTROL_AWB_MODE_AUTO && observedAwb == CaptureRequest.CONTROL_AWB_MODE_AUTO) {
            return VideoProTelemetryConfirmStatus.AUTO
        }
        return if (observedAwb == targetAwb) {
            VideoProTelemetryConfirmStatus.CONFIRMED
        } else {
            VideoProTelemetryConfirmStatus.REQUESTED_PENDING
        }
    }
}
