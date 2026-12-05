package com.alaminitbd.onecreatorsoft.audio.model

data class AudioClip(
    val id: String,
    val mediaAssetId: String,
    val localUri: String,
    val displayName: String,
    val trackIndex: Int = 0,
    val timelineStartMs: Long = 0L,
    val clipStartMs: Long = 0L,
    val clipEndMs: Long = 5000L,
    val durationMs: Long = 5000L,
    val volume: Float = 1.0f,
    val pan: Float = 0.0f, // -1.0f (Full Left) to +1.0f (Full Right)
    val fadeInMs: Long = 0L,
    val fadeOutMs: Long = 0L,
    val speed: Float = 1.0f,
    val isMuted: Boolean = false,
    val waveformAmplitudes: List<Float> = emptyList()
)

data class AudioTrack(
    val index: Int,
    val name: String,
    val trackType: String = "vocal", // "vocal", "instrument", "bgm", "sfx"
    val volume: Float = 1.0f,
    val pan: Float = 0.0f,
    val isMuted: Boolean = false,
    val isSolo: Boolean = false,
    val clips: List<AudioClip> = emptyList()
)

data class AudioEffectConfig(
    val equalizerBands: Map<Int, Float> = mapOf(
        60 to 0f,
        230 to 0f,
        910 to 0f,
        3600 to 0f,
        14000 to 0f
    ),
    val bassBoostStrength: Int = 0, // 0 to 1000
    val reverbPreset: String = "none", // "none", "small_room", "large_room", "echo", "studio"
    val compressorEnabled: Boolean = false,
    val thresholdDb: Float = -12f,
    val ratio: Float = 4f
)

data class AudioRecordingConfig(
    val sampleRate: Int = 44100,
    val channelCount: Int = 2, // 1 for Mono, 2 for Stereo
    val format: String = "WAV_PCM", // "WAV_PCM", "AAC"
    val bitDepth: Int = 16
)

enum class RecordingState {
    IDLE,
    RECORDING,
    PAUSED,
    FINALIZING
}

enum class AudioExportFormat(val extension: String, val mimeType: String, val label: String) {
    WAV_PCM(".wav", "audio/wav", "WAV (Lossless 16-bit PCM)"),
    AAC_M4A(".m4a", "audio/mp4", "AAC / M4A (192 kbps)")
}

data class AudioExportConfig(
    val format: AudioExportFormat = AudioExportFormat.WAV_PCM,
    val sampleRate: Int = 44100,
    val channels: Int = 2,
    val bitrateKbps: Int = 192,
    val customFileName: String = ""
)

enum class AudioPresetType(val id: String) {
    GOJOL("gojol"),
    MUSIC_KARAOKE("music_karaoke"),
    PODCAST("podcast"),
    AUDIO_STORY("audio_story"),
    POETRY_RECITATION("poetry_recitation")
}

data class AudioRecordingPreset(
    val type: AudioPresetType,
    val titleKey: String,
    val descriptionKey: String,
    val badgeLabel: String,
    val vocalVolume: Float = 1.0f,
    val bgmVolume: Float = 0.6f,
    val compressorEnabled: Boolean = false,
    val thresholdDb: Float = -12f,
    val ratio: Float = 4f,
    val reverbPreset: String = "none",
    val bassBoostStrength: Int = 0,
    val monitoringEnabled: Boolean = false,
    val inputGainFactor: Float = 1.0f,
    val hasBackingTrack: Boolean = false,
    val scriptAccessEnabled: Boolean = false,
    val defaultSampleRate: Int = 44100,
    val defaultChannelCount: Int = 2
) {
    companion object {
        fun getAllPresets(): List<AudioRecordingPreset> = listOf(
            AudioRecordingPreset(
                type = AudioPresetType.GOJOL,
                titleKey = "preset_gojol_title",
                descriptionKey = "preset_gojol_desc",
                badgeLabel = "VOCAL + NASHEED",
                vocalVolume = 1.0f,
                bgmVolume = 0.5f,
                compressorEnabled = false,
                reverbPreset = "studio",
                bassBoostStrength = 200,
                monitoringEnabled = true,
                inputGainFactor = 1.0f,
                hasBackingTrack = true,
                scriptAccessEnabled = true
            ),
            AudioRecordingPreset(
                type = AudioPresetType.MUSIC_KARAOKE,
                titleKey = "preset_karaoke_title",
                descriptionKey = "preset_karaoke_desc",
                badgeLabel = "VOCAL + KARAOKE",
                vocalVolume = 1.0f,
                bgmVolume = 0.75f,
                compressorEnabled = false,
                reverbPreset = "small_room",
                bassBoostStrength = 0,
                monitoringEnabled = true,
                inputGainFactor = 1.0f,
                hasBackingTrack = true,
                scriptAccessEnabled = false
            ),
            AudioRecordingPreset(
                type = AudioPresetType.PODCAST,
                titleKey = "preset_podcast_title",
                descriptionKey = "preset_podcast_desc",
                badgeLabel = "SPEECH COMPRESSOR",
                vocalVolume = 1.0f,
                bgmVolume = 0.25f,
                compressorEnabled = true,
                thresholdDb = -14f,
                ratio = 4.0f,
                reverbPreset = "none",
                bassBoostStrength = 150,
                monitoringEnabled = false,
                inputGainFactor = 1.15f,
                hasBackingTrack = false,
                scriptAccessEnabled = true
            ),
            AudioRecordingPreset(
                type = AudioPresetType.AUDIO_STORY,
                titleKey = "preset_story_title",
                descriptionKey = "preset_story_desc",
                badgeLabel = "STORY NARRATIVE",
                vocalVolume = 1.0f,
                bgmVolume = 0.35f,
                compressorEnabled = true,
                thresholdDb = -16f,
                ratio = 3.0f,
                reverbPreset = "none",
                bassBoostStrength = 0,
                monitoringEnabled = false,
                inputGainFactor = 1.0f,
                hasBackingTrack = false,
                scriptAccessEnabled = true
            ),
            AudioRecordingPreset(
                type = AudioPresetType.POETRY_RECITATION,
                titleKey = "preset_poetry_title",
                descriptionKey = "preset_poetry_desc",
                badgeLabel = "POETRY REVERB",
                vocalVolume = 1.0f,
                bgmVolume = 0.4f,
                compressorEnabled = false,
                reverbPreset = "large_room",
                bassBoostStrength = 300,
                monitoringEnabled = true,
                inputGainFactor = 1.05f,
                hasBackingTrack = true,
                scriptAccessEnabled = true
            )
        )

        fun getPreset(type: AudioPresetType): AudioRecordingPreset {
            return getAllPresets().firstOrNull { it.type == type } ?: getAllPresets().first()
        }

        fun getPresetById(id: String): AudioRecordingPreset {
            return getAllPresets().firstOrNull { it.type.id.equals(id, ignoreCase = true) } ?: getAllPresets().first()
        }
    }
}
