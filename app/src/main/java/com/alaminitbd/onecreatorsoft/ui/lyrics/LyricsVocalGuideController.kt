package com.alaminitbd.onecreatorsoft.ui.lyrics

import android.content.Context
import android.media.MediaPlayer
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.alaminitbd.onecreatorsoft.audio.AudioRecordingEngine
import com.alaminitbd.onecreatorsoft.audio.model.AudioRecordingConfig
import com.alaminitbd.onecreatorsoft.audio.model.RecordingState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.util.Locale
import java.util.UUID

data class TtsPlaybackState(
    val isInitialized: Boolean = false,
    val isSpeaking: Boolean = false,
    val isPaused: Boolean = false,
    val speechRate: Float = 1.0f,
    val languageSupported: Boolean = true,
    val statusMessage: String? = null
)

data class PracticeRecordingState(
    val recordingState: RecordingState = RecordingState.IDLE,
    val durationMs: Long = 0L,
    val peakLevel: Float = 0f,
    val rmsLevel: Float = 0f,
    val activePlayingUri: String? = null,
    val errorMessage: String? = null
)

/**
 * Coordinates vocal practice helpers:
 * 1. Android TextToSpeech with graceful per-language availability checks & pause/resume/speed.
 * 2. Practice voice recording reusing the canonical AudioRecordingEngine (48kHz 16-bit PCM -> WAV).
 * 3. MediaPlayer playback for saved practice voice notes.
 */
class LyricsVocalGuideController(context: Context) {

    private val appContext = context.applicationContext
    private val recordingEngine = AudioRecordingEngine(appContext)
    private var textToSpeech: TextToSpeech? = null
    private var mediaPlayer: MediaPlayer? = null

    private var queuedTextLines: List<String> = emptyList()
    private var currentLineIndex: Int = 0
    private var currentLocale: Locale = Locale.ENGLISH

    private val _ttsState = MutableStateFlow(TtsPlaybackState())
    val ttsState: StateFlow<TtsPlaybackState> = _ttsState.asStateFlow()

    private val _recordingState = MutableStateFlow(PracticeRecordingState())
    val recordingState: StateFlow<PracticeRecordingState> = _recordingState.asStateFlow()

