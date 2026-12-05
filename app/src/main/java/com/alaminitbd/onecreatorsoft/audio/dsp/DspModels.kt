package com.alaminitbd.onecreatorsoft.audio.dsp

import com.alaminitbd.onecreatorsoft.audio.model.AudioEffectConfig

enum class BiquadFilterType {
    HIGH_PASS,
    LOW_PASS,
    LOW_SHELF,
    PEAKING,
    HIGH_SHELF
}

data class EqBandConfig(
    val id: String,
    val label: String,
    val type: BiquadFilterType,
    val frequencyHz: Float,
    val gainDb: Float = 0f,
    val q: Float = 1.0f,
    val enabled: Boolean = true
)

enum class NoiseReductionMode {
    CONSERVATIVE_ADAPTIVE,
    NOISE_PROFILE
}

data class NoiseReductionConfig(
    val enabled: Boolean = false,
    val mode: NoiseReductionMode = NoiseReductionMode.CONSERVATIVE_ADAPTIVE,
    val amount: Float = 0.35f, // Conservative default [0f..1f]
    val profilePreset: String = "conservative", // "conservative", "balanced", "stronger"
    val noiseProfileMagnitude: List<Float> = emptyList(),
    val profileFftSize: Int = 1024,
    val profileSampleRate: Int = 48000,
    val profileDurationMs: Long = 0L,
    val profileStartMs: Long = 0L,
    val profileRmsDb: Float = -96f
)

data class NoiseGateConfig(
    val enabled: Boolean = false,
    val thresholdDb: Float = -46.0f,
    val attackMs: Float = 8.0f,
    val holdMs: Float = 90.0f,
    val releaseMs: Float = 170.0f,
    val rangeDb: Float = -36.0f,
    val hysteresisDb: Float = 4.0f
)

data class ParametricEqConfig(
    val enabled: Boolean = false,
    val bands: List<EqBandConfig> = defaultVoiceBands()
) {
    companion object {
        fun defaultVoiceBands(): List<EqBandConfig> = listOf(
            EqBandConfig("hpf", "Low Cut", BiquadFilterType.HIGH_PASS, 80f, 0f, 0.707f, enabled = true),
            EqBandConfig("low_shelf", "Low Body", BiquadFilterType.LOW_SHELF, 140f, 0f, 0.707f, enabled = true),
            EqBandConfig("mud_cut", "Low-Mid", BiquadFilterType.PEAKING, 280f, 0f, 1.2f, enabled = true),
            EqBandConfig("mid", "Mid", BiquadFilterType.PEAKING, 1200f, 0f, 1.0f, enabled = true),
            EqBandConfig("presence", "Presence", BiquadFilterType.PEAKING, 3600f, 0f, 1.1f, enabled = true),
            EqBandConfig("air", "Air", BiquadFilterType.HIGH_SHELF, 10000f, 0f, 0.707f, enabled = true)
        )
    }
}

data class CompressorConfig(
    val enabled: Boolean = false,
    val thresholdDb: Float = -16.0f,
    val ratio: Float = 3.0f,
    val attackMs: Float = 12.0f,
    val releaseMs: Float = 120.0f,
    val kneeDb: Float = 6.0f,
    val makeupGainDb: Float = 1.5f
)

data class DeEsserConfig(
    val enabled: Boolean = false,
    val frequencyHz: Float = 6200f,
    val bandwidthHz: Float = 2400f,
    val thresholdDb: Float = -24f,
    val reductionDb: Float = 6.0f
)

data class LimiterConfig(
    val enabled: Boolean = true,
    val ceilingDb: Float = -1.0f,
    val attackMs: Float = 1.0f,
    val releaseMs: Float = 60.0f,
    val lookaheadMs: Float = 2.0f
)

data class ReverbConfig(
    val enabled: Boolean = false,
    val presetId: String = "none", // "none", "small_room", "studio", "large_room"
    val roomSize: Float = 0.35f,
    val decay: Float = 0.35f,
    val damping: Float = 0.45f,
    val wetMix: Float = 0.18f
)

data class EchoConfig(
    val enabled: Boolean = false,
    val delayMs: Float = 220f,
    val feedback: Float = 0.28f, // Bounded <= 0.75f
    val wetMix: Float = 0.18f
)

data class NormalizationConfig(
    val enabled: Boolean = false,
    val targetRmsDb: Float = -18.0f,
    val peakCeilingDb: Float = -1.0f
)

