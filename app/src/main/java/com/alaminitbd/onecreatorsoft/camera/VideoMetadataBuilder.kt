package com.alaminitbd.onecreatorsoft.camera

import org.json.JSONObject

enum class VideoStopReason {
    USER,
    CRITICAL_STORAGE,
    CRITICAL_THERMAL,
    UNBIND,
    ERROR,
    UNKNOWN
}

/**
 * Truthful metadata envelope separating hardware capabilities, requested preferences,
 * confirmed bound hardware config, and post-recording extracted track metadata.
 * Backward-compatible with v1/v2 metadata and legacy empty "{}" entries.
 */
data class VideoCaptureMetadata(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val source: String = "camera_studio_video",
    val captureTimestampMs: Long,
    // Extracted output track metadata (from finalized file)
    val width: Int? = null,
    val height: Int? = null,
    val durationMs: Long? = null,
    val fileSizeBytes: Long? = null,
    val extractedFrameRate: Float? = null,
    val codecMimeType: String? = null,
    // Requested user settings
    val requestedQuality: String? = null,
    val requestedFrameRate: Int? = null,
    val requestedWhiteBalance: String? = null,
    val requestedMirrorFront: Boolean? = null,
    val requestedAudioEnabled: Boolean? = null,
    val requestedStabilization: String? = null,
    // Hardware capability snapshot (strictly distinct from active recording output)
    val hardwareLevel: String = VALUE_UNKNOWN,
    val oisCapability: String = VALUE_UNKNOWN,
    val eisCapability: String = VALUE_UNKNOWN,
    val hdrHardwareCapabilities: String = VALUE_UNKNOWN,
    val compatibilityStatus: String = VALUE_UNKNOWN,
    // Confirmed hardware-applied / probed configuration
    val confirmedFrameRateRange: String? = null,
    val confirmedCameraFacing: String? = null,
    val confirmedLensInfo: String? = null,
    val confirmedDynamicRange: String = VALUE_UNKNOWN,
    val configuredStabilization: String = VALUE_UNKNOWN,
    val confirmedStabilization: String = VALUE_UNKNOWN,
    val confirmedStabilizationDetail: String? = null,
    val confirmedFrontMirrored: Boolean? = null,
    val confirmedAudioEnabled: Boolean? = null,
    val confirmedAudioState: String = VALUE_UNKNOWN,
    val stoppedReason: String = VideoStopReason.USER.name
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 3
        const val VALUE_UNKNOWN = "UNKNOWN"
    }
}

object VideoMetadataSerializer {

    fun toJsonString(meta: VideoCaptureMetadata): String {
        val root = JSONObject()
        root.put("schemaVersion", meta.schemaVersion)
        root.put("source", meta.source)
        root.put("captureTimestampMs", meta.captureTimestampMs)
        root.put("stoppedReason", meta.stoppedReason)

        val extracted = JSONObject()
        meta.width?.let { extracted.put("width", it) }
        meta.height?.let { extracted.put("height", it) }
        meta.durationMs?.let { extracted.put("durationMs", it) }
        meta.fileSizeBytes?.let { extracted.put("fileSizeBytes", it) }
        meta.extractedFrameRate?.let { extracted.put("extractedFrameRate", it.toDouble()) }
        extracted.put("codecMimeType", meta.codecMimeType ?: JSONObject.NULL)
        root.put("extracted", extracted)

        val requested = JSONObject()
        requested.put("quality", meta.requestedQuality ?: JSONObject.NULL)
        requested.put("frameRate", meta.requestedFrameRate ?: JSONObject.NULL)
        requested.put("whiteBalance", meta.requestedWhiteBalance ?: JSONObject.NULL)
        requested.put("mirrorFront", meta.requestedMirrorFront ?: JSONObject.NULL)
        requested.put("audioEnabled", meta.requestedAudioEnabled ?: JSONObject.NULL)
        requested.put("stabilization", meta.requestedStabilization ?: JSONObject.NULL)
        root.put("requested", requested)

        val hardware = JSONObject()
        hardware.put("hardwareLevel", meta.hardwareLevel)
        hardware.put("oisCapability", meta.oisCapability)
        hardware.put("eisCapability", meta.eisCapability)
        hardware.put("hdrHardwareCapabilities", meta.hdrHardwareCapabilities)
        hardware.put("compatibilityStatus", meta.compatibilityStatus)
        root.put("hardware", hardware)

        val confirmed = JSONObject()
        confirmed.put("frameRateRange", meta.confirmedFrameRateRange ?: JSONObject.NULL)
        confirmed.put("cameraFacing", meta.confirmedCameraFacing ?: JSONObject.NULL)
        confirmed.put("lensInfo", meta.confirmedLensInfo ?: JSONObject.NULL)
        confirmed.put("dynamicRange", meta.confirmedDynamicRange)
        confirmed.put("configuredStabilization", meta.configuredStabilization)
        confirmed.put("stabilization", meta.confirmedStabilization)
        confirmed.put("stabilizationDetail", meta.confirmedStabilizationDetail ?: JSONObject.NULL)
        confirmed.put("frontMirrored", meta.confirmedFrontMirrored ?: JSONObject.NULL)
        confirmed.put("audioEnabled", meta.confirmedAudioEnabled ?: JSONObject.NULL)
        confirmed.put("audioState", meta.confirmedAudioState)
        root.put("confirmed", confirmed)

        return root.toString()
    }