    fun ensureTtsInitialized(languageCode: String, onReady: (() -> Unit)? = null) {
        currentLocale = localeForLanguage(languageCode)
        val existing = textToSpeech
        if (existing != null && _ttsState.value.isInitialized) {
            val availability = checkLocaleAvailability(existing, currentLocale)
            _ttsState.update {
                it.copy(
                    languageSupported = availability,
                    statusMessage = if (!availability) {
                        "TTS voice unavailable for $languageCode on this device"
                    } else null
                )
            }
            onReady?.invoke()
            return
        }

        textToSpeech = TextToSpeech(appContext) { status ->
            val engine = textToSpeech
            if (status == TextToSpeech.SUCCESS && engine != null) {
                engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onDone(utteranceId: String?) {
                        advanceOrFinishQueue()
                    }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        _ttsState.update { it.copy(isSpeaking = false, isPaused = false) }
                    }
                })
                val supported = checkLocaleAvailability(engine, currentLocale)
                _ttsState.update {
                    it.copy(
                        isInitialized = true,
                        languageSupported = supported,
                        statusMessage = if (!supported) {
                            "TTS voice unavailable for $languageCode on this device"
                        } else null
                    )
                }
                onReady?.invoke()
            } else {
                _ttsState.update {
                    it.copy(
                        isInitialized = false,
                        languageSupported = false,
                        statusMessage = "TextToSpeech engine unavailable on this device"
                    )
                }
            }
        }
    }

    fun speakLines(lines: List<String>, languageCode: String) {
        val clean = lines.map { it.trim() }.filter { it.isNotBlank() }
        if (clean.isEmpty()) return
        ensureTtsInitialized(languageCode) {
            val engine = textToSpeech ?: return@ensureTtsInitialized
            if (!_ttsState.value.languageSupported) return@ensureTtsInitialized
            queuedTextLines = clean
            currentLineIndex = 0
            engine.setSpeechRate(_ttsState.value.speechRate)
            _ttsState.update { it.copy(isSpeaking = true, isPaused = false, statusMessage = null) }
            speakCurrentLine()
        }
    }

    fun pauseTts() {
        textToSpeech?.stop()
        if (_ttsState.value.isSpeaking) {
            _ttsState.update { it.copy(isSpeaking = false, isPaused = true) }
        }
    }

    fun resumeTts() {
        if (_ttsState.value.isPaused && currentLineIndex < queuedTextLines.size) {
            _ttsState.update { it.copy(isSpeaking = true, isPaused = false) }
            speakCurrentLine()
        }
    }

    fun stopTts() {
        textToSpeech?.stop()
        queuedTextLines = emptyList()
        currentLineIndex = 0
        _ttsState.update { it.copy(isSpeaking = false, isPaused = false) }
    }

    fun setTtsSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 1.8f)
        textToSpeech?.setSpeechRate(clamped)
        _ttsState.update { it.copy(speechRate = clamped) }
    }

    private fun speakCurrentLine() {
        val engine = textToSpeech ?: return
        if (currentLineIndex >= queuedTextLines.size) {
            _ttsState.update { it.copy(isSpeaking = false, isPaused = false) }
            return
        }
        val text = queuedTextLines[currentLineIndex]
        val params = Bundle()
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, params, "lyrics_tts_${UUID.randomUUID()}")
    }

    private fun advanceOrFinishQueue() {
        if (!_ttsState.value.isSpeaking) return
        currentLineIndex++
        if (currentLineIndex < queuedTextLines.size) {
            speakCurrentLine()
        } else {
            _ttsState.update { it.copy(isSpeaking = false, isPaused = false) }
        }
    }

    private fun checkLocaleAvailability(engine: TextToSpeech, locale: Locale): Boolean {
        return try {
            val result = engine.setLanguage(locale)
            result != TextToSpeech.LANG_MISSING_DATA && result != TextToSpeech.LANG_NOT_SUPPORTED
        } catch (_: Throwable) {
            false
        }
    }

    private fun localeForLanguage(code: String): Locale {
        return when (code.lowercase(Locale.ROOT)) {
            "bn" -> Locale("bn", "BD")
            "hi" -> Locale("hi", "IN")
            "ar" -> Locale("ar", "SA")
            "ur" -> Locale("ur", "PK")
            else -> Locale.ENGLISH
        }
    }

    // --- Voice Practice Recording via existing AudioRecordingEngine ---

    fun startPracticeRecording(projectFolderKey: String = "lyrics_practice") {
        _recordingState.update {
            it.copy(
                recordingState = RecordingState.RECORDING,
                durationMs = 0L,
                peakLevel = 0f,
                rmsLevel = 0f,
                errorMessage = null
            )
        }
        recordingEngine.startRecording(
            projectId = projectFolderKey,
            config = AudioRecordingConfig(sampleRate = 48000, channelCount = 1, bitDepth = 16),
            onTick = { durationMs, peak ->
                _recordingState.update {
                    it.copy(
                        recordingState = recordingEngine.state,
                        durationMs = durationMs,
                        peakLevel = peak
                    )
                }
            },
            onTelemetryTick = { durationMs, peak, rms, _, _ ->
                _recordingState.update {
                    it.copy(
                        recordingState = recordingEngine.state,
                        durationMs = durationMs,
                        peakLevel = peak,
                        rmsLevel = rms
                    )
                }
            },
            onError = { err ->
                _recordingState.update {
                    it.copy(
                        recordingState = RecordingState.IDLE,
                        errorMessage = err
                    )
                }
            }
        )
    }

    fun pausePracticeRecording() {
        recordingEngine.pauseRecording()
        _recordingState.update { it.copy(recordingState = recordingEngine.state) }
    }

    fun resumePracticeRecording() {
        recordingEngine.resumeRecording()
        _recordingState.update { it.copy(recordingState = recordingEngine.state) }
    }

    suspend fun stopPracticeRecording(): Pair<File?, Long> {
        val recordedDuration = _recordingState.value.durationMs
        val wavFile = recordingEngine.stopRecording()
        _recordingState.update {
            it.copy(
                recordingState = RecordingState.IDLE,
                peakLevel = 0f,
                rmsLevel = 0f
            )
        }
        return wavFile to recordedDuration
    }

    fun playPracticeAudio(uriOrPath: String) {
        stopPracticeAudio()
        try {
            val file = File(uriOrPath.removePrefix("file://"))
            if (!file.exists()) {
                _recordingState.update { it.copy(errorMessage = "Practice recording file missing") }
                return
            }
            val player = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                setOnCompletionListener {
                    stopPracticeAudio()
                }
                prepare()
                start()
            }
            mediaPlayer = player
            _recordingState.update { it.copy(activePlayingUri = uriOrPath, errorMessage = null) }
        } catch (t: Throwable) {
            Log.e("LyricsVocalGuide", "Playback failed", t)
            _recordingState.update { it.copy(activePlayingUri = null, errorMessage = t.message) }
        }
    }

    fun stopPracticeAudio() {
        try {
            mediaPlayer?.stop()
        } catch (_: Throwable) {}
        try {
            mediaPlayer?.release()
        } catch (_: Throwable) {}
        mediaPlayer = null
        _recordingState.update { it.copy(activePlayingUri = null) }
    }

    fun release() {
        stopTts()
        try {
            textToSpeech?.shutdown()
        } catch (_: Throwable) {}
        textToSpeech = null
        if (recordingEngine.state != RecordingState.IDLE) {
            recordingEngine.cancelRecording()
        }
        stopPracticeAudio()
    }
}
