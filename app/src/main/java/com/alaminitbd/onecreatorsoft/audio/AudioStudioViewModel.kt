package com.alaminitbd.onecreatorsoft.audio

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.alaminitbd.onecreatorsoft.audio.model.*
import com.alaminitbd.onecreatorsoft.data.AppDatabase
import com.alaminitbd.onecreatorsoft.data.MediaAssetEntity
import android.media.MediaPlayer
import com.alaminitbd.onecreatorsoft.audio.dsp.AudioDspSettings
import com.alaminitbd.onecreatorsoft.audio.dsp.AudioProcessingRepository
import com.alaminitbd.onecreatorsoft.audio.dsp.VoiceEnhancementPreset
import com.alaminitbd.onecreatorsoft.data.AudioProcessingRecordEntity
import com.alaminitbd.onecreatorsoft.data.CustomDspPresetEntity
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

class AudioStudioViewModel(
    private val context: Context,
    private val projectId: String,
    private val database: AppDatabase
) : ViewModel() {

    private val repository = AudioStudioRepository(context, database)
    val processingRepository = AudioProcessingRepository(context, database)
    private val recordingEngine = AudioRecordingEngine(context)
    private val playbackEngine = AudioPlaybackEngine(context)
    private val renderEngine = AudioRenderEngine(context)
    private val hardwareRepository = com.alaminitbd.onecreatorsoft.audio.hardware.AudioHardwareRepository.getInstance(context)
    val deviceManager = hardwareRepository.deviceManager

    private val dspCancelFlag = AtomicBoolean(false)
    private var dspJob: Job? = null
    private var abMediaPlayer: MediaPlayer? = null

    private val _state = MutableStateFlow(AudioStudioState(projectId = projectId, projectName = "Loading..."))
    val state: StateFlow<AudioStudioState> = _state.asStateFlow()

    val projectAudioAssets = repository.getProjectAudioAssets(projectId)
    val dspHistory = processingRepository.observeProcessingHistory(projectId)
    val customDspPresets = processingRepository.observeCustomPresets()

    init {
        loadProjectData()
        observeAudioHardware()
    }

    private fun observeAudioHardware() {
        viewModelScope.launch {
            deviceManager.availableInputDevices.collect { devices ->
                _state.update { it.copy(availableInputDevices = devices) }
            }
        }
        viewModelScope.launch {
            deviceManager.selectedDevice.collect { dev ->
                val resolved = com.alaminitbd.onecreatorsoft.audio.hardware.AudioInputRouter.resolveRecordingFormat(
                    device = dev,
                    preferredChannels = _state.value.activePreset?.defaultChannelCount ?: 1,
                    prefer48kHz = true
                )
                _state.update {
                    it.copy(
                        selectedInputDevice = dev,
                        activeInputRouteDescription = dev?.name ?: "Built-in Phone Microphone",
                        activeSampleRate = resolved.sampleRate,
                        activeChannelCount = resolved.channelCount
                    )
                }
            }
        }
        viewModelScope.launch {
            deviceManager.routeStatus.collect { status ->
                _state.update { it.copy(inputRouteStatus = status) }
            }
        }
        viewModelScope.launch {
            deviceManager.isExternalMicConnected.collect { ext ->
                _state.update { it.copy(isExternalMicConnected = ext) }
            }
        }
        viewModelScope.launch {
            deviceManager.disconnectWarning.collect { warning ->
                _state.update { it.copy(disconnectWarning = warning) }
            }
        }
    }

    private fun loadProjectData() {
        viewModelScope.launch {
            val project = database.projectDao().getProjectById(projectId)
            val loadedTracks = repository.loadTimeline(projectId)
            val totalDur = computeTotalDuration(loadedTracks)

            _state.update {
                it.copy(
                    projectName = project?.name ?: "AR Audio Project",
                    tracks = loadedTracks,
                    totalDurationMs = totalDur
                )
            }
        }
    }

    // --- PRESET OPERATIONS ---

    fun applyPreset(preset: AudioRecordingPreset) {
        val mappedDspPresetId = when (preset.type) {
            AudioPresetType.PODCAST -> "podcast_fm"
            AudioPresetType.GOJOL -> "gojol_nasheed"
            AudioPresetType.AUDIO_STORY -> "audio_story"
            AudioPresetType.POETRY_RECITATION -> "soft_recitation"
            AudioPresetType.MUSIC_KARAOKE -> "natural_voice"
        }
        val voicePreset = VoiceEnhancementPreset.getById(mappedDspPresetId)
        _state.update {
            it.copy(
                activePreset = preset,
                effectsConfig = it.effectsConfig.copy(
                    compressorEnabled = preset.compressorEnabled,
                    thresholdDb = preset.thresholdDb,
                    ratio = preset.ratio,
                    reverbPreset = preset.reverbPreset,
                    bassBoostStrength = preset.bassBoostStrength
                ),
                dspSettings = voicePreset.settings,
                tracks = it.tracks.map { track ->
                    when (track.trackType) {
                        "vocal" -> track.copy(volume = preset.vocalVolume)
                        "bgm" -> track.copy(volume = preset.bgmVolume)
                        else -> track
                    }
                }
            )
        }
    }

    // --- RECORDING OPERATIONS ---

    fun startRecording(config: AudioRecordingConfig? = null) {
        if (!com.alaminitbd.onecreatorsoft.auth.AuthGateManager.isAuthenticated()) {
            _state.update { it.copy(errorMessage = "Authentication required to record audio.") }
            return
        }
        val selectedDev = _state.value.selectedInputDevice ?: deviceManager.selectedDevice.value
        val desiredChannels = config?.channelCount ?: _state.value.activePreset?.defaultChannelCount ?: 1
        val resolvedFormat = com.alaminitbd.onecreatorsoft.audio.hardware.AudioInputRouter.resolveRecordingFormat(
            device = selectedDev,
            preferredChannels = desiredChannels,
            prefer48kHz = true
        )
        val effectiveConfig = config ?: AudioRecordingConfig(
            sampleRate = resolvedFormat.sampleRate,
            channelCount = resolvedFormat.channelCount,
            format = "WAV_PCM",
            bitDepth = 16
        )

        val waveformList = mutableListOf<Float>()

        recordingEngine.startRecording(
            projectId = projectId,
            config = effectiveConfig,
            preferredDevice = selectedDev?.rawAudioDeviceInfo,
            preferredDeviceInfo = selectedDev,
            onTick = { durMs, peakAmp ->
                waveformList.add(peakAmp)
                val trimmedWaveform = if (waveformList.size > 80) waveformList.takeLast(80) else waveformList
                _state.update {
                    it.copy(
                        recordingState = RecordingState.RECORDING,
                        recordingDurationMs = durMs,
                        inputPeakAmplitude = peakAmp,
                        liveWaveformSamples = trimmedWaveform
                    )
                }
            },
            onTelemetryTick = { _, _, rmsAmp, isClipping, isSilent ->
                val rmsDb = com.alaminitbd.onecreatorsoft.audio.hardware.MicrophoneSignalCalculator.amplitudeToDb(rmsAmp)
                _state.update {
                    it.copy(
                        inputRmsAmplitude = rmsAmp,
                        inputRmsDb = rmsDb,
                        isInputClipping = isClipping,
                        isInputSilent = isSilent
                    )
                }
            },
            onRouteVerified = { routeResult ->
                deviceManager.updateRouteVerification(routeResult)
                _state.update {
                    it.copy(
                        inputRouteStatus = routeResult.routeStatus,
                        activeInputRouteDescription = routeResult.routedDeviceName ?: selectedDev?.name ?: it.activeInputRouteDescription,
                        activeSampleRate = effectiveConfig.sampleRate,
                        activeChannelCount = effectiveConfig.channelCount
                    )
                }
            },
            onDisconnectDetected = { lostName ->
                deviceManager.notifyDisconnectDuringCapture(lostName)
                stopRecording(recordingEngine.getActiveConfig())
            },
            onError = { errMsg ->
                _state.update {
                    it.copy(
                        recordingState = RecordingState.IDLE,
                        errorMessage = errMsg,
                        inputPeakAmplitude = 0f,
                        inputRmsAmplitude = 0f,
                        isInputClipping = false
                    )
                }
            }
        )
        _state.update {
            it.copy(
                recordingState = RecordingState.RECORDING,
                activeSampleRate = effectiveConfig.sampleRate,
                activeChannelCount = effectiveConfig.channelCount,
                errorMessage = ""
            )
        }
    }

    fun selectInputDevice(device: com.alaminitbd.onecreatorsoft.audio.hardware.MicrophoneDeviceInfo?) {
        deviceManager.selectDevice(device)
    }

    fun dismissDisconnectWarning() {
        deviceManager.dismissDisconnectWarning()
    }

    fun pauseRecording() {
        recordingEngine.pauseRecording()
        _state.update { it.copy(recordingState = RecordingState.PAUSED) }
    }

    fun resumeRecording() {
        recordingEngine.resumeRecording()
        _state.update { it.copy(recordingState = RecordingState.RECORDING) }
    }

    fun stopRecording(config: AudioRecordingConfig? = null) {
        viewModelScope.launch {
            _state.update { it.copy(recordingState = RecordingState.FINALIZING) }
            val recordedFile = recordingEngine.stopRecording(config ?: recordingEngine.getActiveConfig())
            if (recordedFile != null && recordedFile.exists() && recordedFile.length() > 44) {
                val durMs = _state.value.recordingDurationMs.coerceAtLeast(1000L)
                val asset = repository.registerRecording(projectId, recordedFile, durMs)
                addClipToTrackInternal(_state.value.selectedTrackIndex, asset, _state.value.currentPositionMs)
                _state.update {
                    it.copy(
                        recordingState = RecordingState.IDLE,
                        recordingDurationMs = 0L,
                        inputPeakAmplitude = 0f,
                        inputRmsAmplitude = 0f,
                        isInputClipping = false,
                        isInputSilent = false,
                        liveWaveformSamples = emptyList()
                    )
                }
            } else {
                _state.update {
                    it.copy(
                        recordingState = RecordingState.IDLE,
                        recordingDurationMs = 0L,
                        inputPeakAmplitude = 0f,
                        inputRmsAmplitude = 0f,
                        isInputClipping = false,
                        isInputSilent = false,
                        liveWaveformSamples = emptyList(),
                        errorMessage = "Recording output could not be finalized"
                    )
                }
            }
        }
    }

    fun cancelRecording() {
        recordingEngine.cancelRecording()
        _state.update {
            it.copy(
                recordingState = RecordingState.IDLE,
                recordingDurationMs = 0L,
                inputPeakAmplitude = 0f,
                liveWaveformSamples = emptyList()
            )
        }
    }

    // --- TIMELINE PLAYBACK ---

    fun togglePlayPause() {
        if (_state.value.isPlaying) {
            playbackEngine.pausePlayback()
            _state.update { it.copy(isPlaying = false) }
        } else {
            if (_state.value.totalDurationMs == 0L) return
            _state.update { it.copy(isPlaying = true) }
            playbackEngine.playTimeline(
                tracks = _state.value.tracks,
                startPositionMs = _state.value.currentPositionMs,
                totalDurationMs = _state.value.totalDurationMs,
                onPositionUpdate = { posMs ->
                    _state.update { it.copy(currentPositionMs = posMs) }
                },
                onPlaybackCompleted = {
                    _state.update { it.copy(isPlaying = false, currentPositionMs = 0L) }
                }
            )
        }
    }

    fun seekTo(positionMs: Long) {
        val clamped = positionMs.coerceIn(0L, _state.value.totalDurationMs)
        _state.update { it.copy(currentPositionMs = clamped) }
        if (_state.value.isPlaying) {
            togglePlayPause() // Pause and restart at new seek
            togglePlayPause()
        }
    }

    // --- TRACK OPERATIONS ---

    fun selectTrack(index: Int) {
        _state.update { it.copy(selectedTrackIndex = index) }
    }

    fun selectClip(clipId: String?) {
        _state.update { it.copy(selectedClipId = clipId) }
    }

    fun selectTool(tool: String) {
        _state.update { it.copy(selectedTool = tool) }
    }

    fun toggleTrackMute(trackIndex: Int) {
        val updated = _state.value.tracks.map {
            if (it.index == trackIndex) it.copy(isMuted = !it.isMuted) else it
        }
        pushUndoAndSave(updated)
    }

    fun toggleTrackSolo(trackIndex: Int) {
        val updated = _state.value.tracks.map {
            if (it.index == trackIndex) it.copy(isSolo = !it.isSolo) else it
        }
        pushUndoAndSave(updated)
    }

    fun setTrackVolume(trackIndex: Int, volume: Float) {
        val updated = _state.value.tracks.map {
            if (it.index == trackIndex) it.copy(volume = volume) else it
        }
        pushUndoAndSave(updated)
    }

    fun setTrackPan(trackIndex: Int, pan: Float) {
        val updated = _state.value.tracks.map {
            if (it.index == trackIndex) it.copy(pan = pan) else it
        }
        pushUndoAndSave(updated)
    }

    // --- CLIP OPERATIONS ---

    fun addClipToTrack(trackIndex: Int, asset: MediaAssetEntity, timelineStartMs: Long? = null) {
        viewModelScope.launch {
            addClipToTrackInternal(trackIndex, asset, timelineStartMs ?: _state.value.currentPositionMs)
        }
    }

    private suspend fun addClipToTrackInternal(trackIndex: Int, asset: MediaAssetEntity, startMs: Long) {
        val duration = if (asset.duration > 0) asset.duration else 5000L
        val waveform = AudioWaveformExtractor.extractWaveform(context, asset.localUri)

        val newClip = AudioClip(
            id = UUID.randomUUID().toString(),
            mediaAssetId = asset.id,
            localUri = asset.localUri,
            displayName = asset.displayName,
            trackIndex = trackIndex,
            timelineStartMs = startMs,
            clipStartMs = 0L,
            clipEndMs = duration,
            durationMs = duration,
            waveformAmplitudes = waveform
        )

        val updatedTracks = _state.value.tracks.map { track ->
            if (track.index == trackIndex) {
                track.copy(clips = track.clips + newClip)
            } else track
        }
        pushUndoAndSave(updatedTracks)
    }

    fun removeClip(clipId: String) {
        val updatedTracks = _state.value.tracks.map { track ->
            track.copy(clips = track.clips.filter { it.id != clipId })
        }
        pushUndoAndSave(updatedTracks)
    }

    fun duplicateClip(clipId: String) {
        val clip = _state.value.tracks.flatMap { it.clips }.find { it.id == clipId } ?: return
        val duplicated = clip.copy(
            id = UUID.randomUUID().toString(),
            timelineStartMs = clip.timelineStartMs + clip.durationMs + 200L
        )
        val updatedTracks = _state.value.tracks.map { track ->
            if (track.index == clip.trackIndex) {
                track.copy(clips = track.clips + duplicated)
            } else track
        }
        pushUndoAndSave(updatedTracks)
    }

    fun trimClip(clipId: String, newStartMs: Long, newEndMs: Long) {
        val currentDuration = (newEndMs - newStartMs).coerceAtLeast(500L)
        val updatedTracks = _state.value.tracks.map { track ->
            track.copy(clips = track.clips.map { clip ->
                if (clip.id == clipId) {
                    clip.copy(clipStartMs = newStartMs, clipEndMs = newEndMs, durationMs = currentDuration)
                } else clip
            })
        }
        pushUndoAndSave(updatedTracks)
    }

    fun splitClip(clipId: String, splitTimelineMs: Long) {
        val clip = _state.value.tracks.flatMap { it.clips }.find { it.id == clipId } ?: return
        val relPos = splitTimelineMs - clip.timelineStartMs
        if (relPos <= 500L || relPos >= clip.durationMs - 500L) return

        val part1 = clip.copy(
            id = UUID.randomUUID().toString(),
            clipEndMs = clip.clipStartMs + relPos,
            durationMs = relPos
        )
        val part2 = clip.copy(
            id = UUID.randomUUID().toString(),
            timelineStartMs = clip.timelineStartMs + relPos,
            clipStartMs = clip.clipStartMs + relPos,
            durationMs = clip.durationMs - relPos
        )

        val updatedTracks = _state.value.tracks.map { track ->
            if (track.index == clip.trackIndex) {
                val newClips = track.clips.toMutableList()
                val idx = newClips.indexOfFirst { it.id == clipId }
                if (idx != -1) {
                    newClips.removeAt(idx)
                    newClips.add(idx, part2)
                    newClips.add(idx, part1)
                }
                track.copy(clips = newClips)
            } else track
        }
        pushUndoAndSave(updatedTracks)
    }

    fun updateClipVolume(clipId: String, volume: Float) {
        val updatedTracks = _state.value.tracks.map { track ->
            track.copy(clips = track.clips.map { if (it.id == clipId) it.copy(volume = volume) else it })
        }
        pushUndoAndSave(updatedTracks)
    }

    fun updateClipFade(clipId: String, fadeInMs: Long, fadeOutMs: Long) {
        val updatedTracks = _state.value.tracks.map { track ->
            track.copy(clips = track.clips.map { if (it.id == clipId) it.copy(fadeInMs = fadeInMs, fadeOutMs = fadeOutMs) else it })
        }
        pushUndoAndSave(updatedTracks)
    }

    fun updateClipSpeed(clipId: String, speed: Float) {
        val updatedTracks = _state.value.tracks.map { track ->
            track.copy(clips = track.clips.map {
                if (it.id == clipId) {
                    val adjustedDur = (it.durationMs / speed).toLong()
                    it.copy(speed = speed, durationMs = adjustedDur)
                } else it
            })
        }
        pushUndoAndSave(updatedTracks)
    }

    fun moveClip(clipId: String, newTimelineStartMs: Long) {
        val updatedTracks = _state.value.tracks.map { track ->
            track.copy(clips = track.clips.map {
                if (it.id == clipId) it.copy(timelineStartMs = newTimelineStartMs.coerceAtLeast(0L)) else it
            })
        }
        pushUndoAndSave(updatedTracks)
    }

    // --- EFFECTS & PHASE 04.6 DSP ---

    fun updateBassBoost(strength: Int) {
        val clamped = strength.coerceIn(0, 1000)
        val gainDb = (clamped / 1000f) * 6.0f
        _state.update { current ->
            val updatedBands = current.dspSettings.parametricEq.bands.map { band ->
                if (band.id == "low_shelf") band.copy(gainDb = gainDb) else band
            }
            current.copy(
                effectsConfig = current.effectsConfig.copy(bassBoostStrength = clamped),
                dspSettings = current.dspSettings.copy(
                    parametricEq = current.dspSettings.parametricEq.copy(
                        enabled = clamped > 0 || current.dspSettings.parametricEq.enabled,
                        bands = updatedBands
                    )
                )
            )
        }
    }

    fun updateReverbPreset(preset: String) {
        val lower = preset.lowercase()
        val updatedReverb = when (lower) {
            "small_room" -> com.alaminitbd.onecreatorsoft.audio.dsp.ReverbConfig(enabled = true, presetId = "small_room", roomSize = 0.28f, decay = 0.28f, damping = 0.50f, wetMix = 0.18f)
            "studio" -> com.alaminitbd.onecreatorsoft.audio.dsp.ReverbConfig(enabled = true, presetId = "studio", roomSize = 0.42f, decay = 0.35f, damping = 0.42f, wetMix = 0.22f)
            "large_room" -> com.alaminitbd.onecreatorsoft.audio.dsp.ReverbConfig(enabled = true, presetId = "large_room", roomSize = 0.72f, decay = 0.52f, damping = 0.35f, wetMix = 0.28f)
            else -> com.alaminitbd.onecreatorsoft.audio.dsp.ReverbConfig(enabled = false, presetId = "none")
        }
        val isEcho = lower == "echo"
        _state.update { current ->
            current.copy(
                effectsConfig = current.effectsConfig.copy(reverbPreset = preset),
                dspSettings = current.dspSettings.copy(
                    reverb = updatedReverb,
                    echo = if (isEcho) current.dspSettings.echo.copy(enabled = true) else current.dspSettings.echo
                )
            )
        }
    }

    fun toggleCompressor(enabled: Boolean) {
        _state.update { current ->
            current.copy(
                effectsConfig = current.effectsConfig.copy(compressorEnabled = enabled),
                dspSettings = current.dspSettings.copy(
                    compressor = current.dspSettings.compressor.copy(enabled = enabled)
                )
            )
        }
    }

    fun updateDspSettings(settings: AudioDspSettings) {
        _state.update { current ->
            val lowShelfDb = settings.parametricEq.bands.firstOrNull { it.id == "low_shelf" }?.gainDb ?: 0f
            val mappedBass = ((lowShelfDb / 6.0f).coerceIn(0f, 1f) * 1000f).toInt()
            val mappedReverb = when {
                settings.echo.enabled && !settings.reverb.enabled -> "echo"
                settings.reverb.enabled -> settings.reverb.presetId
                else -> "none"
            }
            current.copy(
                dspSettings = settings,
                dspErrorMessage = "",
                effectsConfig = current.effectsConfig.copy(
                    compressorEnabled = settings.compressor.enabled,
                    thresholdDb = settings.compressor.thresholdDb,
                    ratio = settings.compressor.ratio,
                    reverbPreset = mappedReverb,
                    bassBoostStrength = mappedBass
                )
            )
        }
    }

    fun applyVoiceEnhancementPreset(preset: VoiceEnhancementPreset) {
        val currentProfile = _state.value.dspSettings.noiseReduction
        val mergedNr = if (currentProfile.noiseProfileMagnitude.isNotEmpty() && preset.settings.noiseReduction.enabled) {
            preset.settings.noiseReduction.copy(
                mode = currentProfile.mode,
                noiseProfileMagnitude = currentProfile.noiseProfileMagnitude,
                profileFftSize = currentProfile.profileFftSize,
                profileSampleRate = currentProfile.profileSampleRate,
                profileDurationMs = currentProfile.profileDurationMs,
                profileStartMs = currentProfile.profileStartMs,
                profileRmsDb = currentProfile.profileRmsDb
            )
        } else {
            preset.settings.noiseReduction
        }
        updateDspSettings(preset.settings.copy(noiseReduction = mergedNr))
    }

    fun applyCustomDspPreset(entity: CustomDspPresetEntity) {
        val decoded = processingRepository.decodeSettings(entity.settingsJson) ?: return
        updateDspSettings(decoded)
    }

    fun saveCustomDspPreset(name: String) {
        viewModelScope.launch {
            processingRepository.saveCustomPreset(name, _state.value.dspSettings)
        }
    }

    fun deleteCustomDspPreset(id: String) {
        viewModelScope.launch {
            processingRepository.deleteCustomPreset(id)
        }
    }

    fun toggleBypassAllDsp(bypass: Boolean) {
        updateDspSettings(_state.value.dspSettings.copy(globalBypass = bypass))
    }

    fun resetDspSettings() {
        val natural = VoiceEnhancementPreset.getById("natural_voice").settings
        updateDspSettings(natural)
    }

    fun selectDspTargetAsset(asset: MediaAssetEntity) {
        viewModelScope.launch {
            val orig = processingRepository.resolveOriginalAsset(asset.id) ?: asset
            val analysis = processingRepository.analyzeAssetWav(
                projectId = projectId,
                asset = orig,
                targetRmsDb = _state.value.dspSettings.normalization.targetRmsDb,
                peakCeilingDb = _state.value.dspSettings.normalization.peakCeilingDb
            )
            _state.update {
                it.copy(
                    dspTargetAssetId = asset.id,
                    dspOriginalAssetId = orig.id,
                    dspOriginalFileUri = orig.localUri,
                    dspBeforeAnalysis = analysis,
                    dspErrorMessage = ""
                )
            }
        }
    }

    fun analyzeTargetAsset(assets: List<MediaAssetEntity>) {
        viewModelScope.launch {
            val target = resolveTargetAsset(assets)
            if (target == null) {
                _state.update { it.copy(dspErrorMessage = "No audio recording found in project to analyze.") }
                return@launch
            }
            selectDspTargetAsset(target)
        }
    }

    fun captureNoiseProfileFromTarget(assets: List<MediaAssetEntity>, startMs: Long = 0L, durationMs: Long = 1000L) {
        viewModelScope.launch {
            val target = resolveTargetAsset(assets)
            if (target == null) {
                _state.update { it.copy(dspErrorMessage = "Record or import audio first before capturing a noise profile.") }
                return@launch
            }
            val captured = processingRepository.captureNoiseProfile(projectId, target, startMs, durationMs)
            if (captured != null) {
                val updatedSettings = _state.value.dspSettings.copy(
                    noiseReduction = _state.value.dspSettings.noiseReduction.copy(
                        enabled = true,
                        mode = captured.mode,
                        noiseProfileMagnitude = captured.noiseProfileMagnitude,
                        profileFftSize = captured.profileFftSize,
                        profileSampleRate = captured.profileSampleRate,
                        profileDurationMs = captured.profileDurationMs,
                        profileStartMs = captured.profileStartMs,
                        profileRmsDb = captured.profileRmsDb
                    )
                )
                updateDspSettings(updatedSettings)
            } else {
                _state.update {
                    it.copy(dspErrorMessage = "Could not capture noise profile from WAV region; using conservative adaptive mode.")
                }
            }
        }
    }

    fun processAudioNonDestructively(assets: List<MediaAssetEntity>) {
        if (_state.value.isDspProcessing) return
        val target = resolveTargetAsset(assets)
        if (target == null) {
            _state.update { it.copy(dspErrorMessage = "Select or record an audio clip before processing.") }
            return
        }

        dspCancelFlag.set(false)
        stopAbPlayback()

        dspJob = viewModelScope.launch {
            _state.update {
                it.copy(
                    isDspProcessing = true,
                    dspProgress = 0.01f,
                    dspStatusMessage = "Preparing non-destructive DSP job...",
                    dspErrorMessage = ""
                )
            }

            val outcome = processingRepository.processAssetNonDestructively(
                projectId = projectId,
                selectedAsset = target,
                settings = _state.value.dspSettings,
                cancelFlag = dspCancelFlag
            ) { progress, message ->
                _state.update {
                    it.copy(dspProgress = progress, dspStatusMessage = message)
                }
            }

            if (outcome != null) {
                _state.update {
                    it.copy(
                        isDspProcessing = false,
                        dspProgress = 1.0f,
                        dspStatusMessage = "Saved processed copy: ${outcome.processedWavFile.name}",
                        dspOriginalAssetId = outcome.originalAsset.id,
                        dspOriginalFileUri = outcome.originalAsset.localUri,
                        dspProcessedAssetId = outcome.processedAsset.id,
                        dspProcessedFileUri = outcome.processedAsset.localUri,
                        dspBeforeAnalysis = outcome.metrics.beforeAnalysis,
                        dspAfterAnalysis = outcome.metrics.afterAnalysis,
                        dspMetrics = outcome.metrics,
                        abCompareMode = "processed",
                        dspErrorMessage = ""
                    )
                }
            } else {
                val cancelled = dspCancelFlag.get()
                _state.update {
                    it.copy(
                        isDspProcessing = false,
                        dspProgress = 0f,
                        dspStatusMessage = if (cancelled) "Processing cancelled" else "",
                        dspErrorMessage = if (cancelled) "" else "Failed to process audio file. Ensure WAV PCM format is valid."
                    )
                }
            }
        }
    }

    fun cancelDspProcessing() {
        dspCancelFlag.set(true)
        dspJob?.cancel()
        dspJob = null
        _state.update {
            it.copy(
                isDspProcessing = false,
                dspProgress = 0f,
                dspStatusMessage = "Processing cancelled"
            )
        }
    }

    fun setAbCompareMode(mode: String) {
        val wasPlaying = _state.value.isAbPlaying
        _state.update { it.copy(abCompareMode = mode) }
        if (wasPlaying) {
            playAbComparison(mode)
        }
    }

    fun toggleAbPlayback() {
        if (_state.value.isAbPlaying) {
            stopAbPlayback()
        } else {
            playAbComparison(_state.value.abCompareMode)
        }
    }

    fun playAbComparison(mode: String = _state.value.abCompareMode) {
        val uriString = if (mode == "processed") {
            _state.value.dspProcessedFileUri ?: _state.value.dspOriginalFileUri
        } else {
            _state.value.dspOriginalFileUri
        }
        if (uriString.isNullOrBlank()) {
            _state.update { it.copy(dspErrorMessage = "No audio file ready for playback preview.") }
            return
        }

        val currentPosMs = try {
            abMediaPlayer?.currentPosition ?: 0
        } catch (e: Exception) {
            0
        }

        stopAbPlayback()
        try {
            val uri = Uri.parse(uriString)
            val player = MediaPlayer().apply {
                if (uri.scheme == "file" || uri.scheme.isNullOrBlank()) {
                    setDataSource(uri.path ?: uriString)
                } else {
                    context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                        setDataSource(pfd.fileDescriptor)
                    }
                }
                setOnPreparedListener { mp ->
                    if (currentPosMs > 0 && currentPosMs < mp.duration - 200) {
                        mp.seekTo(currentPosMs)
                    }
                    mp.start()
                    _state.update { it.copy(isAbPlaying = true, abCompareMode = mode, dspErrorMessage = "") }
                }
                setOnCompletionListener {
                    _state.update { it.copy(isAbPlaying = false) }
                }
                prepareAsync()
            }
            abMediaPlayer = player
        } catch (e: Exception) {
            _state.update {
                it.copy(isAbPlaying = false, dspErrorMessage = "Preview playback error: ${e.message}")
            }
        }
    }

    fun stopAbPlayback() {
        try { abMediaPlayer?.stop() } catch (ignored: Exception) {}
        try { abMediaPlayer?.release() } catch (ignored: Exception) {}
        abMediaPlayer = null
        _state.update { it.copy(isAbPlaying = false) }
    }

    fun applyProcessedCopyToSelectedClip() {
        val processedId = _state.value.dspProcessedAssetId ?: return
        val processedUri = _state.value.dspProcessedFileUri ?: return
        val origId = _state.value.dspOriginalAssetId
        val selectedClipId = _state.value.selectedClipId
        var swapped = false
        val updatedTracks = _state.value.tracks.map { track ->
            track.copy(clips = track.clips.map { clip ->
                val matchesTarget = (selectedClipId != null && clip.id == selectedClipId) ||
                    (selectedClipId == null && origId != null && clip.mediaAssetId == origId)
                if (matchesTarget) {
                    swapped = true
                    val fileName = Uri.parse(processedUri).lastPathSegment ?: clip.displayName
                    clip.copy(mediaAssetId = processedId, localUri = processedUri, displayName = fileName)
                } else clip
            })
        }
        if (swapped) {
            pushUndoAndSave(updatedTracks)
        }
    }

    fun loadDspHistoryRecord(record: AudioProcessingRecordEntity) {
        val decodedSettings = processingRepository.decodeSettings(record.dspSettingsJson)
        val decodedMetrics = processingRepository.decodeMetrics(record.metricsJson)
        _state.update {
            it.copy(
                dspOriginalAssetId = record.sourceAssetId,
                dspOriginalFileUri = record.sourceFileUri,
                dspProcessedAssetId = record.processedAssetId,
                dspProcessedFileUri = record.processedFileUri,
                dspSettings = decodedSettings ?: it.dspSettings,
                dspBeforeAnalysis = decodedMetrics?.beforeAnalysis ?: it.dspBeforeAnalysis,
                dspAfterAnalysis = decodedMetrics?.afterAnalysis ?: it.dspAfterAnalysis,
                dspMetrics = decodedMetrics ?: it.dspMetrics,
                abCompareMode = "processed",
                dspStatusMessage = "Loaded processed version (${record.presetId})"
            )
        }
    }

    private fun resolveTargetAsset(assets: List<MediaAssetEntity>): MediaAssetEntity? {
        val selectedClip = _state.value.tracks.flatMap { it.clips }.find { it.id == _state.value.selectedClipId }
        if (selectedClip != null) {
            val found = assets.firstOrNull { it.id == selectedClip.mediaAssetId }
            if (found != null) return found
        }
        val explicitId = _state.value.dspTargetAssetId ?: _state.value.dspOriginalAssetId
        if (explicitId != null) {
            val found = assets.firstOrNull { it.id == explicitId }
            if (found != null) return found
        }
        val firstTimelineClipAssetId = _state.value.tracks.flatMap { it.clips }.firstOrNull()?.mediaAssetId
        if (firstTimelineClipAssetId != null) {
            val found = assets.firstOrNull { it.id == firstTimelineClipAssetId }
            if (found != null) return found
        }
        return assets.firstOrNull { !it.metadata.contains("processedFromAssetId") } ?: assets.firstOrNull()
    }

    // --- UNDO / REDO ---

    fun undo() {
        val undoStack = _state.value.undoStack
        if (undoStack.isEmpty()) return
        val prev = undoStack.last()
        val current = _state.value.tracks
        _state.update {
            it.copy(
                tracks = prev,
                undoStack = undoStack.dropLast(1),
                redoStack = listOf(current) + it.redoStack,
                totalDurationMs = computeTotalDuration(prev)
            )
        }
        viewModelScope.launch { repository.saveTimeline(projectId, prev) }
    }

    fun redo() {
        val redoStack = _state.value.redoStack
        if (redoStack.isEmpty()) return
        val next = redoStack.first()
        val current = _state.value.tracks
        _state.update {
            it.copy(
                tracks = next,
                redoStack = redoStack.drop(1),
                undoStack = it.undoStack + listOf(current),
                totalDurationMs = computeTotalDuration(next)
            )
        }
        viewModelScope.launch { repository.saveTimeline(projectId, next) }
    }

    private fun pushUndoAndSave(tracks: List<AudioTrack>) {
        val current = _state.value.tracks
        val totalDur = computeTotalDuration(tracks)
        _state.update {
            it.copy(
                tracks = tracks,
                totalDurationMs = totalDur,
                undoStack = it.undoStack + listOf(current),
                redoStack = emptyList()
            )
        }
        viewModelScope.launch { repository.saveTimeline(projectId, tracks) }
    }

    private fun computeTotalDuration(tracks: List<AudioTrack>): Long {
        val allClips = tracks.flatMap { it.clips }
        if (allClips.isEmpty()) return 0L
        return allClips.maxOfOrNull { it.timelineStartMs + it.durationMs } ?: 0L
    }

    // --- EXPORT ---

    fun exportAudio(config: AudioExportConfig, onComplete: (File?) -> Unit) {
        if (!com.alaminitbd.onecreatorsoft.auth.AuthGateManager.isAuthenticated()) {
            _state.update { it.copy(isExporting = false, errorMessage = "Authentication required to export audio.") }
            onComplete(null)
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isExporting = true, exportProgress = 0f, exportStatusMessage = "Starting audio mix render...") }
            val file = renderEngine.renderMix(
                projectId = projectId,
                tracks = _state.value.tracks,
                config = config,
                effectsConfig = _state.value.effectsConfig,
                dspSettings = _state.value.dspSettings
            ) { progress, msg ->
                _state.update { it.copy(exportProgress = progress, exportStatusMessage = msg) }
            }

            if (file != null && file.exists() && file.length() > 44) {
                val isWav = config.format == AudioExportFormat.WAV_PCM
                repository.registerExport(projectId, file, _state.value.totalDurationMs, isWav)
                _state.update { it.copy(isExporting = false, exportProgress = 1.0f, exportStatusMessage = "Export complete!") }
                onComplete(file)
            } else {
                _state.update { it.copy(isExporting = false, errorMessage = "Audio export rendering failed") }
                onComplete(null)
            }
        }
    }

    fun cancelExport() {
        renderEngine.cancelExport()
        _state.update { it.copy(isExporting = false, exportStatusMessage = "Export cancelled by user") }
    }

    fun importAudioFile(uri: Uri, fileName: String) {
        viewModelScope.launch {
            val asset = repository.importAudio(projectId, uri, fileName)
            addClipToTrackInternal(_state.value.selectedTrackIndex, asset, _state.value.currentPositionMs)
        }
    }

    fun release() {
        dspCancelFlag.set(true)
        dspJob?.cancel()
        stopAbPlayback()
        playbackEngine.release()
        recordingEngine.cancelRecording()
    }

    override fun onCleared() {
        super.onCleared()
        release()
    }
}
