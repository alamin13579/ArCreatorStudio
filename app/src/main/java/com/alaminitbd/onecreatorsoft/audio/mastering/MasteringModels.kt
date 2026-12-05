package com.alaminitbd.onecreatorsoft.audio.mastering

import com.alaminitbd.onecreatorsoft.audio.dsp.LoudnessAnalysisResult
import com.alaminitbd.onecreatorsoft.data.ExportHistoryEntity
import com.alaminitbd.onecreatorsoft.data.MediaAssetEntity

enum class AudioVersionLevel(val code: String) {
    ORIGINAL("ORIGINAL"),
    PROCESSED("PROCESSED"),
    MASTER("MASTER");

    companion object {
        fun fromCode(code: String?): AudioVersionLevel {
            return entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: ORIGINAL
        }
    }
}

data class MasteringAudioSource(
    val asset: MediaAssetEntity,
    val versionLevel: AudioVersionLevel,
    val originalAssetId: String?,
    val processedAssetId: String?,
    val sampleRate: Int = 48000,
    val channels: Int = 1,
    val bitDepth: Int = 16
)

enum class ChannelOutputMode(val code: String) {
    PRESERVE_SOURCE("PRESERVE_SOURCE"),
    MONO("MONO"),
    STEREO("STEREO")
}

enum class MasteringExportFormat(
    val code: String,
    val extension: String,
    val mimeType: String,
    val bitDepth: Int
) {
    WAV_16("WAV_16", "wav", "audio/wav", 16),
    WAV_24("WAV_24", "wav", "audio/wav", 24),
    AAC_M4A("AAC_M4A", "m4a", "audio/mp4", 16),
    MP3_UNAVAILABLE("MP3_UNAVAILABLE", "mp3", "audio/mpeg", 16);

    companion object {
        fun fromCode(code: String?): MasteringExportFormat {
            return entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: WAV_16
        }
    }
}

enum class ExportDestinationType(val code: String) {
    PROJECT("PROJECT"),
    SAF_URI("SAF_URI"),
    MEDIA_STORE("MEDIA_STORE");

    companion object {
        fun fromCode(code: String?): ExportDestinationType {
            return entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: PROJECT
        }
    }
}

enum class ExportStage(val code: String) {
    IDLE("IDLE"),
    PREPARING("PREPARING"),
    PROCESSING("PROCESSING"),
    ENCODING("ENCODING"),
    FINALIZING("FINALIZING"),
    VALIDATING("VALIDATING"),
    COMPLETED("COMPLETED"),
    FAILED("FAILED"),
    CANCELLED("CANCELLED")
}

enum class PlaybackPreviewMode {
    ORIGINAL,
    PROCESSED,
    MASTER
}

data class MasteringConfiguration(
    val presetId: String = "natural_voice_master",
    val bypassMastering: Boolean = false,
    val masterGainDb: Float = 0.0f, // [-12f, +12f]
    val warmthEqDb: Float = 0.5f, // [-6f, +6f] Low-shelf 140Hz
    val clarityEqDb: Float = 0.8f, // [-6f, +6f] Peaking 3.4kHz
    val gentleGlueCompressorEnabled: Boolean = true,
    val compressorThresholdDb: Float = -18.0f, // [-30f, -6f]
    val compressorRatio: Float = 2.0f, // [1.2f, 4.0f]
    val normalizeEnabled: Boolean = true,
    val targetRmsDb: Float = -18.0f, // [-24f, -12f]
    val limiterEnabled: Boolean = true,
    val limiterCeilingDb: Float = -1.0f, // [-6.0f, -0.2f]
    val exportFormat: MasteringExportFormat = MasteringExportFormat.WAV_16,
    val targetSampleRate: Int = 0, // 0 = Preserve Source; 44100 / 48000 explicit resample
    val channelMode: ChannelOutputMode = ChannelOutputMode.PRESERVE_SOURCE,
    val aacBitrateKbps: Int = 192,
    val customFileName: String = ""
) {
    fun clamped(): MasteringConfiguration = copy(
        masterGainDb = masterGainDb.coerceIn(-12f, 12f),
        warmthEqDb = warmthEqDb.coerceIn(-6f, 6f),
        clarityEqDb = clarityEqDb.coerceIn(-6f, 6f),
        compressorThresholdDb = compressorThresholdDb.coerceIn(-30f, -6f),
        compressorRatio = compressorRatio.coerceIn(1.2f, 4.0f),
        targetRmsDb = targetRmsDb.coerceIn(-24f, -12f),
        limiterCeilingDb = limiterCeilingDb.coerceIn(-6.0f, -0.2f),
        aacBitrateKbps = when {
            aacBitrateKbps <= 128 -> 128
            aacBitrateKbps <= 192 -> 192
            aacBitrateKbps <= 256 -> 256
            else -> 320
        }
    )
}

