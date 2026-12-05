package com.alaminitbd.onecreatorsoft.audio

import com.alaminitbd.onecreatorsoft.audio.model.AudioEffectConfig
import com.alaminitbd.onecreatorsoft.audio.model.AudioRecordingPreset
import com.alaminitbd.onecreatorsoft.audio.model.AudioTrack
import com.alaminitbd.onecreatorsoft.audio.model.RecordingState

data class AudioStudioState(
    val projectId: String,
    val projectName: String,
    val activePreset: AudioRecordingPreset? = null,
    val tracks: List<AudioTrack> = listOf(
        AudioTrack(index = 0, name = "Vocal Track 1", trackType = "vocal"),
        AudioTrack(index = 1, name = "Instrument / BGM", trackType = "bgm"),
        AudioTrack(index = 2, name = "SFX & Overdubs", trackType = "sfx")
    ),
    val selectedTrackIndex: Int = 0,
    val selectedClipId: String? = null,
    val currentPositionMs: Long = 0L,
    val totalDurationMs: Long = 0L,
    val isPlaying: Boolean = false,
    val recordingState: RecordingState = RecordingState.IDLE,
    val recordingDurationMs: Long = 0L,
    val inputPeakAmplitude: Float = 0f,
    val liveWaveformSamples: List<Float> = emptyList(),
    val selectedTool: String = "trim",
    val effectsConfig: AudioEffectConfig = AudioEffectConfig(),
    val masterVolume: Float = 1.0f,
    val zoomLevel: Float = 1.0f,
    val undoStack: List<List<AudioTrack>> = emptyList(),
    val redoStack: List<List<AudioTrack>> = emptyList(),
    val isExporting: Boolean = false,
    val exportProgress: Float = 0f,
    val exportStatusMessage: String = "",
    val errorMessage: String = "",
    val hasAudioPermission: Boolean = false,
    val availableInputDevices: List<com.alaminitbd.onecreatorsoft.audio.hardware.MicrophoneDeviceInfo> = emptyList(),
    val selectedInputDevice: com.alaminitbd.onecreatorsoft.audio.hardware.MicrophoneDeviceInfo? = null,
    val activeInputRouteDescription: String = "Built-in Phone Microphone",
    val inputRouteStatus: com.alaminitbd.onecreatorsoft.audio.hardware.InputRouteStatus = com.alaminitbd.onecreatorsoft.audio.hardware.InputRouteStatus.DEVICE_DETECTED,
    val activeSampleRate: Int = 48000,
    val activeChannelCount: Int = 1,
    val isExternalMicConnected: Boolean = false,
    val disconnectWarning: String? = null,
    val inputRmsAmplitude: Float = 0f,
    val inputRmsDb: Float = -96f,
    val isInputClipping: Boolean = false,
    val isInputSilent: Boolean = false,
    // Phase 04.6 Professional DSP & Voice Enhancement
    val dspSettings: com.alaminitbd.onecreatorsoft.audio.dsp.AudioDspSettings = com.alaminitbd.onecreatorsoft.audio.dsp.AudioDspSettings(),
    val isDspProcessing: Boolean = false,
    val dspProgress: Float = 0f,
    val dspStatusMessage: String = "",
    val dspTargetAssetId: String? = null,
    val dspOriginalAssetId: String? = null,
    val dspOriginalFileUri: String? = null,
    val dspProcessedFileUri: String? = null,
    val dspProcessedAssetId: String? = null,
    val dspBeforeAnalysis: com.alaminitbd.onecreatorsoft.audio.dsp.LoudnessAnalysisResult? = null,
    val dspAfterAnalysis: com.alaminitbd.onecreatorsoft.audio.dsp.LoudnessAnalysisResult? = null,
    val dspMetrics: com.alaminitbd.onecreatorsoft.audio.dsp.DspProcessingMetrics? = null,
    val abCompareMode: String = "original",
    val isAbPlaying: Boolean = false,
    val dspErrorMessage: String = ""
)