data class AudioDspSettings(
    val presetId: String = "natural_voice",
    val globalBypass: Boolean = false,
    val noiseReduction: NoiseReductionConfig = NoiseReductionConfig(),
    val noiseGate: NoiseGateConfig = NoiseGateConfig(),
    val parametricEq: ParametricEqConfig = ParametricEqConfig(),
    val compressor: CompressorConfig = CompressorConfig(),
    val deEsser: DeEsserConfig = DeEsserConfig(),
    val reverb: ReverbConfig = ReverbConfig(),
    val echo: EchoConfig = EchoConfig(),
    val limiter: LimiterConfig = LimiterConfig(),
    val normalization: NormalizationConfig = NormalizationConfig()
) {
    fun hasAnyActiveEffect(): Boolean {
        if (globalBypass) return false
        return noiseReduction.enabled ||
            noiseGate.enabled ||
            (parametricEq.enabled && parametricEq.bands.any { it.enabled }) ||
            compressor.enabled ||
            deEsser.enabled ||
            reverb.enabled ||
            echo.enabled ||
            limiter.enabled ||
            normalization.enabled
    }

    companion object {
        fun fromLegacyEffectConfig(legacy: AudioEffectConfig): AudioDspSettings {
            val baseBands = ParametricEqConfig.defaultVoiceBands().toMutableList()
            val hasEqAdjustments = legacy.bassBoostStrength > 0 || legacy.equalizerBands.values.any { kotlin.math.abs(it) > 0.05f }
            if (legacy.bassBoostStrength > 0) {
                val gainDb = (legacy.bassBoostStrength.coerceIn(0, 1000) / 1000f) * 6.0f
                val idx = baseBands.indexOfFirst { it.id == "low_shelf" }
                if (idx >= 0) {
                    baseBands[idx] = baseBands[idx].copy(gainDb = gainDb)
                }
            }
            val legacyReverb = legacy.reverbPreset.lowercase()
            val isEchoPreset = legacyReverb == "echo"
            val isReverbPreset = legacyReverb != "none" && legacyReverb.isNotBlank() && !isEchoPreset

            val revConfig = when (legacyReverb) {
                "small_room" -> ReverbConfig(enabled = true, presetId = "small_room", roomSize = 0.28f, decay = 0.28f, damping = 0.50f, wetMix = 0.18f)
                "studio" -> ReverbConfig(enabled = true, presetId = "studio", roomSize = 0.42f, decay = 0.35f, damping = 0.42f, wetMix = 0.22f)
                "large_room" -> ReverbConfig(enabled = true, presetId = "large_room", roomSize = 0.72f, decay = 0.52f, damping = 0.35f, wetMix = 0.28f)
                else -> ReverbConfig(enabled = false, presetId = "none")
            }

            val echoConfig = if (isEchoPreset) {
                EchoConfig(enabled = true, delayMs = 220f, feedback = 0.35f, wetMix = 0.25f)
            } else {
                EchoConfig(enabled = false)
            }

            return AudioDspSettings(
                presetId = "custom",
                parametricEq = ParametricEqConfig(enabled = hasEqAdjustments, bands = baseBands),
                compressor = CompressorConfig(
                    enabled = legacy.compressorEnabled,
                    thresholdDb = legacy.thresholdDb,
                    ratio = legacy.ratio,
                    makeupGainDb = if (legacy.compressorEnabled) 1.5f else 0f
                ),
                reverb = revConfig.copy(enabled = isReverbPreset),
                echo = echoConfig,
                limiter = LimiterConfig(enabled = true, ceilingDb = -1.0f)
            )
        }
    }
}

data class SilenceRegion(
    val startMs: Long,
    val endMs: Long,
    val durationMs: Long
)

data class LoudnessAnalysisResult(
    val sampleRate: Int = 48000,
    val channels: Int = 1,
    val totalFrames: Long = 0L,
    val durationMs: Long = 0L,
    val rmsLinear: Float = 0f,
    val rmsDb: Float = -96.0f,
    val samplePeakLinear: Float = 0f,
    val samplePeakDb: Float = -96.0f,
    val clippingSampleCount: Long = 0L,
    val silenceRegionsCount: Int = 0,
    val totalSilenceMs: Long = 0L,
    val crestFactorDb: Float = 0f,
    val suggestedSafeGainDb: Float = 0f,
    val peakHeadroomDb: Float = 96.0f,
    val measurementNote: String = "Measured from PCM Sample RMS & Sample Peak (not ITU-R LUFS)"
)