    /**
     * Backward-compatible, null-safe parser supporting schema v1, v2, and v3.
     * Returns null for empty or malformed JSON rather than throwing.
     */
    fun fromJsonString(rawJson: String?): VideoCaptureMetadata? {
        if (rawJson.isNullOrBlank() || rawJson.trim() == "{}") return null
        return try {
            val root = JSONObject(rawJson)
            if (!root.has("captureTimestampMs") && !root.has("extracted") && !root.has("requested")) {
                return null
            }
            val extracted = root.optJSONObject("extracted")
            val requested = root.optJSONObject("requested")
            val hardware = root.optJSONObject("hardware")
            val confirmed = root.optJSONObject("confirmed")

            VideoCaptureMetadata(
                schemaVersion = root.optInt("schemaVersion", 1),
                source = root.optString("source", "camera_studio_video").ifBlank { "camera_studio_video" },
                captureTimestampMs = root.optLong("captureTimestampMs", 0L),
                width = extracted?.optIntOrNull("width"),
                height = extracted?.optIntOrNull("height"),
                durationMs = extracted?.optLongOrNull("durationMs"),
                fileSizeBytes = extracted?.optLongOrNull("fileSizeBytes"),
                extractedFrameRate = extracted?.optFloatOrNull("extractedFrameRate"),
                codecMimeType = extracted?.optStringOrNull("codecMimeType"),
                requestedQuality = requested?.optStringOrNull("quality"),
                requestedFrameRate = requested?.optIntOrNull("frameRate"),
                requestedWhiteBalance = requested?.optStringOrNull("whiteBalance"),
                requestedMirrorFront = requested?.optBooleanOrNull("mirrorFront"),
                requestedAudioEnabled = requested?.optBooleanOrNull("audioEnabled"),
                requestedStabilization = requested?.optStringOrNull("stabilization"),
                hardwareLevel = hardware?.optStringOrNull("hardwareLevel") ?: VideoCaptureMetadata.VALUE_UNKNOWN,
                oisCapability = hardware?.optStringOrNull("oisCapability") ?: VideoCaptureMetadata.VALUE_UNKNOWN,
                eisCapability = hardware?.optStringOrNull("eisCapability") ?: VideoCaptureMetadata.VALUE_UNKNOWN,
                hdrHardwareCapabilities = hardware?.optStringOrNull("hdrHardwareCapabilities") ?: VideoCaptureMetadata.VALUE_UNKNOWN,
                compatibilityStatus = hardware?.optStringOrNull("compatibilityStatus") ?: VideoCaptureMetadata.VALUE_UNKNOWN,
                confirmedFrameRateRange = confirmed?.optStringOrNull("frameRateRange"),
                confirmedCameraFacing = confirmed?.optStringOrNull("cameraFacing"),
                confirmedLensInfo = confirmed?.optStringOrNull("lensInfo"),
                confirmedDynamicRange = confirmed?.optStringOrNull("dynamicRange") ?: VideoCaptureMetadata.VALUE_UNKNOWN,
                configuredStabilization = confirmed?.optStringOrNull("configuredStabilization") ?: VideoCaptureMetadata.VALUE_UNKNOWN,
                confirmedStabilization = confirmed?.optStringOrNull("stabilization") ?: VideoCaptureMetadata.VALUE_UNKNOWN,
                confirmedStabilizationDetail = confirmed?.optStringOrNull("stabilizationDetail"),
                confirmedFrontMirrored = confirmed?.optBooleanOrNull("frontMirrored"),
                confirmedAudioEnabled = confirmed?.optBooleanOrNull("audioEnabled"),
                confirmedAudioState = confirmed?.optStringOrNull("audioState") ?: VideoCaptureMetadata.VALUE_UNKNOWN,
                stoppedReason = root.optString("stoppedReason", VideoStopReason.UNKNOWN.name).ifBlank { VideoStopReason.UNKNOWN.name }
            )
        } catch (_: Throwable) {
            null
        }
    }

    private fun JSONObject.optStringOrNull(key: String): String? {
        if (!has(key) || isNull(key)) return null
        val value = optString(key, "").trim()
        return value.takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
    }

    private fun JSONObject.optIntOrNull(key: String): Int? =
        if (has(key) && !isNull(key)) runCatching { getInt(key) }.getOrNull() else null

    private fun JSONObject.optLongOrNull(key: String): Long? =
        if (has(key) && !isNull(key)) runCatching { getLong(key) }.getOrNull() else null

    private fun JSONObject.optFloatOrNull(key: String): Float? =
        if (has(key) && !isNull(key)) runCatching { getDouble(key).toFloat() }.getOrNull() else null

    private fun JSONObject.optBooleanOrNull(key: String): Boolean? =
        if (has(key) && !isNull(key)) runCatching { getBoolean(key) }.getOrNull() else null
}