data class MasteringPreset(
    val id: String,
    val titleKey: String,
    val descriptionKey: String,
    val customName: String? = null,
    val isBuiltIn: Boolean = true,
    val config: MasteringConfiguration
) {
    companion object {
        fun getBuiltInPresets(): List<MasteringPreset> = listOf(
            MasteringPreset(
                id = "natural_voice_master",
                titleKey = "master_preset_natural_voice",
                descriptionKey = "master_preset_natural_voice_desc",
                config = MasteringConfiguration(
                    presetId = "natural_voice_master",
                    masterGainDb = 0.0f,
                    warmthEqDb = 0.4f,
                    clarityEqDb = 0.8f,
                    gentleGlueCompressorEnabled = true,
                    compressorThresholdDb = -18.0f,
                    compressorRatio = 2.0f,
                    normalizeEnabled = true,
                    targetRmsDb = -18.0f,
                    limiterEnabled = true,
                    limiterCeilingDb = -1.0f
                )
            ),
            MasteringPreset(
                id = "clean_speech_master",
                titleKey = "master_preset_clean_speech",
                descriptionKey = "master_preset_clean_speech_desc",
                config = MasteringConfiguration(
                    presetId = "clean_speech_master",
                    masterGainDb = 0.5f,
                    warmthEqDb = -0.3f,
                    clarityEqDb = 1.6f,
                    gentleGlueCompressorEnabled = true,
                    compressorThresholdDb = -17.0f,
                    compressorRatio = 2.4f,
                    normalizeEnabled = true,
                    targetRmsDb = -17.5f,
                    limiterEnabled = true,
                    limiterCeilingDb = -1.0f
                )
            ),
            MasteringPreset(
                id = "podcast_fm_master",
                titleKey = "master_preset_podcast_fm",
                descriptionKey = "master_preset_podcast_fm_desc",
                config = MasteringConfiguration(
                    presetId = "podcast_fm_master",
                    masterGainDb = 1.0f,
                    warmthEqDb = 1.5f,
                    clarityEqDb = 2.0f,
                    gentleGlueCompressorEnabled = true,
                    compressorThresholdDb = -15.5f,
                    compressorRatio = 3.0f,
                    normalizeEnabled = true,
                    targetRmsDb = -16.0f,
                    limiterEnabled = true,
                    limiterCeilingDb = -1.0f
                )
            ),
            MasteringPreset(
                id = "gojol_nasheed_master",
                titleKey = "master_preset_gojol_nasheed",
                descriptionKey = "master_preset_gojol_nasheed_desc",
                config = MasteringConfiguration(
                    presetId = "gojol_nasheed_master",
                    masterGainDb = 0.0f,
                    warmthEqDb = 1.0f,
                    clarityEqDb = 1.5f,
                    gentleGlueCompressorEnabled = true,
                    compressorThresholdDb = -18.0f,
                    compressorRatio = 2.2f,
                    normalizeEnabled = true,
                    targetRmsDb = -17.5f,
                    limiterEnabled = true,
                    limiterCeilingDb = -1.0f
                )
            ),
            MasteringPreset(
                id = "voice_over_master",
                titleKey = "master_preset_voice_over",
                descriptionKey = "master_preset_voice_over_desc",
                config = MasteringConfiguration(
                    presetId = "voice_over_master",
                    masterGainDb = 0.5f,
                    warmthEqDb = 0.8f,
                    clarityEqDb = 1.8f,
                    gentleGlueCompressorEnabled = true,
                    compressorThresholdDb = -16.5f,
                    compressorRatio = 2.6f,
                    normalizeEnabled = true,
                    targetRmsDb = -17.0f,
                    limiterEnabled = true,
                    limiterCeilingDb = -1.0f
                )
            ),
            MasteringPreset(
                id = "audio_story_master",
                titleKey = "master_preset_audio_story",
                descriptionKey = "master_preset_audio_story_desc",
                config = MasteringConfiguration(
                    presetId = "audio_story_master",
                    masterGainDb = 0.0f,
                    warmthEqDb = 1.2f,
                    clarityEqDb = 1.0f,
                    gentleGlueCompressorEnabled = true,
                    compressorThresholdDb = -18.5f,
                    compressorRatio = 2.0f,
                    normalizeEnabled = true,
                    targetRmsDb = -18.5f,
                    limiterEnabled = true,
                    limiterCeilingDb = -1.2f
                )
            ),
            MasteringPreset(
                id = "soft_recitation_master",
                titleKey = "master_preset_soft_recitation",
                descriptionKey = "master_preset_soft_recitation_desc",
                config = MasteringConfiguration(
                    presetId = "soft_recitation_master",
                    masterGainDb = 0.0f,
                    warmthEqDb = 1.4f,
                    clarityEqDb = 0.8f,
                    gentleGlueCompressorEnabled = true,
                    compressorThresholdDb = -19.5f,
                    compressorRatio = 1.8f,
                    normalizeEnabled = true,
                    targetRmsDb = -19.0f,
                    limiterEnabled = true,
                    limiterCeilingDb = -1.2f
                )
            )
        )

        fun getById(id: String): MasteringPreset {
            return getBuiltInPresets().firstOrNull { it.id.equals(id, ignoreCase = true) }
                ?: getBuiltInPresets().first()
        }
    }
}

data class MasteringAnalysisSummary(
    val sourceAnalysis: LoudnessAnalysisResult = LoudnessAnalysisResult(),
    val masteredAnalysis: LoudnessAnalysisResult = LoudnessAnalysisResult(),
    val appliedNormalizationGainDb: Float = 0.0f,
    val limiterMaxReductionDb: Float = 0.0f,
    val sanitizedNonFiniteCount: Long = 0L,
    val upscaled24BitFrom16BitSource: Boolean = false
)

data class MasteringResult(
    val masterWavFile: java.io.File,
    val floatSamplesFile: java.io.File? = null,
    val summary: MasteringAnalysisSummary,
    val sampleRate: Int,
    val channels: Int,
    val bitDepth: Int
)

data class ExportValidationResult(
    val isValid: Boolean,
    val containerVerified: Boolean,
    val fileSize: Long = 0L,
    val durationMs: Long = 0L,
    val sampleRate: Int = 0,
    val channels: Int = 0,
    val bitDepth: Int = 0,
    val errorMessage: String? = null
)

data class AudioExportOutcome(
    val exportHistory: ExportHistoryEntity,
    val masterAsset: MediaAssetEntity?,
    val resolvedUriString: String,
    val localPlayableFile: java.io.File?,
    val validation: ExportValidationResult
)