data class DspProcessingMetrics(
    val compressorMaxGainReductionDb: Float = 0f,
    val deEsserMaxReductionDb: Float = 0f,
    val limiterMaxReductionDb: Float = 0f,
    val noiseReductionAvgAttenuationDb: Float = 0f,
    val gateClosedPercent: Float = 0f,
    val normalizationAppliedGainDb: Float = 0f,
    val outputClippedSamplesClamped: Long = 0L,
    val nanOrInfSanitizedCount: Long = 0L,
    val beforeAnalysis: LoudnessAnalysisResult = LoudnessAnalysisResult(),
    val afterAnalysis: LoudnessAnalysisResult = LoudnessAnalysisResult()
)

data class VoiceEnhancementPreset(
    val id: String,
    val titleKey: String,
    val descriptionKey: String,
    val isBuiltIn: Boolean = true,
    val settings: AudioDspSettings
) {
    companion object {
        fun getBuiltInPresets(): List<VoiceEnhancementPreset> = listOf(
            VoiceEnhancementPreset(
                id = "natural_voice",
                titleKey = "dsp_preset_natural_voice",
                descriptionKey = "dsp_preset_natural_voice_desc",
                settings = AudioDspSettings(
                    presetId = "natural_voice",
                    noiseReduction = NoiseReductionConfig(enabled = false, amount = 0.25f, profilePreset = "conservative"),
                    noiseGate = NoiseGateConfig(enabled = false, thresholdDb = -48f, rangeDb = -30f),
                    parametricEq = ParametricEqConfig(
                        enabled = true,
                        bands = listOf(
                            EqBandConfig("hpf", "Low Cut", BiquadFilterType.HIGH_PASS, 75f, 0f, 0.707f, true),
                            EqBandConfig("low_shelf", "Low Body", BiquadFilterType.LOW_SHELF, 130f, 0f, 0.707f, true),
                            EqBandConfig("mud_cut", "Low-Mid", BiquadFilterType.PEAKING, 280f, -1.0f, 1.2f, true),
                            EqBandConfig("mid", "Mid", BiquadFilterType.PEAKING, 1200f, 0f, 1.0f, true),
                            EqBandConfig("presence", "Presence", BiquadFilterType.PEAKING, 3500f, 1.2f, 1.1f, true),
                            EqBandConfig("air", "Air", BiquadFilterType.HIGH_SHELF, 10000f, 0.8f, 0.707f, true)
                        )
                    ),
                    compressor = CompressorConfig(enabled = true, thresholdDb = -18f, ratio = 2.2f, attackMs = 15f, releaseMs = 140f, kneeDb = 6f, makeupGainDb = 1.0f),
                    deEsser = DeEsserConfig(enabled = false),
                    reverb = ReverbConfig(enabled = false, presetId = "none"),
                    echo = EchoConfig(enabled = false),
                    limiter = LimiterConfig(enabled = true, ceilingDb = -1.0f),
                    normalization = NormalizationConfig(enabled = false, targetRmsDb = -18f, peakCeilingDb = -1.0f)
                )
            ),
            VoiceEnhancementPreset(
                id = "clean_speech",
                titleKey = "dsp_preset_clean_speech",
                descriptionKey = "dsp_preset_clean_speech_desc",
                settings = AudioDspSettings(
                    presetId = "clean_speech",
                    noiseReduction = NoiseReductionConfig(enabled = true, mode = NoiseReductionMode.CONSERVATIVE_ADAPTIVE, amount = 0.40f, profilePreset = "conservative"),
                    noiseGate = NoiseGateConfig(enabled = true, thresholdDb = -46f, attackMs = 8f, holdMs = 95f, releaseMs = 160f, rangeDb = -32f, hysteresisDb = 4f),
                    parametricEq = ParametricEqConfig(
                        enabled = true,
                        bands = listOf(
                            EqBandConfig("hpf", "Low Cut", BiquadFilterType.HIGH_PASS, 85f, 0f, 0.707f, true),
                            EqBandConfig("low_shelf", "Low Body", BiquadFilterType.LOW_SHELF, 140f, -0.5f, 0.707f, true),
                            EqBandConfig("mud_cut", "Low-Mid", BiquadFilterType.PEAKING, 260f, -2.0f, 1.2f, true),
                            EqBandConfig("mid", "Mid", BiquadFilterType.PEAKING, 1200f, 0.5f, 1.0f, true),
                            EqBandConfig("presence", "Presence", BiquadFilterType.PEAKING, 3600f, 2.0f, 1.1f, true),
                            EqBandConfig("air", "Air", BiquadFilterType.HIGH_SHELF, 10000f, 1.0f, 0.707f, true)
                        )
                    ),
                    compressor = CompressorConfig(enabled = true, thresholdDb = -16f, ratio = 2.8f, attackMs = 12f, releaseMs = 120f, kneeDb = 6f, makeupGainDb = 1.8f),
                    deEsser = DeEsserConfig(enabled = true, frequencyHz = 6200f, bandwidthHz = 2400f, thresholdDb = -25f, reductionDb = 5.0f),
                    reverb = ReverbConfig(enabled = false, presetId = "none"),
                    echo = EchoConfig(enabled = false),
                    limiter = LimiterConfig(enabled = true, ceilingDb = -1.0f),
                    normalization = NormalizationConfig(enabled = true, targetRmsDb = -18.0f, peakCeilingDb = -1.0f)
                )
            ),
            VoiceEnhancementPreset(
                id = "podcast_fm",
                titleKey = "dsp_preset_podcast_fm",
                descriptionKey = "dsp_preset_podcast_fm_desc",
                settings = AudioDspSettings(
                    presetId = "podcast_fm",
                    noiseReduction = NoiseReductionConfig(enabled = true, mode = NoiseReductionMode.CONSERVATIVE_ADAPTIVE, amount = 0.45f, profilePreset = "balanced"),
                    noiseGate = NoiseGateConfig(enabled = true, thresholdDb = -44f, attackMs = 6f, holdMs = 100f, releaseMs = 180f, rangeDb = -36f, hysteresisDb = 4f),
                    parametricEq = ParametricEqConfig(
                        enabled = true,
                        bands = listOf(
                            EqBandConfig("hpf", "Low Cut", BiquadFilterType.HIGH_PASS, 80f, 0f, 0.707f, true),
                            EqBandConfig("low_shelf", "Low Body", BiquadFilterType.LOW_SHELF, 130f, 2.0f, 0.707f, true),
                            EqBandConfig("mud_cut", "Low-Mid", BiquadFilterType.PEAKING, 280f, -2.5f, 1.3f, true),
                            EqBandConfig("mid", "Mid", BiquadFilterType.PEAKING, 1100f, 0.5f, 1.0f, true),
                            EqBandConfig("presence", "Presence", BiquadFilterType.PEAKING, 3400f, 2.5f, 1.1f, true),
                            EqBandConfig("air", "Air", BiquadFilterType.HIGH_SHELF, 9500f, 1.5f, 0.707f, true)
                        )
                    ),
                    compressor = CompressorConfig(enabled = true, thresholdDb = -15f, ratio = 3.8f, attackMs = 8f, releaseMs = 110f, kneeDb = 5f, makeupGainDb = 2.8f),
                    deEsser = DeEsserConfig(enabled = true, frequencyHz = 6300f, bandwidthHz = 2500f, thresholdDb = -24f, reductionDb = 6.5f),
                    reverb = ReverbConfig(enabled = false, presetId = "none"),
                    echo = EchoConfig(enabled = false),
                    limiter = LimiterConfig(enabled = true, ceilingDb = -1.0f),
                    normalization = NormalizationConfig(enabled = true, targetRmsDb = -16.5f, peakCeilingDb = -1.0f)
                )
            ),
            VoiceEnhancementPreset(
                id = "gojol_nasheed",
                titleKey = "dsp_preset_gojol_nasheed",
                descriptionKey = "dsp_preset_gojol_nasheed_desc",
                settings = AudioDspSettings(
                    presetId = "gojol_nasheed",
                    noiseReduction = NoiseReductionConfig(enabled = true, mode = NoiseReductionMode.CONSERVATIVE_ADAPTIVE, amount = 0.30f, profilePreset = "conservative"),
                    noiseGate = NoiseGateConfig(enabled = true, thresholdDb = -50f, attackMs = 12f, holdMs = 120f, releaseMs = 240f, rangeDb = -26f, hysteresisDb = 4f),
                    parametricEq = ParametricEqConfig(
                        enabled = true,
                        bands = listOf(
                            EqBandConfig("hpf", "Low Cut", BiquadFilterType.HIGH_PASS, 80f, 0f, 0.707f, true),
                            EqBandConfig("low_shelf", "Low Body", BiquadFilterType.LOW_SHELF, 150f, 1.5f, 0.707f, true),
                            EqBandConfig("mud_cut", "Low-Mid", BiquadFilterType.PEAKING, 280f, -1.5f, 1.2f, true),
                            EqBandConfig("mid", "Mid", BiquadFilterType.PEAKING, 1400f, 1.0f, 1.0f, true),
                            EqBandConfig("presence", "Presence", BiquadFilterType.PEAKING, 4000f, 2.0f, 1.1f, true),
                            EqBandConfig("air", "Air", BiquadFilterType.HIGH_SHELF, 10500f, 1.8f, 0.707f, true)
                        )
                    ),
                    compressor = CompressorConfig(enabled = true, thresholdDb = -17f, ratio = 2.6f, attackMs = 14f, releaseMs = 150f, kneeDb = 7f, makeupGainDb = 1.6f),
                    deEsser = DeEsserConfig(enabled = true, frequencyHz = 6500f, bandwidthHz = 2200f, thresholdDb = -24f, reductionDb = 5.0f),
                    reverb = ReverbConfig(enabled = true, presetId = "studio", roomSize = 0.46f, decay = 0.38f, damping = 0.42f, wetMix = 0.22f),
                    echo = EchoConfig(enabled = false, delayMs = 240f, feedback = 0.22f, wetMix = 0.10f),
                    limiter = LimiterConfig(enabled = true, ceilingDb = -1.0f),
                    normalization = NormalizationConfig(enabled = true, targetRmsDb = -18.0f, peakCeilingDb = -1.0f)
                )
            ),
            VoiceEnhancementPreset(
                id = "voice_over",
                titleKey = "dsp_preset_voice_over",
                descriptionKey = "dsp_preset_voice_over_desc",
                settings = AudioDspSettings(
                    presetId = "voice_over",
                    noiseReduction = NoiseReductionConfig(enabled = true, mode = NoiseReductionMode.CONSERVATIVE_ADAPTIVE, amount = 0.42f, profilePreset = "balanced"),
                    noiseGate = NoiseGateConfig(enabled = true, thresholdDb = -46f, attackMs = 6f, holdMs = 85f, releaseMs = 150f, rangeDb = -36f, hysteresisDb = 4f),
                    parametricEq = ParametricEqConfig(
                        enabled = true,
                        bands = listOf(
                            EqBandConfig("hpf", "Low Cut", BiquadFilterType.HIGH_PASS, 85f, 0f, 0.707f, true),
                            EqBandConfig("low_shelf", "Low Body", BiquadFilterType.LOW_SHELF, 140f, 1.0f, 0.707f, true),
                            EqBandConfig("mud_cut", "Low-Mid", BiquadFilterType.PEAKING, 300f, -2.0f, 1.3f, true),
                            EqBandConfig("mid", "Mid", BiquadFilterType.PEAKING, 1200f, 0.8f, 1.0f, true),
                            EqBandConfig("presence", "Presence", BiquadFilterType.PEAKING, 3800f, 2.2f, 1.0f, true),
                            EqBandConfig("air", "Air", BiquadFilterType.HIGH_SHELF, 10000f, 1.5f, 0.707f, true)
                        )
                    ),
                    compressor = CompressorConfig(enabled = true, thresholdDb = -16f, ratio = 3.2f, attackMs = 10f, releaseMs = 115f, kneeDb = 6f, makeupGainDb = 2.0f),
                    deEsser = DeEsserConfig(enabled = true, frequencyHz = 6200f, bandwidthHz = 2400f, thresholdDb = -25f, reductionDb = 5.5f),
                    reverb = ReverbConfig(enabled = false),
                    echo = EchoConfig(enabled = false),
                    limiter = LimiterConfig(enabled = true, ceilingDb = -1.0f),
                    normalization = NormalizationConfig(enabled = true, targetRmsDb = -17.5f, peakCeilingDb = -1.0f)
                )
            ),
            VoiceEnhancementPreset(
                id = "audio_story",
                titleKey = "dsp_preset_audio_story",
                descriptionKey = "dsp_preset_audio_story_desc",
                settings = AudioDspSettings(
                    presetId = "audio_story",
                    noiseReduction = NoiseReductionConfig(enabled = true, mode = NoiseReductionMode.CONSERVATIVE_ADAPTIVE, amount = 0.35f, profilePreset = "conservative"),
                    noiseGate = NoiseGateConfig(enabled = true, thresholdDb = -49f, attackMs = 10f, holdMs = 110f, releaseMs = 200f, rangeDb = -28f, hysteresisDb = 4f),
                    parametricEq = ParametricEqConfig(
                        enabled = true,
                        bands = listOf(
                            EqBandConfig("hpf", "Low Cut", BiquadFilterType.HIGH_PASS, 75f, 0f, 0.707f, true),
                            EqBandConfig("low_shelf", "Low Body", BiquadFilterType.LOW_SHELF, 140f, 1.2f, 0.707f, true),
                            EqBandConfig("mud_cut", "Low-Mid", BiquadFilterType.PEAKING, 270f, -1.5f, 1.2f, true),
                            EqBandConfig("mid", "Mid", BiquadFilterType.PEAKING, 1100f, 0.5f, 1.0f, true),
                            EqBandConfig("presence", "Presence", BiquadFilterType.PEAKING, 3200f, 1.5f, 1.1f, true),
                            EqBandConfig("air", "Air", BiquadFilterType.HIGH_SHELF, 10000f, 0.8f, 0.707f, true)
                        )
                    ),
                    compressor = CompressorConfig(enabled = true, thresholdDb = -17f, ratio = 2.5f, attackMs = 14f, releaseMs = 140f, kneeDb = 7f, makeupGainDb = 1.4f),
                    deEsser = DeEsserConfig(enabled = true, frequencyHz = 6000f, bandwidthHz = 2200f, thresholdDb = -25f, reductionDb = 4.5f),
                    reverb = ReverbConfig(enabled = false),
                    echo = EchoConfig(enabled = false),
                    limiter = LimiterConfig(enabled = true, ceilingDb = -1.0f),
                    normalization = NormalizationConfig(enabled = false, targetRmsDb = -18.5f, peakCeilingDb = -1.0f)
                )
            ),
            VoiceEnhancementPreset(
                id = "soft_recitation",
                titleKey = "dsp_preset_soft_recitation",
                descriptionKey = "dsp_preset_soft_recitation_desc",
                settings = AudioDspSettings(
                    presetId = "soft_recitation",
                    noiseReduction = NoiseReductionConfig(enabled = true, mode = NoiseReductionMode.CONSERVATIVE_ADAPTIVE, amount = 0.28f, profilePreset = "conservative"),
                    noiseGate = NoiseGateConfig(enabled = true, thresholdDb = -52f, attackMs = 14f, holdMs = 140f, releaseMs = 260f, rangeDb = -24f, hysteresisDb = 4.5f),
                    parametricEq = ParametricEqConfig(
                        enabled = true,
                        bands = listOf(
                            EqBandConfig("hpf", "Low Cut", BiquadFilterType.HIGH_PASS, 75f, 0f, 0.707f, true),
                            EqBandConfig("low_shelf", "Low Body", BiquadFilterType.LOW_SHELF, 140f, 1.5f, 0.707f, true),
                            EqBandConfig("mud_cut", "Low-Mid", BiquadFilterType.PEAKING, 280f, -1.0f, 1.1f, true),
                            EqBandConfig("mid", "Mid", BiquadFilterType.PEAKING, 1200f, 0.5f, 1.0f, true),
                            EqBandConfig("presence", "Presence", BiquadFilterType.PEAKING, 3400f, 1.2f, 1.0f, true),
                            EqBandConfig("air", "Air", BiquadFilterType.HIGH_SHELF, 10500f, 1.2f, 0.707f, true)
                        )
                    ),
                    compressor = CompressorConfig(enabled = true, thresholdDb = -19f, ratio = 2.2f, attackMs = 18f, releaseMs = 160f, kneeDb = 8f, makeupGainDb = 1.2f),
                    deEsser = DeEsserConfig(enabled = false),
                    reverb = ReverbConfig(enabled = true, presetId = "small_room", roomSize = 0.34f, decay = 0.30f, damping = 0.48f, wetMix = 0.16f),
                    echo = EchoConfig(enabled = false),
                    limiter = LimiterConfig(enabled = true, ceilingDb = -1.0f),
                    normalization = NormalizationConfig(enabled = false, targetRmsDb = -19.0f, peakCeilingDb = -1.0f)
                )
            )
        )

        fun getById(id: String): VoiceEnhancementPreset {
            return getBuiltInPresets().firstOrNull { it.id.equals(id, ignoreCase = true) } ?: getBuiltInPresets().first()
        }
    }
}
