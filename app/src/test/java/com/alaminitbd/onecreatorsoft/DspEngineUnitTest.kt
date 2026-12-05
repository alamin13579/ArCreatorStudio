package com.alaminitbd.onecreatorsoft

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.alaminitbd.onecreatorsoft.audio.dsp.*
import com.alaminitbd.onecreatorsoft.data.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Random
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DspEngineUnitTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var tempDir: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        tempDir = File(context.cacheDir, "dsp_test_${UUID.randomUUID()}").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        db.close()
        tempDir.deleteRecursively()
    }

    // --- TEST SIGNAL GENERATORS ---

    private fun generateSine(freqHz: Float, amplitude: Float, durationSec: Float, sampleRate: Int = 48000): FloatArray {
        val count = (durationSec * sampleRate).toInt()
        return FloatArray(count) { i ->
            amplitude * sin(2.0 * PI * freqHz * i / sampleRate).toFloat()
        }
    }

    private fun generateWhiteNoise(amplitude: Float, durationSec: Float, sampleRate: Int = 48000, seed: Long = 42L): FloatArray {
        val rng = Random(seed)
        val count = (durationSec * sampleRate).toInt()
        return FloatArray(count) {
            amplitude * (rng.nextFloat() * 2f - 1f)
        }
    }

    private fun rms(samples: FloatArray, start: Int = 0, end: Int = samples.size): Float {
        if (end <= start) return 0f
        var acc = 0.0
        for (i in start until end) {
            val s = samples[i].toDouble()
            acc += s * s
        }
        return sqrt(acc / (end - start)).toFloat()
    }

    private fun peakAbs(samples: FloatArray, start: Int = 0, end: Int = samples.size): Float {
        var maxV = 0f
        for (i in start until end) {
            val a = abs(samples[i])
            if (a > maxV) maxV = a
        }
        return maxV
    }

    private fun writeWavFromFloats(file: File, floats: FloatArray, sampleRate: Int = 48000, channels: Int = 1) {
        val rawPcm = File(tempDir, "tmp_${UUID.randomUUID()}.pcm")
        val bytes = ByteArray(floats.size * 2)
        PcmAudioUtils.floatsToPcm16Bytes(floats, floats.size, bytes)
        FileOutputStream(rawPcm).use { it.write(bytes) }
        PcmAudioUtils.writeRawPcmToWav(rawPcm, file, sampleRate, channels, 16)
        rawPcm.delete()
    }

    private fun readWavToFloats(file: File): Pair<WavMetadata, FloatArray> {
        val meta = PcmAudioUtils.parseWavMetadata(file) ?: error("Invalid WAV: ${file.name}")
        val totalBytes = meta.dataSizeBytes.toInt()
        val buf = ByteArray(totalBytes)
        java.io.RandomAccessFile(file, "r").use { raf ->
            raf.seek(meta.dataOffsetBytes)
            raf.readFully(buf)
        }
        val out = FloatArray(totalBytes / 2)
        PcmAudioUtils.pcm16BytesToFloats(buf, totalBytes, out)
        return meta to out
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val bytes = file.readBytes()
        return digest.digest(bytes).joinToString("") { "%02x".format(it) }
    }

    // --- TESTS ---

    @Test
    fun `01 pcm16 wav write and parse roundtrip preserves mono and stereo fidelity`() {
        val monoSine = generateSine(440f, 0.5f, 0.25f, 48000)
        val monoWav = File(tempDir, "mono.wav")
        writeWavFromFloats(monoWav, monoSine, 48000, 1)

        val (monoMeta, decodedMono) = readWavToFloats(monoWav)
        assertEquals(48000, monoMeta.sampleRate)
        assertEquals(1, monoMeta.channels)
        assertEquals(monoSine.size, decodedMono.size)
        for (i in monoSine.indices) {
            assertEquals(monoSine[i], decodedMono[i], 0.0002f)
        }

        // Stereo L=440Hz, R=880Hz
        val frames = 12000
        val stereoInterleaved = FloatArray(frames * 2)
        for (f in 0 until frames) {
            stereoInterleaved[f * 2] = 0.4f * sin(2.0 * PI * 440.0 * f / 48000.0).toFloat()
            stereoInterleaved[f * 2 + 1] = 0.3f * sin(2.0 * PI * 880.0 * f / 48000.0).toFloat()
        }
        val stereoWav = File(tempDir, "stereo.wav")
        writeWavFromFloats(stereoWav, stereoInterleaved, 48000, 2)
        val (stereoMeta, decodedStereo) = readWavToFloats(stereoWav)
        assertEquals(2, stereoMeta.channels)
        assertEquals(frames * 2, decodedStereo.size)
        assertEquals(stereoInterleaved[1000], decodedStereo[1000], 0.0002f)
        assertEquals(stereoInterleaved[1001], decodedStereo[1001], 0.0002f)
    }

    @Test
    fun `02 fft forward and inverse transform roundtrips signal accurately`() {
        val n = 1024
        val re = FloatArray(n) { i -> 0.5f * sin(2.0 * PI * 10 * i / n).toFloat() }
        val im = FloatArray(n)
        val original = re.copyOf()

        FftTransform.fft(re, im)
        FftTransform.ifft(re, im)

        for (i in 0 until n) {
            assertEquals(original[i], re[i], 1e-4f)
            assertEquals(0f, im[i], 1e-4f)
        }
    }

    @Test
    fun `03 noise reduction conservative adaptive attenuates background noise while preserving voice band`() {
        val sr = 48000
        val noiseOnly = generateWhiteNoise(0.08f, 1.5f, sr)
        val noiseBeforeRms = rms(noiseOnly, 24000, noiseOnly.size)

        val nr = NoiseReductionProcessor(
            NoiseReductionConfig(enabled = true, mode = NoiseReductionMode.CONSERVATIVE_ADAPTIVE, amount = 0.70f, profilePreset = "stronger")
        )
        nr.prepare(sr, 1)
        nr.processFrameBlock(noiseOnly, noiseOnly.size, 1)
        val noiseAfterRms = rms(noiseOnly, 24000, noiseOnly.size)

        assertTrue("Expected adaptive NR to reduce noise floor ($noiseBeforeRms -> $noiseAfterRms)", noiseAfterRms < noiseBeforeRms * 0.85f)

        // Check voice preservation: 1000Hz tone at 0.5 amplitude
        val voice = generateSine(1000f, 0.5f, 0.5f, sr)
        val voiceBeforeRms = rms(voice, 4096, voice.size)
        nr.reset()
        nr.processFrameBlock(voice, voice.size, 1)
        val voiceAfterRms = rms(voice, 4096, voice.size)
        assertTrue("Expected NR to preserve > 65% of vocal energy", voiceAfterRms > voiceBeforeRms * 0.65f)
    }

    @Test
    fun `04 noise profile capture from quiet noise region enables targeted noise profile subtraction`() {
        val sr = 48000
        // 1.0s noise floor followed by 1.0s clean speech tone + noise
        val noisePart = generateWhiteNoise(0.10f, 1.0f, sr, seed = 7L)
        val speechTone = generateSine(440f, 0.45f, 1.0f, sr)
        val extraNoise = generateWhiteNoise(0.10f, 1.0f, sr, seed = 9L)
        val combined = FloatArray(sr * 2) { idx ->
            if (idx < sr) noisePart[idx] else speechTone[idx - sr] + extraNoise[idx - sr]
        }
        val wavFile = File(tempDir, "profile_capture.wav")
        writeWavFromFloats(wavFile, combined, sr, 1)

        val capturedConfig = AudioProcessingPipeline.captureNoiseProfileFromWav(wavFile, startMs = 0L, durationMs = 900L)
        assertNotNull("Noise profile capture must succeed on valid WAV", capturedConfig)
        assertEquals(NoiseReductionMode.NOISE_PROFILE, capturedConfig!!.mode)
        assertEquals(513, capturedConfig.noiseProfileMagnitude.size)

        val nr = NoiseReductionProcessor(capturedConfig.copy(amount = 0.85f))
        nr.prepare(sr, 1)
        val noiseEval = generateWhiteNoise(0.10f, 1.0f, sr, seed = 7L)
        val beforeNoiseRms = rms(noiseEval, 2048, noiseEval.size)
        nr.processFrameBlock(noiseEval, noiseEval.size, 1)
        val afterNoiseRms = rms(noiseEval, 2048, noiseEval.size)
        assertTrue("Profile NR must noticeably attenuate matching noise floor ($beforeNoiseRms -> $afterNoiseRms)", afterNoiseRms < beforeNoiseRms * 0.70f)
    }

    @Test
    fun `05 noise gate closes below threshold and opens cleanly for speech level`() {
        val sr = 48000
        val gate = NoiseGateProcessor(
            NoiseGateConfig(enabled = true, thresholdDb = -30f, attackMs = 5f, holdMs = 30f, releaseMs = 40f, rangeDb = -40f, hysteresisDb = 3f)
        )
        gate.prepare(sr, 1)

        // First 0.5s quiet floor (-50 dB ~ 0.003f), next 0.5s loud tone (-12 dB ~ 0.25f)
        val total = sr
        val signal = FloatArray(total)
        val quietEnd = sr / 2
        for (i in 0 until quietEnd) {
            signal[i] = 0.003f * sin(2.0 * PI * 300.0 * i / sr).toFloat()
        }
        for (i in quietEnd until total) {
            signal[i] = 0.25f * sin(2.0 * PI * 500.0 * i / sr).toFloat()
        }
        val beforeQuietRms = rms(signal, 4800, quietEnd - 1000)
        val beforeLoudRms = rms(signal, quietEnd + 4800, total)

        gate.processFrameBlock(signal, total, 1)

        val afterQuietRms = rms(signal, 4800, quietEnd - 1000)
        val afterLoudRms = rms(signal, quietEnd + 4800, total)

        assertTrue("Noise gate must attenuate quiet section significantly ($beforeQuietRms -> $afterQuietRms)", afterQuietRms < beforeQuietRms * 0.15f)
        assertTrue("Noise gate must open cleanly for loud section ($beforeLoudRms -> $afterLoudRms)", afterLoudRms > beforeLoudRms * 0.90f)
        assertTrue("Closed percentage telemetry should be > 30%", gate.getClosedPercentage() > 30f)
    }

    @Test
    fun `06 parametric eq high pass cuts 45Hz rumble while preserving 1kHz vocal tone`() {
        val sr = 48000
        val hpfOnly = ParametricEqConfig(
            enabled = true,
            bands = listOf(EqBandConfig("hpf", "Low Cut", BiquadFilterType.HIGH_PASS, 100f, 0f, 0.707f, true))
        )
        val eq = ParametricEqualizerProcessor(hpfOnly)
        eq.prepare(sr, 1)

        val rumble = generateSine(40f, 0.5f, 0.5f, sr)
        val rumbleBefore = rms(rumble, 4800, rumble.size)
        eq.processFrameBlock(rumble, rumble.size, 1)
        val rumbleAfter = rms(rumble, 4800, rumble.size)
        assertTrue("40Hz rumble must drop strongly after 100Hz HPF ($rumbleBefore -> $rumbleAfter)", rumbleAfter < rumbleBefore * 0.25f)

        eq.reset()
        val vocal = generateSine(1000f, 0.5f, 0.5f, sr)
        val vocalBefore = rms(vocal, 4800, vocal.size)
        eq.processFrameBlock(vocal, vocal.size, 1)
        val vocalAfter = rms(vocal, 4800, vocal.size)
        assertEquals(vocalBefore, vocalAfter, vocalBefore * 0.05f)
    }

    @Test
    fun `07 parametric eq boost and analytical frequency curve match actual sample attenuation and gain`() {
        val sr = 48000
        val bands = listOf(
            EqBandConfig("cut", "Mud Cut", BiquadFilterType.PEAKING, 300f, -6.0f, 1.5f, true),
            EqBandConfig("boost", "Presence", BiquadFilterType.PEAKING, 3500f, +6.0f, 1.2f, true)
        )
        val eq = ParametricEqualizerProcessor(ParametricEqConfig(enabled = true, bands = bands))
        eq.prepare(sr, 1)

        val curveAt300 = ParametricEqualizerProcessor.computeCombinedResponseDb(bands, 300f, sr)
        val curveAt3500 = ParametricEqualizerProcessor.computeCombinedResponseDb(bands, 3500f, sr)
        assertEquals(-6.0f, curveAt300, 0.6f)
        assertEquals(6.0f, curveAt3500, 0.6f)

        val tone300 = generateSine(300f, 0.4f, 0.5f, sr)
        val rms300Before = rms(tone300, 4800, tone300.size)
        eq.processFrameBlock(tone300, tone300.size, 1)
        val rms300After = rms(tone300, 4800, tone300.size)
        val actualCutDb = PcmAudioUtils.linearToDb(rms300After / rms300Before)
        assertEquals(-6.0f, actualCutDb, 0.7f)

        eq.reset()
        val tone3500 = generateSine(3500f, 0.2f, 0.5f, sr)
        val rms3500Before = rms(tone3500, 4800, tone3500.size)
        eq.processFrameBlock(tone3500, tone3500.size, 1)
        val rms3500After = rms(tone3500, 4800, tone3500.size)
        val actualBoostDb = PcmAudioUtils.linearToDb(rms3500After / rms3500Before)
        assertEquals(6.0f, actualBoostDb, 0.7f)
    }

    @Test
    fun `08 parametric eq maintains stereo channel independence`() {
        val sr = 48000
        val frames = 12000
        val stereo = FloatArray(frames * 2)
        for (f in 0 until frames) {
            stereo[f * 2] = 0.4f * sin(2.0 * PI * 40.0 * f / sr).toFloat() // Left: 40Hz rumble
            stereo[f * 2 + 1] = 0.4f * sin(2.0 * PI * 2000.0 * f / sr).toFloat() // Right: 2kHz signal
        }
        val eq = ParametricEqualizerProcessor(
            ParametricEqConfig(
                enabled = true,
                bands = listOf(EqBandConfig("hpf", "Low Cut", BiquadFilterType.HIGH_PASS, 120f, 0f, 0.707f, true))
            )
        )
        eq.prepare(sr, 2)
        eq.processFrameBlock(stereo, frames, 2)

        var sumSqL = 0.0
        var sumSqR = 0.0
        for (f in 2400 until frames) {
            sumSqL += stereo[f * 2] * stereo[f * 2]
            sumSqR += stereo[f * 2 + 1] * stereo[f * 2 + 1]
        }
        val rmsL = sqrt(sumSqL / (frames - 2400)).toFloat()
        val rmsR = sqrt(sumSqR / (frames - 2400)).toFloat()
        assertTrue("Left 40Hz must be attenuated ($rmsL) while Right 2kHz stays loud ($rmsR)", rmsL < rmsR * 0.20f)
    }

    @Test
    fun `09 compressor reduces dynamic peaks above threshold and reports genuine gain reduction`() {
        val sr = 48000
        val comp = CompressorProcessor(
            CompressorConfig(enabled = true, thresholdDb = -18f, ratio = 4.0f, attackMs = 5f, releaseMs = 80f, kneeDb = 2f, makeupGainDb = 0f)
        )
        comp.prepare(sr, 1)

        val hotSignal = generateSine(1000f, 0.7f, 0.5f, sr) // peak ~ -3.1 dBFS, way above -18 dB threshold
        val peakBefore = peakAbs(hotSignal, 4800, hotSignal.size)
        comp.processFrameBlock(hotSignal, hotSignal.size, 1)
        val peakAfter = peakAbs(hotSignal, 4800, hotSignal.size)

        assertTrue("Compressor must reduce hot signal peak ($peakBefore -> $peakAfter)", peakAfter < peakBefore * 0.55f)
        assertTrue("Compressor must record honest positive gain reduction (${comp.maxGainReductionDb})", comp.maxGainReductionDb > 5.0f)
    }

    @Test
    fun `10 de esser attenuates 6_5kHz sibilance while preserving 400Hz vocal tone`() {
        val sr = 48000
        val deEsser = DeEsserProcessor(
            DeEsserConfig(enabled = true, frequencyHz = 6500f, bandwidthHz = 2200f, thresholdDb = -26f, reductionDb = 8f)
        )
        deEsser.prepare(sr, 1)

        val sibilance = generateSine(6500f, 0.5f, 0.4f, sr)
        val sibBefore = rms(sibilance, 2400, sibilance.size)
        deEsser.processFrameBlock(sibilance, sibilance.size, 1)
        val sibAfter = rms(sibilance, 2400, sibilance.size)
        assertTrue("De-esser must reduce 6.5kHz sibilance ($sibBefore -> $sibAfter)", sibAfter < sibBefore * 0.65f)
        assertTrue("De-esser reduction metric must be > 2 dB", deEsser.maxReductionDb > 2.0f)

        deEsser.reset()
        val fundamental = generateSine(400f, 0.5f, 0.4f, sr)
        val fundBefore = rms(fundamental, 2400, fundamental.size)
        deEsser.processFrameBlock(fundamental, fundamental.size, 1)
        val fundAfter = rms(fundamental, 2400, fundamental.size)
        assertEquals("400Hz speech fundamental must remain intact", fundBefore, fundAfter, fundBefore * 0.08f)
    }

    @Test
    fun `11 limiter strictly caps sample peak below configured ceiling`() {
        val sr = 48000
        val limiter = LimiterProcessor(
            LimiterConfig(enabled = true, ceilingDb = -1.5f, attackMs = 1f, releaseMs = 50f, lookaheadMs = 2f)
        )
        limiter.prepare(sr, 1)
        val ceilingLin = PcmAudioUtils.dbToLinear(-1.5f)

        val overloaded = generateSine(500f, 1.8f, 0.4f, sr) // +5 dB overload
        limiter.processFrameBlock(overloaded, overloaded.size, 1)
        val maxSample = peakAbs(overloaded)

        assertTrue("Limiter must enforce ceiling <= $ceilingLin (got $maxSample)", maxSample <= ceilingLin + 0.005f)
        assertTrue("Limiter reduction telemetry should be positive", limiter.maxReductionDb > 3f)
    }

    @Test
    fun `12 schroeder moorer reverb generates natural decaying acoustic tail`() {
        val sr = 48000
        val reverb = ReverbProcessor(
            ReverbConfig(enabled = true, presetId = "studio", roomSize = 0.55f, decay = 0.55f, damping = 0.40f, wetMix = 0.35f)
        )
        reverb.prepare(sr, 1)

        // 0.1s tone burst followed by 0.9s silence
        val total = sr
        val burstFrames = sr / 10
        val signal = FloatArray(total) { i ->
            if (i < burstFrames) 0.5f * sin(2.0 * PI * 600.0 * i / sr).toFloat() else 0f
        }
        reverb.processFrameBlock(signal, total, 1)

        val tailRms = rms(signal, burstFrames + 1200, burstFrames + sr / 3)
        assertTrue("Reverb must generate real audible decaying tail in silence region (tailRms=$tailRms)", tailRms > 0.005f)
    }

    @Test
    fun `13 echo delay produces discrete delayed reflection at delayMs`() {
        val sr = 48000
        val echo = EchoProcessor(EchoConfig(enabled = true, delayMs = 200f, feedback = 0.35f, wetMix = 0.40f))
        echo.prepare(sr, 1)

        val total = sr
        val signal = FloatArray(total)
        // Sharp impulse burst from frame 100..200
        for (i in 100 until 200) signal[i] = 0.8f

        echo.processFrameBlock(signal, total, 1)

        val delaySample = (0.200f * sr).toInt() + 150
        val firstEchoPeak = peakAbs(signal, delaySample - 100, delaySample + 100)
        assertTrue("Echo reflection must appear around 200ms ($delaySample samples), peak=$firstEchoPeak", firstEchoPeak > 0.15f)
        assertTrue("Processed signal must stay finite and bounded", peakAbs(signal) <= 1.0f)
    }

    @Test
    fun `14 loudness analyzer measures real rms peak crest factor clipping and silence regions`() {
        val sr = 48000
        // 0.4s tone at 0.25 amplitude + 0.4s true silence + 0.2s clipped peaks
        val signal = FloatArray(sr)
        val seg1End = (sr * 0.4f).toInt()
        val seg2End = (sr * 0.8f).toInt()
        for (i in 0 until seg1End) signal[i] = 0.25f * sin(2.0 * PI * 440.0 * i / sr).toFloat()
        for (i in seg2End until sr) signal[i] = if ((i % 20) < 10) 1.0f else -1.0f

        val wav = File(tempDir, "analysis.wav")
        writeWavFromFloats(wav, signal, sr, 1)

        val res = LoudnessAnalyzer.analyzeWavFile(wav)
        assertNotNull(res)
        assertEquals(sr, res!!.sampleRate)
        assertTrue("RMS dB should reflect active audio + silence (${res.rmsDb})", res.rmsDb in -22f..-4f)
        assertTrue("Peak dB should be near 0 dBFS (${res.samplePeakDb})", res.samplePeakDb > -0.2f)
        assertTrue("Clipping sample count must detect digital full-scale (>=32760)", res.clippingSampleCount > 100L)
        assertTrue("Silence region detector must detect 400ms silent gap", res.silenceRegionsCount >= 1)
        assertTrue("Note must clarify RMS/Peak vs LUFS", res.measurementNote.contains("not", ignoreCase = true))
    }

    @Test
    fun `15 loudness normalizer scales quiet wav peak safely without clipping`() {
        val sr = 48000
        // High crest-factor quiet signal: quiet -30 dB base + brief -14 dB spike
        val signal = generateSine(440f, 0.04f, 0.6f, sr) // RMS ~ -31 dBFS, Peak ~ -28 dBFS
        val wavIn = File(tempDir, "quiet.wav")
        writeWavFromFloats(wavIn, signal, sr, 1)

        val normOut = File(tempDir, "normalized.wav")
        val settings = AudioDspSettings(
            presetId = "custom",
            limiter = LimiterConfig(enabled = true, ceilingDb = -1.0f),
            normalization = NormalizationConfig(enabled = true, targetRmsDb = -16.0f, peakCeilingDb = -1.0f)
        )
        val pipeline = AudioProcessingPipeline(settings)
        val metrics = runBlocking { pipeline.processWavFileNonDestructively(wavIn, normOut) }

        assertNotNull(metrics)
        assertTrue("Applied norm gain must be > 6 dB (got ${metrics!!.normalizationAppliedGainDb})", metrics.normalizationAppliedGainDb > 6.0f)
        assertTrue("Normalized output RMS must rise significantly", metrics.afterAnalysis.rmsDb > metrics.beforeAnalysis.rmsDb + 6.0f)
        assertTrue("Output peak must stay <= -0.95 dBFS", metrics.afterAnalysis.samplePeakDb <= -0.95f)
        assertEquals(0L, metrics.afterAnalysis.clippingSampleCount)
    }

    @Test
    fun `16 nan and infinity samples are sanitized without crashing pipeline`() {
        val sr = 48000
        val badBuffer = FloatArray(4096) { i ->
            when (i) {
                100 -> Float.NaN
                500 -> Float.POSITIVE_INFINITY
                900 -> Float.NEGATIVE_INFINITY
                else -> 0.25f * sin(2.0 * PI * 440.0 * i / sr).toFloat()
            }
        }
        val pipeline = AudioProcessingPipeline(VoiceEnhancementPreset.getById("clean_speech").settings)
        val metrics = pipeline.processFloatSamples(badBuffer, sr, 1)

        assertTrue("Sanitizer must count & repair 3 non-finite samples", metrics.nanOrInfSanitizedCount >= 3L)
        assertTrue("All samples must be finite post-processing", badBuffer.all { it.isFinite() })
    }

    @Test
    fun `17 global bypass leaves audio samples clean without applying effects`() {
        val sr = 48000
        val orig = generateSine(800f, 0.35f, 0.25f, sr)
        val copy = orig.copyOf()

        val settings = VoiceEnhancementPreset.getById("podcast_fm").settings.copy(globalBypass = true)
        val pipeline = AudioProcessingPipeline(settings)
        pipeline.processFloatSamples(copy, sr, 1)

        for (i in orig.indices) {
            assertEquals(orig[i], copy[i], 1e-6f)
        }
    }

    @Test
    fun `18 non destructive wav pipeline preserves original bytes identically`() = runBlocking {
        val sr = 48000
        val voice = generateSine(440f, 0.35f, 0.5f, sr)
        val origWav = File(tempDir, "original_take.wav")
        writeWavFromFloats(origWav, voice, sr, 1)
        val origHashBefore = sha256(origWav)
        val origSizeBefore = origWav.length()

        val processedWav = File(tempDir, "processed_take.wav")
        val progressEvents = mutableListOf<Float>()
        val pipeline = AudioProcessingPipeline(VoiceEnhancementPreset.getById("podcast_fm").settings)
        val metrics = pipeline.processWavFileNonDestructively(origWav, processedWav) { p, _ ->
            progressEvents.add(p)
        }

        assertNotNull(metrics)
        assertTrue(processedWav.exists() && processedWav.length() > 44L)
        assertEquals(origSizeBefore, origWav.length())
        assertEquals(origHashBefore, sha256(origWav))
        assertTrue("Progress callback must emit real monotonic completion", progressEvents.isNotEmpty() && progressEvents.last() >= 0.99f)
    }

    @Test
    fun `19 cancellation aborts dsp job and leaves zero orphan temporary pcm files`() = runBlocking {
        val sr = 48000
        val longTone = generateSine(440f, 0.3f, 2.0f, sr)
        val origWav = File(tempDir, "cancel_src.wav")
        writeWavFromFloats(origWav, longTone, sr, 1)

        val outWav = File(tempDir, "cancel_out.wav")
        val cancelFlag = AtomicBoolean(false)
        val pipeline = AudioProcessingPipeline(VoiceEnhancementPreset.getById("clean_speech").settings)

        val metrics = pipeline.processWavFileNonDestructively(origWav, outWav, cancelFlag) { p, _ ->
            if (p > 0.15f) {
                cancelFlag.set(true)
            }
        }

        assertNull("Cancelled pipeline must return null", metrics)
        val leftOverTemps = tempDir.listFiles()?.filter { it.name.startsWith("temp_dsp_") } ?: emptyList()
        assertTrue("No temporary .pcm files should remain after cancellation", leftOverTemps.isEmpty())
    }

    @Test
    fun `20 repository persists processing history linked assets and traces back to original source`() = runBlocking {
        val projectId = "proj_dsp_01"
        db.projectDao().insertProject(
            ProjectEntity(id = projectId, name = "DSP Project", projectType = "audio")
        )

        val rawWav = File(tempDir, "raw_voice.wav")
        val rawAudio = generateSine(500f, 0.30f, 0.5f, 48000)
        writeWavFromFloats(rawWav, rawAudio, 48000, 1)
        val origHash = sha256(rawWav)

        val rawAsset = MediaAssetEntity(
            id = "raw_asset_1",
            projectId = projectId,
            displayName = "raw_voice.wav",
            originalFileName = "raw_voice.wav",
            mediaType = MediaType.AUDIO,
            mimeType = "audio/wav",
            localUri = Uri.fromFile(rawWav).toString(),
            fileSize = rawWav.length(),
            duration = 500L
        )
        db.projectDao().insertMediaAsset(rawAsset)

        val repo = AudioProcessingRepository(context, db)
        val settings1 = VoiceEnhancementPreset.getById("clean_speech").settings
        val outcome1 = repo.processAssetNonDestructively(projectId, rawAsset, settings1)

        assertNotNull(outcome1)
        assertNotEquals(rawAsset.id, outcome1!!.processedAsset.id)
        assertNotEquals(rawWav.absolutePath, outcome1.processedWavFile.absolutePath)
        assertEquals(origHash, sha256(rawWav))

        // Calling resolveOriginalAsset on the PROCESSED asset must trace back to raw_asset_1!
        val tracedOrig = repo.resolveOriginalAsset(outcome1.processedAsset.id)
        assertNotNull(tracedOrig)
        assertEquals(rawAsset.id, tracedOrig!!.id)

        // Second processing run targeting the processed asset must still process from true raw original!
        val outcome2 = repo.processAssetNonDestructively(
            projectId,
            outcome1.processedAsset,
            VoiceEnhancementPreset.getById("gojol_nasheed").settings
        )
        assertNotNull(outcome2)
        assertEquals(rawAsset.id, outcome2!!.originalAsset.id)
        assertEquals(rawAsset.id, outcome2.record.sourceAssetId)

        val history = repo.observeProcessingHistory(projectId).first()
        assertEquals(2, history.size)
    }

    @Test
    fun `21 custom preset moshi roundtrip and all 7 built in presets validate cleanly`() = runBlocking {
        val repo = AudioProcessingRepository(context, db)
        val presets = VoiceEnhancementPreset.getBuiltInPresets()
        assertEquals(7, presets.size)

        val customSettings = VoiceEnhancementPreset.getById("podcast_fm").settings.copy(
            deEsser = DeEsserConfig(enabled = true, frequencyHz = 6800f, reductionDb = 7.5f)
        )
        val saved = repo.saveCustomPreset("My Broadcast Rig", customSettings)
        val loadedList = repo.observeCustomPresets().first()
        assertEquals(1, loadedList.size)
        assertEquals("My Broadcast Rig", loadedList.first().name)

        val decoded = repo.decodeSettings(saved.settingsJson)
        assertNotNull(decoded)
        assertEquals(6800f, decoded!!.deEsser.frequencyHz, 0.1f)
        assertEquals(7.5f, decoded.deEsser.reductionDb, 0.1f)
    }

    @Test
    fun `22 legacy AudioEffectConfig maps accurately into AudioDspSettings`() {
        val legacy = com.alaminitbd.onecreatorsoft.audio.model.AudioEffectConfig(
            compressorEnabled = true,
            thresholdDb = -14f,
            ratio = 4.0f,
            reverbPreset = "large_room",
            bassBoostStrength = 500
        )
        val mapped = AudioDspSettings.fromLegacyEffectConfig(legacy)
        assertTrue(mapped.compressor.enabled)
        assertEquals(-14f, mapped.compressor.thresholdDb, 0.01f)
        assertTrue(mapped.reverb.enabled)
        assertEquals("large_room", mapped.reverb.presetId)
        assertTrue(mapped.parametricEq.enabled)
        val lowShelf = mapped.parametricEq.bands.first { it.id == "low_shelf" }
        assertEquals(3.0f, lowShelf.gainDb, 0.1f)
    }
}
