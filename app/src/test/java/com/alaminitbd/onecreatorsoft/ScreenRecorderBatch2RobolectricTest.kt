package com.alaminitbd.onecreatorsoft

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.os.Build
import androidx.datastore.preferences.core.edit
import androidx.test.core.app.ApplicationProvider
import com.alaminitbd.onecreatorsoft.data.PreferencesManager
import com.alaminitbd.onecreatorsoft.data.dataStore
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import com.alaminitbd.onecreatorsoft.screenrecord.AudioPlaybackCaptureEngine
import com.alaminitbd.onecreatorsoft.screenrecord.AudioPlaybackCaptureMixer
import com.alaminitbd.onecreatorsoft.screenrecord.AudioTelemetrySnapshot
import com.alaminitbd.onecreatorsoft.screenrecord.CompletedScreenRecording
import com.alaminitbd.onecreatorsoft.screenrecord.DeviceEncoderCapabilities
import com.alaminitbd.onecreatorsoft.screenrecord.InternalAudioCaptureResult
import com.alaminitbd.onecreatorsoft.screenrecord.InternalAudioCaptureState
import com.alaminitbd.onecreatorsoft.screenrecord.MediaCodecScreenMuxerEngine
import com.alaminitbd.onecreatorsoft.screenrecord.MuxerEngineConfig
import com.alaminitbd.onecreatorsoft.screenrecord.MuxerStartResult
import com.alaminitbd.onecreatorsoft.screenrecord.RecordingTimebase
import com.alaminitbd.onecreatorsoft.screenrecord.ScreenRecordAudioMode
import com.alaminitbd.onecreatorsoft.screenrecord.ScreenRecordQuality
import com.alaminitbd.onecreatorsoft.screenrecord.ScreenRecordSettings
import com.alaminitbd.onecreatorsoft.screenrecord.ScreenRecordState
import com.alaminitbd.onecreatorsoft.screenrecord.ScreenRecorderCapabilityHelper
import com.alaminitbd.onecreatorsoft.screenrecord.ScreenRecorderService
import com.alaminitbd.onecreatorsoft.screenrecord.ScreenRecorderStateHolder
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ScreenRecorderBatch2RobolectricTest {

    private lateinit var app: Application
    private lateinit var context: Context

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        context = app
        ScreenRecorderStateHolder.clearCompletedAndReset()
    }

    @After
    fun tearDown() {
        ScreenRecorderStateHolder.clearCompletedAndReset()
    }

    // -------------------------------------------------------------------------
    // 1. Audio Mode Model, API Gating, Legacy Alias & DataStore Persistence
    // -------------------------------------------------------------------------

    @Test
    fun `audio modes expose accurate pipeline flags and support legacy alias`() {
        assertFalse(ScreenRecordAudioMode.VIDEO_ONLY.usesInternalAudio)
        assertFalse(ScreenRecordAudioMode.VIDEO_ONLY.usesMicrophoneInput)
        assertFalse(ScreenRecordAudioMode.VIDEO_ONLY.requiresRecordAudioPermission)
        assertFalse(ScreenRecordAudioMode.VIDEO_ONLY.requiresApi29)
        assertFalse(ScreenRecordAudioMode.VIDEO_ONLY.usesCustomMuxerPipeline)

        assertFalse(ScreenRecordAudioMode.MICROPHONE.usesInternalAudio)
        assertTrue(ScreenRecordAudioMode.MICROPHONE.usesMicrophoneInput)
        assertTrue(ScreenRecordAudioMode.MICROPHONE.requiresRecordAudioPermission)
        assertFalse(ScreenRecordAudioMode.MICROPHONE.requiresApi29)
        assertFalse(ScreenRecordAudioMode.MICROPHONE.usesCustomMuxerPipeline)

        assertTrue(ScreenRecordAudioMode.INTERNAL_AUDIO_ONLY.usesInternalAudio)
        assertFalse(ScreenRecordAudioMode.INTERNAL_AUDIO_ONLY.usesMicrophoneInput)
        assertTrue(ScreenRecordAudioMode.INTERNAL_AUDIO_ONLY.requiresRecordAudioPermission)
        assertTrue(ScreenRecordAudioMode.INTERNAL_AUDIO_ONLY.requiresApi29)
        assertTrue(ScreenRecordAudioMode.INTERNAL_AUDIO_ONLY.usesCustomMuxerPipeline)

        assertTrue(ScreenRecordAudioMode.INTERNAL_AUDIO_AND_MICROPHONE.usesInternalAudio)
        assertTrue(ScreenRecordAudioMode.INTERNAL_AUDIO_AND_MICROPHONE.usesMicrophoneInput)
        assertTrue(ScreenRecordAudioMode.INTERNAL_AUDIO_AND_MICROPHONE.requiresRecordAudioPermission)
        assertTrue(ScreenRecordAudioMode.INTERNAL_AUDIO_AND_MICROPHONE.requiresApi29)
        assertTrue(ScreenRecordAudioMode.INTERNAL_AUDIO_AND_MICROPHONE.usesCustomMuxerPipeline)

        assertEquals(ScreenRecordAudioMode.MICROPHONE, ScreenRecordAudioMode.fromName("MICROPHONE_ONLY"))
        assertEquals(ScreenRecordAudioMode.INTERNAL_AUDIO_ONLY, ScreenRecordAudioMode.fromName("INTERNAL_AUDIO_ONLY"))
        assertEquals(ScreenRecordAudioMode.INTERNAL_AUDIO_AND_MICROPHONE, ScreenRecordAudioMode.fromName("internal_audio_and_microphone"))
        assertEquals(ScreenRecordAudioMode.VIDEO_ONLY, ScreenRecordAudioMode.fromName("NON_EXISTENT"))
    }

    @Test
    fun `capability helper gates internal audio by API 29, RECORD_AUDIO permission, and AAC encoder`() {
        // API 28: internal audio unavailable even with permission
        val api28Internal = ScreenRecorderCapabilityHelper.evaluateAudioModeAvailability(
            mode = ScreenRecordAudioMode.INTERNAL_AUDIO_ONLY,
            sdkInt = Build.VERSION_CODES.P,
            hasRecordAudioPermission = true,
            hasAacEncoder = true
        )
        assertFalse(api28Internal.isSupportedOnDevice)
        assertFalse(api28Internal.isReadyToRecord)
        assertEquals("screen_rec_internal_api29_required", api28Internal.unavailabilityReasonKey)

        // API 28 fallback resolves to MICROPHONE when permitted, VIDEO_ONLY otherwise
        val fallbackWithMic = ScreenRecorderCapabilityHelper.resolveEffectiveAudioMode(
            requested = ScreenRecordAudioMode.INTERNAL_AUDIO_AND_MICROPHONE,
            sdkInt = Build.VERSION_CODES.P,
            hasRecordAudioPermission = true,
            hasAacEncoder = true
        )
        assertEquals(ScreenRecordAudioMode.MICROPHONE, fallbackWithMic.first)
        assertEquals("screen_rec_internal_api29_required", fallbackWithMic.second)

        val fallbackNoPerm = ScreenRecorderCapabilityHelper.resolveEffectiveAudioMode(
            requested = ScreenRecordAudioMode.INTERNAL_AUDIO_ONLY,
            sdkInt = Build.VERSION_CODES.P,
            hasRecordAudioPermission = false,
            hasAacEncoder = true
        )
        assertEquals(ScreenRecordAudioMode.VIDEO_ONLY, fallbackNoPerm.first)

        // API 29+ without AAC encoder
        val noAac = ScreenRecorderCapabilityHelper.evaluateAudioModeAvailability(
            mode = ScreenRecordAudioMode.INTERNAL_AUDIO_AND_MICROPHONE,
            sdkInt = Build.VERSION_CODES.Q,
            hasRecordAudioPermission = true,
            hasAacEncoder = false
        )
        assertTrue(noAac.isSupportedOnDevice)
        assertFalse(noAac.hasAacEncoder)
        assertFalse(noAac.isReadyToRecord)
        assertEquals("screen_rec_audio_encoder_unavailable", noAac.unavailabilityReasonKey)

        // API 29+ missing permission
        val noPerm = ScreenRecorderCapabilityHelper.evaluateAudioModeAvailability(
            mode = ScreenRecordAudioMode.INTERNAL_AUDIO_ONLY,
            sdkInt = Build.VERSION_CODES.Q,
            hasRecordAudioPermission = false,
            hasAacEncoder = true
        )
        assertTrue(noPerm.isReadyToRecord) // hardware + OS capable, pending runtime permission
        assertFalse(noPerm.hasRequiredPermission)
        assertEquals("screen_rec_mic_permission_required", noPerm.unavailabilityReasonKey)

        // API 36 ready
        val ready = ScreenRecorderCapabilityHelper.resolveEffectiveAudioMode(
            requested = ScreenRecordAudioMode.INTERNAL_AUDIO_AND_MICROPHONE,
            sdkInt = Build.VERSION_CODES.VANILLA_ICE_CREAM,
            hasRecordAudioPermission = true,
            hasAacEncoder = true
        )
        assertEquals(ScreenRecordAudioMode.INTERNAL_AUDIO_AND_MICROPHONE, ready.first)
        assertNull(ready.second)
    }

    @Test
    fun `datastore persists internal and mic gain percentages and clamps invalid bounds`() = runBlocking {
        val prefsManager = PreferencesManager(context)
        val settings = ScreenRecordSettings(
            audioMode = ScreenRecordAudioMode.INTERNAL_AUDIO_AND_MICROPHONE,
            internalGainPercent = 82,
            micGainPercent = 45
        )
        prefsManager.updateScreenRecorderSettings(settings)
        val loaded = prefsManager.screenRecorderSettingsFlow.first()
        assertEquals(ScreenRecordAudioMode.INTERNAL_AUDIO_AND_MICROPHONE, loaded.audioMode)
        assertEquals(82, loaded.internalGainPercent)
        assertEquals(45, loaded.micGainPercent)

        // Out-of-bounds stored values clamp safely to 0..100
        context.dataStore.edit { prefs ->
            prefs[PreferencesManager.SR_INTERNAL_GAIN_KEY] = 250
            prefs[PreferencesManager.SR_MIC_GAIN_KEY] = -15
        }
        val clamped = prefsManager.screenRecorderSettingsFlow.first()
        assertEquals(100, clamped.internalGainPercent)
        assertEquals(0, clamped.micGainPercent)
    }

    // -------------------------------------------------------------------------
    // 2. Real-Time PCM Mixer, Resampling, Clipping Limiter, Silence & Overrun
    // -------------------------------------------------------------------------

    @Test
    fun `mixer processes internal-only, dual mixing, and independent gain scaling accurately`() {
        val mixer = AudioPlaybackCaptureMixer(outputSampleRate = 48000, outputChannelCount = 2)
        val frames = 480
        val internalSamples = ShortArray(frames * 2) { 4000 }
        val micSamples = ShortArray(frames * 2) { 2000 }

        // Equal 100% / 100% dual mix
        mixer.updateGains(100, 100)
        mixer.pushInternalPcmShorts(internalSamples, sourceSampleRate = 48000, sourceChannels = 2)
        mixer.pushMicPcmShorts(micSamples, sourceSampleRate = 48000, sourceChannels = 2)

        val mixed100 = mixer.pollMixedChunk(frames, useInternal = true, useMic = true)
        assertEquals(frames * 2, mixed100.size)
        assertEquals(6000, mixed100[0].toInt())
        assertTrue(mixer.totalNonZeroInternalSamples > 0L)
        assertTrue(mixer.totalNonZeroMicSamples > 0L)

        // 50% internal + 0% mic -> 2000 + 0 = 2000
        mixer.updateGains(50, 0)
        mixer.pushInternalPcmShorts(internalSamples, sourceSampleRate = 48000, sourceChannels = 2)
        mixer.pushMicPcmShorts(micSamples, sourceSampleRate = 48000, sourceChannels = 2)
        val mixedScaled = mixer.pollMixedChunk(frames, useInternal = true, useMic = true)
        assertEquals(2000, mixedScaled[0].toInt())

        // Internal only ignores mic gain even if mic is loud
        mixer.updateGains(100, 100)
        mixer.pushInternalPcmShorts(internalSamples, sourceSampleRate = 48000, sourceChannels = 2)
        val internalOnly = mixer.pollMixedChunk(frames, useInternal = true, useMic = false)
        assertEquals(4000, internalOnly[0].toInt())
    }

    @Test
    fun `mixer soft-knee limiter prevents integer overflow when mixing two full-scale signals`() {
        val mixer = AudioPlaybackCaptureMixer(outputSampleRate = 48000, outputChannelCount = 2)
        val frames = 256
        val posFull = ShortArray(frames * 2) { 32000 }
        val negFull = ShortArray(frames * 2) { (-32000).toShort() }

        mixer.pushInternalPcmShorts(posFull, sourceSampleRate = 48000, sourceChannels = 2)
        mixer.pushMicPcmShorts(posFull, sourceSampleRate = 48000, sourceChannels = 2)
        val mixedPos = mixer.pollMixedChunk(frames, useInternal = true, useMic = true)
        for (sample in mixedPos) {
            assertTrue("Positive sum wrapped or exceeded Short range: $sample", sample in 29500..32767)
        }
        val snapPos = mixer.currentSnapshot()
        assertTrue("Expected clipping flag when summing two +32000 streams", snapPos.isClipping)

        mixer.pushInternalPcmShorts(negFull, sourceSampleRate = 48000, sourceChannels = 2)
        mixer.pushMicPcmShorts(negFull, sourceSampleRate = 48000, sourceChannels = 2)
        val mixedNeg = mixer.pollMixedChunk(frames, useInternal = true, useMic = true)
        for (sample in mixedNeg) {
            assertTrue("Negative sum wrapped or exceeded Short range: $sample", sample in -32767..-29500)
        }
    }

    @Test
    fun `mixer detects silence, handles mismatched read sizes, normalizes formats, and bounds queue overruns`() {
        // Silence handling
        val silentMixer = AudioPlaybackCaptureMixer(outputSampleRate = 48000, outputChannelCount = 2)
        val zeros = ShortArray(960) { 0 }
        silentMixer.pushInternalPcmShorts(zeros, sourceSampleRate = 48000, sourceChannels = 2)
        silentMixer.pollMixedChunk(480, useInternal = true, useMic = false)
        val silentSnap = silentMixer.currentSnapshot()
        assertTrue(silentSnap.isInternalSilent)
        assertTrue(silentSnap.isCombinedSilent)
        assertEquals(0L, silentMixer.totalNonZeroInternalSamples)

        // Mismatched buffer sizes: 1920 internal samples (960 stereo frames) vs 600 mic samples (300 stereo frames)
        val mismatchMixer = AudioPlaybackCaptureMixer(outputSampleRate = 48000, outputChannelCount = 2)
        val intBuf = ShortArray(960 * 2) { 1000 }
        val micBuf = ShortArray(300 * 2) { 500 }
        mismatchMixer.pushInternalPcmShorts(intBuf, sourceSampleRate = 48000, sourceChannels = 2)
        mismatchMixer.pushMicPcmShorts(micBuf, sourceSampleRate = 48000, sourceChannels = 2)
        val combined = mismatchMixer.pollMixedChunk(960, useInternal = true, useMic = true)
        assertEquals(960 * 2, combined.size)
        assertEquals(1500, combined[0].toInt())          // Overlap region: 1000 + 500
        assertEquals(1000, combined[600].toInt())        // Tail region: mic padded cleanly with 0

        // Sample rate & channel normalization: 44100 Mono -> 48000 Stereo, and 16000 Mono -> 48000 Stereo
        val sine441Mono = ShortArray(441) { i ->
            (sin(2.0 * Math.PI * 440.0 * i / 44100.0) * 12000.0).roundToInt().toShort()
        }
        val upTo48Stereo = AudioPlaybackCaptureMixer.normalizeFormat(
            samples = sine441Mono,
            srcSampleRate = 44100,
            srcChannels = 1,
            dstSampleRate = 48000,
            dstChannels = 2
        )
        assertEquals(480 * 2, upTo48Stereo.size)
        // Left & right channels match for upmixed mono
        assertEquals(upTo48Stereo[10], upTo48Stereo[11])

        val up16To48 = AudioPlaybackCaptureMixer.normalizeFormat(
            samples = ShortArray(160) { 6000 },
            srcSampleRate = 16000,
            srcChannels = 1,
            dstSampleRate = 48000,
            dstChannels = 2
        )
        assertEquals(480 * 2, up16To48.size)
        assertTrue(abs(up16To48[50].toInt() - 6000) <= 1)

        // Stereo -> Mono downmix
        val stereoPair = shortArrayOf(1000, 3000, -2000, 2000)
        val monoDownmix = AudioPlaybackCaptureMixer.normalizeFormat(
            samples = stereoPair,
            srcSampleRate = 48000,
            srcChannels = 2,
            dstSampleRate = 48000,
            dstChannels = 1
        )
        assertArrayEquals(shortArrayOf(2000, 0), monoDownmix)

        // Bounded queue overrun handling
        val boundedMixer = AudioPlaybackCaptureMixer(
            outputSampleRate = 48000,
            outputChannelCount = 2,
            maxQueueFrames = 512 // capacity 1024 samples
        )
        boundedMixer.pushInternalPcmShorts(ShortArray(2400) { 100 }, sourceSampleRate = 48000, sourceChannels = 2)
        assertTrue("Expected overrun drop count > 0", boundedMixer.totalOverrunDrops > 0)
        assertEquals(1024, boundedMixer.availableInternalSamples())
    }

    // -------------------------------------------------------------------------
    // 3. Shared Monotonic Timebase & Pause/Resume Timestamp Sync
    // -------------------------------------------------------------------------

    @Test
    fun `recording timebase produces strictly monotonic A-V timestamps and excludes pauses`() {
        var fakeNs = 1_000_000_000L // t = 1s
        val timebase = RecordingTimebase(nanoClock = { fakeNs })

        timebase.start()
        val v0 = timebase.nextVideoPtsUs()
        val a0 = timebase.nextAudioPtsUs(frameCount = 1024, sampleRate = 48000)
        assertEquals(0L, v0)
        assertEquals(0L, a0)

        fakeNs += 20_000_000L // +20ms active
        val v1 = timebase.nextVideoPtsUs()
        val a1 = timebase.nextAudioPtsUs(frameCount = 1024, sampleRate = 48000)
        assertTrue(v1 > v0)
        assertTrue(a1 > a0)

        // Pause for 10 full seconds
        val frozenMs = timebase.pause()
        assertEquals(20L, frozenMs)
        fakeNs += 10_000_000_000L
        assertEquals(20L, timebase.currentActiveElapsedMs())

        assertTrue(timebase.resume())
        fakeNs += 30_000_000L // +30ms active -> total active = 50ms
        val v2 = timebase.nextVideoPtsUs()
        val a2 = timebase.nextAudioPtsUs(frameCount = 1024, sampleRate = 48000)

        // Must never jump by 10 seconds or step backward
        assertTrue("Video PTS must remain strictly monotonic: $v1 -> $v2", v2 > v1)
        assertTrue("Paused span must be excluded from video PTS: $v2", v2 in 49_000L..55_000L)
        assertTrue("Audio PTS must remain strictly monotonic: $a1 -> $a2", a2 > a1)
        assertTrue("Paused span must be excluded from audio PTS: $a2", a2 in 49_000L..55_000L)

        // Stop while paused preserves frozen active duration
        assertEquals(50L, timebase.pause())
        fakeNs += 4_000_000_000L
        assertEquals(50L, timebase.finalizeStop())
    }

    // -------------------------------------------------------------------------
    // 4. Codec Prerequisites, MediaFormat Builders, MuxerTrackCoordinator & CaptureEngine
    // -------------------------------------------------------------------------

    @Test
    fun `muxer engine prerequisite checks enforce API 29, AAC, AVC, permission, and dimensions`() {
        val validConfig = MuxerEngineConfig(
            outputFile = File(context.cacheDir, "test_out.mp4"),
            width = 1080,
            height = 1920,
            densityDpi = 420,
            fps = 30,
            videoBitrateBps = 10_000_000,
            audioMode = ScreenRecordAudioMode.INTERNAL_AUDIO_AND_MICROPHONE
        )
        val validCaps = DeviceEncoderCapabilities(hasAvcEncoder = true, hasAacEncoder = true)

        assertNull(
            MediaCodecScreenMuxerEngine.validateStartPrerequisites(
                config = validConfig,
                capabilities = validCaps,
                sdkInt = Build.VERSION_CODES.Q,
                hasRecordAudioPerm = true
            )
        )

        val noAvc = MediaCodecScreenMuxerEngine.validateStartPrerequisites(
            config = validConfig,
            capabilities = validCaps.copy(hasAvcEncoder = false),
            sdkInt = Build.VERSION_CODES.Q,
            hasRecordAudioPerm = true
        )
        assertEquals("screen_rec_muxer_init_failed", noAvc?.errorKey)

        val preQ = MediaCodecScreenMuxerEngine.validateStartPrerequisites(
            config = validConfig,
            capabilities = validCaps,
            sdkInt = Build.VERSION_CODES.P,
            hasRecordAudioPerm = true
        )
        assertEquals("screen_rec_internal_api29_required", preQ?.errorKey)

        val noAac = MediaCodecScreenMuxerEngine.validateStartPrerequisites(
            config = validConfig,
            capabilities = validCaps.copy(hasAacEncoder = false),
            sdkInt = Build.VERSION_CODES.Q,
            hasRecordAudioPerm = true
        )
        assertEquals("screen_rec_audio_encoder_unavailable", noAac?.errorKey)

        val noPerm = MediaCodecScreenMuxerEngine.validateStartPrerequisites(
            config = validConfig,
            capabilities = validCaps,
            sdkInt = Build.VERSION_CODES.Q,
            hasRecordAudioPerm = false
        )
        assertEquals("screen_rec_mic_permission_required", noPerm?.errorKey)

        val badDim = MediaCodecScreenMuxerEngine.validateStartPrerequisites(
            config = validConfig.copy(width = 8),
            capabilities = validCaps,
            sdkInt = Build.VERSION_CODES.Q,
            hasRecordAudioPerm = true
        )
        assertEquals("screen_rec_muxer_init_failed", badDim?.errorKey)
    }

    @Test
    fun `codec format builders and muxer track coordinator start only after both tracks ready`() {
        val avc = MediaCodecScreenMuxerEngine.createAvcFormat(1080, 1920, 60, 12_000_000)
        assertEquals(MediaFormat.MIMETYPE_VIDEO_AVC, avc.getString(MediaFormat.KEY_MIME))
        assertEquals(MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface, avc.getInteger(MediaFormat.KEY_COLOR_FORMAT))
        assertEquals(60, avc.getInteger(MediaFormat.KEY_FRAME_RATE))
        assertEquals(12_000_000, avc.getInteger(MediaFormat.KEY_BIT_RATE))

        val aac = MediaCodecScreenMuxerEngine.createAacFormat(48000, 2, 128_000)
        assertEquals(MediaFormat.MIMETYPE_AUDIO_AAC, aac.getString(MediaFormat.KEY_MIME))
        assertEquals(MediaCodecInfo.CodecProfileLevel.AACObjectLC, aac.getInteger(MediaFormat.KEY_AAC_PROFILE))
        assertEquals(48000, aac.getInteger(MediaFormat.KEY_SAMPLE_RATE))
        assertEquals(2, aac.getInteger(MediaFormat.KEY_CHANNEL_COUNT))
        assertEquals(128_000, aac.getInteger(MediaFormat.KEY_BIT_RATE))

        // Monotonic normalizer never returns negative or backwards PTS
        assertEquals(0L, MediaCodecScreenMuxerEngine.normalizeMonotonicPts(-500L, -1L))
        assertEquals(101L, MediaCodecScreenMuxerEngine.normalizeMonotonicPts(90L, 100L))
        assertEquals(250L, MediaCodecScreenMuxerEngine.normalizeMonotonicPts(250L, 100L))

        val fakeSink = FakeMuxerSink()
        val coordinator = MediaCodecScreenMuxerEngine.MuxerTrackCoordinator(expectAudioTrack = true)

        // Video arrives first -> muxer must NOT start yet; early writes must be rejected
        assertFalse(coordinator.onVideoFormatReady(avc, fakeSink))
        assertFalse(coordinator.isStarted)
        assertEquals(0, fakeSink.startCount)

        val sampleBuf = ByteBuffer.wrap(byteArrayOf(1, 2, 3, 4))
        val info = MediaCodec.BufferInfo().apply { set(0, 4, 1000L, 0) }
        assertFalse(coordinator.writeVideoSample(fakeSink, sampleBuf, info))

        // Duplicate video format ignored
        assertFalse(coordinator.onVideoFormatReady(avc, fakeSink))
        assertEquals(1, fakeSink.addedTracks.size)

        // Audio arrives second -> muxer starts exactly once
        assertTrue(coordinator.onAudioFormatReady(aac, fakeSink))
        assertTrue(coordinator.isStarted)
        assertEquals(1, fakeSink.startCount)
        assertEquals(2, fakeSink.addedTracks.size)

        // Now writes succeed to respective track indices
        assertTrue(coordinator.writeVideoSample(fakeSink, sampleBuf, info))
        assertTrue(coordinator.writeAudioSample(fakeSink, sampleBuf, info))
        assertEquals(1L, coordinator.videoSamplesWritten)
        assertEquals(1L, coordinator.audioSamplesWritten)
        assertEquals(2, fakeSink.writtenSamples.size)
        assertEquals(coordinator.videoTrackIndex, fakeSink.writtenSamples[0].first)
        assertEquals(coordinator.audioTrackIndex, fakeSink.writtenSamples[1].first)
    }

    @Test
    @Config(sdk = [28])
    fun `internal playback capture engine fails gracefully below API 29`() {
        val engine = AudioPlaybackCaptureEngine(context)
        val res = engine.prepare(mediaProjection = null)
        assertTrue(res is InternalAudioCaptureResult.Failure)
        val fail = res as InternalAudioCaptureResult.Failure
        assertEquals("screen_rec_internal_api29_required", fail.errorKey)
        assertEquals(InternalAudioCaptureState.UNAVAILABLE, engine.state)
        engine.release()
    }

    @Test
    fun `internal playback capture engine checks RECORD_AUDIO permission and MediaProjection on API 29+`() {
        val engine = AudioPlaybackCaptureEngine(context)

        // 1. Permission denied -> unavailable
        val deniedRes = engine.prepare(mediaProjection = null)
        assertTrue(deniedRes is InternalAudioCaptureResult.Failure)
        assertEquals("screen_rec_mic_permission_required", (deniedRes as InternalAudioCaptureResult.Failure).errorKey)
        assertEquals(InternalAudioCaptureState.UNAVAILABLE, engine.state)

        // 2. Grant permission, null MediaProjection -> consent_denied error
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)
        val nullProjRes = engine.prepare(mediaProjection = null)
        assertTrue(nullProjRes is InternalAudioCaptureResult.Failure)
        assertEquals("screen_rec_consent_denied", (nullProjRes as InternalAudioCaptureResult.Failure).errorKey)
        assertEquals(InternalAudioCaptureState.ERROR, engine.state)
        engine.release()
    }

    // -------------------------------------------------------------------------
    // 5. Service Permission Enforcement, Live Gain Intents & Telemetry State
    // -------------------------------------------------------------------------

    @Test
    fun `service rejects internal audio modes without permission and builds live gain intents cleanly`() {
        val controller = Robolectric.buildService(ScreenRecorderService::class.java)
        val service = controller.create().get()

        // Without RECORD_AUDIO granted, both internal audio modes must enter ERROR truthfully
        for (mode in listOf(
            ScreenRecordAudioMode.INTERNAL_AUDIO_ONLY,
            ScreenRecordAudioMode.INTERNAL_AUDIO_AND_MICROPHONE
        )) {
            ScreenRecorderStateHolder.clearCompletedAndReset()
            val startIntent = ScreenRecorderService.createStartIntent(
                context = context,
                resultCode = Activity.RESULT_OK,
                projectionData = Intent("dummy.projection"),
                projectId = "proj-b2",
                quality = ScreenRecordQuality.HD_720P,
                audioMode = mode,
                width = 1080,
                height = 1920,
                densityDpi = 420,
                settings = ScreenRecordSettings(
                    audioMode = mode,
                    internalGainPercent = 75,
                    micGainPercent = 60
                ),
                sessionId = "sess-b2-${mode.name}"
            )
            assertEquals(75, startIntent.getIntExtra(ScreenRecorderService.EXTRA_INTERNAL_GAIN, -1))
            assertEquals(60, startIntent.getIntExtra(ScreenRecorderService.EXTRA_MIC_GAIN, -1))

            service.onStartCommand(startIntent, 0, 1)
            assertEquals(ScreenRecordState.ERROR, ScreenRecorderStateHolder.state.value)
            val err = ScreenRecorderStateHolder.errorMessage.value ?: ""
            assertTrue("Expected permission error for $mode, got: $err", err.contains("permission", ignoreCase = true))
        }

        // ACTION_UPDATE_GAINS intent clamps bounds and executes safely when idle
        val gainIntent = ScreenRecorderService.createUpdateGainsIntent(
            context = context,
            internalGainPercent = 140,
            micGainPercent = -5,
            sessionId = "sess-gain"
        )
        assertEquals(ScreenRecorderService.ACTION_UPDATE_GAINS, gainIntent.action)
        assertEquals(100, gainIntent.getIntExtra(ScreenRecorderService.EXTRA_INTERNAL_GAIN, -1))
        assertEquals(0, gainIntent.getIntExtra(ScreenRecorderService.EXTRA_MIC_GAIN, -1))
        service.onStartCommand(gainIntent, 0, 2)

        // ACTION_STOP cleans up without crash
        service.onStartCommand(ScreenRecorderService.createStopIntent(context), 0, 3)
        controller.destroy()
    }

    @Test
    fun `state holder resets audio telemetry and runtime notice on new session or reset`() {
        ScreenRecorderStateHolder.updateAudioTelemetry(
            AudioTelemetrySnapshot(internalLevel = 0.7f, micLevel = 0.4f, combinedLevel = 0.8f, peakLevel = 0.9f, isClipping = true)
        )
        ScreenRecorderStateHolder.updateRuntimeAudioNotice("Microphone fallback active")
        assertTrue(ScreenRecorderStateHolder.audioTelemetry.value.isClipping)
        assertNotNull(ScreenRecorderStateHolder.runtimeAudioNotice.value)

        assertTrue(ScreenRecorderStateHolder.tryAcquireSession("proj-reset"))
        assertFalse(ScreenRecorderStateHolder.audioTelemetry.value.isClipping)
        assertNull(ScreenRecorderStateHolder.runtimeAudioNotice.value)

        // CompletedScreenRecording tracks Batch 2 audio metadata
        val completed = CompletedScreenRecording(
            file = File("capture_internal.mp4"),
            projectId = "proj-reset",
            durationMs = 4500L,
            width = 1080,
            height = 1920,
            fileSizeBytes = 100_000L,
            hadMicrophoneAudio = false,
            hadInternalAudio = true,
            audioModeUsed = ScreenRecordAudioMode.INTERNAL_AUDIO_ONLY,
            noAudioCapturedWarning = false
        )
        ScreenRecorderStateHolder.markCompleted(completed)
        assertTrue(ScreenRecorderStateHolder.completedRecording.value!!.hadInternalAudio)
        assertEquals(ScreenRecordAudioMode.INTERNAL_AUDIO_ONLY, ScreenRecorderStateHolder.completedRecording.value!!.audioModeUsed)
    }

    // -------------------------------------------------------------------------
    // 6. Localization Verification (18 Batch 2 Keys Across All 5 Languages + RTL)
    // -------------------------------------------------------------------------

    @Test
    fun `batch 2 localization keys resolve cleanly in all 5 languages and preserve RTL`() {
        val batch2Keys = listOf(
            "screen_rec_audio_internal",
            "screen_rec_audio_internal_mic",
            "screen_rec_internal_unsupported",
            "screen_rec_internal_api29_required",
            "screen_rec_mic_permission_required",
            "screen_rec_audio_capture_not_allowed",
            "screen_rec_internal_gain",
            "screen_rec_mic_gain",
            "screen_rec_audio_level",
            "screen_rec_peak_level",
            "screen_rec_clipping_detected",
            "screen_rec_no_audio_captured",
            "screen_rec_audio_encoder_unavailable",
            "screen_rec_av_sync_error",
            "screen_rec_muxer_init_failed",
            "screen_rec_switch_to_mic",
            "screen_rec_switch_to_video_only",
            "screen_rec_combined_level"
        )

        for (lang in AppLanguage.entries) {
            for (key in batch2Keys) {
                val value = Strings.get(lang, key)
                assertFalse("Blank string for $lang.$key", value.isBlank())
                assertNotEquals("Unresolved key fallback for $lang.$key", key, value)
            }
        }
        assertTrue(AppLanguage.ARABIC.isRtl)
        assertTrue(AppLanguage.URDU.isRtl)
        assertFalse(AppLanguage.BANGLA.isRtl)
        assertFalse(AppLanguage.ENGLISH.isRtl)
        assertFalse(AppLanguage.HINDI.isRtl)
    }

    private class FakeMuxerSink : MediaCodecScreenMuxerEngine.MuxerSink {
        val addedTracks = mutableListOf<MediaFormat>()
        var startCount = 0
        val writtenSamples = mutableListOf<Pair<Int, Int>>()

        override fun addTrack(format: MediaFormat): Int {
            addedTracks += format
            return addedTracks.lastIndex
        }

        override fun start() {
            startCount++
        }

        override fun writeSampleData(trackIndex: Int, byteBuf: ByteBuffer, bufferInfo: MediaCodec.BufferInfo) {
            writtenSamples += trackIndex to bufferInfo.size
        }
    }
}
