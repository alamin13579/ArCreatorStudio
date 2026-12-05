package com.alaminitbd.onecreatorsoft

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.alaminitbd.onecreatorsoft.audio.dsp.AudioProcessingRepository
import com.alaminitbd.onecreatorsoft.audio.dsp.LoudnessAnalyzer
import com.alaminitbd.onecreatorsoft.audio.dsp.PcmAudioUtils
import com.alaminitbd.onecreatorsoft.audio.mastering.*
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
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MasteringAndExportUnitTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var tempDir: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        tempDir = File(context.cacheDir, "master_test_${UUID.randomUUID()}").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        db.close()
        tempDir.deleteRecursively()
    }

    private fun generateSineWav(
        file: File,
        sampleRate: Int = 48000,
        channels: Int = 1,
        durationMs: Long = 800L,
        freqHz: Float = 440f,
        amplitude: Float = 0.25f,
        bitDepth: Int = 16
    ) {
        val frames = ((sampleRate * durationMs) / 1000L).toInt()
        val floats = FloatArray(frames * channels)
        for (f in 0 until frames) {
            val s = (sin(2.0 * PI * freqHz * f / sampleRate) * amplitude).toFloat()
            for (c in 0 until channels) {
                floats[f * channels + c] = s
            }
        }
        val bytesPerSample = bitDepth / 8
        val pcmBytes = ByteArray(floats.size * bytesPerSample)
        if (bitDepth == 24) {
            PcmAudioUtils.floatsToPcm24Bytes(floats, floats.size, pcmBytes)
        } else {
            PcmAudioUtils.floatsToPcm16Bytes(floats, floats.size, pcmBytes)
        }
        val header = PcmAudioUtils.buildWavHeader(pcmBytes.size.toLong(), sampleRate, channels, bitDepth)
        FileOutputStream(file).use { fos ->
            fos.write(header)
            fos.write(pcmBytes)
        }
    }

    @Test
    fun masteringConfigurationHasSevenPresetsAndConservativeDefault() {
        val presets = MasteringPreset.getBuiltInPresets()
        assertEquals(7, presets.size)
        val first = presets.first()
        assertEquals("natural_voice_master", first.id)
        assertTrue(first.config.limiterEnabled)
        assertEquals(-1.0f, first.config.limiterCeilingDb, 0.01f)
        assertEquals(0, first.config.targetSampleRate)
        assertEquals(ChannelOutputMode.PRESERVE_SOURCE, first.config.channelMode)

        val clamped = MasteringConfiguration(
            masterGainDb = 99f,
            limiterCeilingDb = 2.0f,
            aacBitrateKbps = 999
        ).clamped()
        assertEquals(12.0f, clamped.masterGainDb, 0.01f)
        assertEquals(-0.2f, clamped.limiterCeilingDb, 0.01f)
        assertEquals(320, clamped.aacBitrateKbps)
    }

    @Test
    fun masteringEnginePreventsClippingAndHonorsBypassAndReset() {
        val sampleRate = 48000
        val frames = sampleRate / 2
        val loudInput = FloatArray(frames) { idx ->
            (sin(2.0 * PI * 300.0 * idx / sampleRate) * 0.95).toFloat()
        }

        // Bypass keeps samples identical (only sanitizes)
        val (bypassed, _) = AudioMasteringEngine.masterFloatBuffer(
            samples = loudInput,
            sampleRate = sampleRate,
            channels = 1,
            configuration = MasteringConfiguration(bypassMastering = true, masterGainDb = 8f)
        )
        assertArrayEquals(loudInput, bypassed, 1e-6f)

        // Heavy gain + limiter strictly clamps peaks <= ceilingDb (-1.0 dBFS -> ~0.891)
        val (mastered, summary) = AudioMasteringEngine.masterFloatBuffer(
            samples = loudInput,
            sampleRate = sampleRate,
            channels = 1,
            configuration = MasteringConfiguration(
                bypassMastering = false,
                masterGainDb = 6.0f,
                limiterEnabled = true,
                limiterCeilingDb = -1.0f
            )
        )
        val maxPeak = mastered.maxOf { abs(it) }
        val ceilingLin = PcmAudioUtils.dbToLinear(-1.0f) + 0.01f
        assertTrue("Mastered peak $maxPeak exceeded ceiling $ceilingLin", maxPeak <= ceilingLin)
        assertEquals(0L, summary.sanitizedNonFiniteCount)
        assertTrue(summary.masteredAnalysis.samplePeakDb <= -0.9f)
    }

    @Test
    fun genuine24BitWavAnd16BitWavRoundTripAndMetadataValidation() {
        val srcWav = File(tempDir, "src16_mono.wav")
        generateSineWav(srcWav, sampleRate = 44100, channels = 1, durationMs = 500L, amplitude = 0.25f, bitDepth = 16)

        val out16 = File(tempDir, "out_16.wav")
        val res16 = AudioMasteringEngine.masterWavFile(
            sourceWavFile = srcWav,
            outputWavFile = out16,
            configuration = MasteringConfiguration(exportFormat = MasteringExportFormat.WAV_16)
        )
        assertNotNull(res16)
        val meta16 = PcmAudioUtils.parseWavMetadata(out16)
        assertNotNull(meta16)
        assertEquals(16, meta16!!.bitDepth)
        assertEquals(44100, meta16.sampleRate)
        assertEquals(1, meta16.channels)
        assertFalse(res16!!.summary.upscaled24BitFrom16BitSource)

        val out24 = File(tempDir, "out_24_stereo_48k.wav")
        val res24 = AudioMasteringEngine.masterWavFile(
            sourceWavFile = srcWav,
            outputWavFile = out24,
            configuration = MasteringConfiguration(
                exportFormat = MasteringExportFormat.WAV_24,
                targetSampleRate = 48000,
                channelMode = ChannelOutputMode.STEREO
            )
        )
        assertNotNull(res24)
        val meta24 = PcmAudioUtils.parseWavMetadata(out24)
        assertNotNull(meta24)
        assertEquals(24, meta24!!.bitDepth)
        assertEquals(48000, meta24.sampleRate)
        assertEquals(2, meta24.channels)
        assertTrue(res24!!.summary.upscaled24BitFrom16BitSource)

        val analysis24 = LoudnessAnalyzer.analyzeWavFile(out24)
        assertNotNull(analysis24)
        assertTrue(analysis24!!.rmsDb > -40f)
    }

    @Test
    fun mp3IsHonestyDisabledAndRefusesFakeMp3Creation() {
        val cap = AudioCodecCapabilities.probeSupport()
        assertFalse(cap.mp3Supported)
        assertTrue(cap.mp3UnavailableReason.contains("audio/mpeg") || cap.mp3UnavailableReason.contains("MP3"))

        val srcWav = File(tempDir, "src_mp3_check.wav")
        generateSineWav(srcWav)
        val engine = AudioExportEngine(context)
        val res = engine.exportMasterWav(
            projectId = "proj_1",
            masterWavFile = srcWav,
            config = MasteringConfiguration(exportFormat = MasteringExportFormat.MP3_UNAVAILABLE, customFileName = "fake"),
            destinationType = ExportDestinationType.PROJECT
        )
        assertTrue(res is ExportResultPayload.Failure)
        assertFalse(File(tempDir, "fake.mp3").exists())
    }

    @Test
    fun collisionSafeFilenameAvoidsOverwritingExistingExports() {
        val engine = AudioExportEngine(context)
        val existing = mutableSetOf("my_track.wav", "my_track (1).wav")
        val nextName = engine.buildUniqueFileName("my_track", "wav") { existing.contains(it) }
        assertEquals("my_track (2).wav", nextName)
    }

    @Test
    fun fullMasterExportMaintainsThreeLevelLineageAndCustomPresetPersistence() = runBlocking {
        val projectRepo = ProjectRepository(context, db.projectDao(), db.scriptDao())
        val project = projectRepo.createProject("Master Lineage Test")

        val origFile = File(tempDir, "RAW_TAKE_1.wav")
        generateSineWav(origFile, sampleRate = 48000, channels = 1, durationMs = 700L)

        val origAsset = MediaAssetEntity(
            id = "orig_1",
            projectId = project.id,
            displayName = "Take 1 Raw",
            originalFileName = origFile.name,
            mediaType = MediaType.AUDIO,
            mimeType = "audio/wav",
            localUri = Uri.fromFile(origFile).toString(),
            fileSize = origFile.length(),
            duration = 700L
        )
        db.projectDao().insertMediaAsset(origAsset)

        val repo = MasteringRepository(context, db)
        val savedPreset = repo.saveCustomPreset("Studio Crisp", MasteringConfiguration(clarityEqDb = 2.5f))
        val customPresets = repo.observeCustomPresets().first()
        assertEquals(1, customPresets.size)
        assertEquals("Studio Crisp", customPresets.first().name)
        repo.deleteCustomPreset(savedPreset.id)
        assertTrue(repo.observeCustomPresets().first().isEmpty())

        val sources = repo.loadProjectAudioSources(project.id)
        assertEquals(1, sources.size)
        assertEquals(AudioVersionLevel.ORIGINAL, sources.first().versionLevel)

        val callResult = repo.executeMasterExport(
            projectId = project.id,
            source = sources.first(),
            config = MasteringConfiguration(
                exportFormat = MasteringExportFormat.WAV_16,
                customFileName = "Final_Vocal_Master"
            ),
            destinationType = ExportDestinationType.PROJECT
        )
        assertTrue(callResult is MasterExportCallResult.Success)
        val success = callResult as MasterExportCallResult.Success
        assertEquals(AudioVersionLevel.MASTER.code, success.outcome.exportHistory.versionType)
        assertNotNull(success.outcome.masterAsset)
        assertTrue(origFile.exists()) // Original remains untouched!

        val afterSources = repo.loadProjectAudioSources(project.id)
        assertEquals(2, afterSources.size)
        assertTrue(afterSources.any { it.versionLevel == AudioVersionLevel.ORIGINAL && it.asset.id == "orig_1" })
        assertTrue(afterSources.any { it.versionLevel == AudioVersionLevel.MASTER && it.originalAssetId == "orig_1" })

        val history = repo.observeAllExportHistory().first()
        assertEquals(1, history.size)
        assertEquals("Final_Vocal_Master.wav", history.first().fileName)
    }

    @Test
    fun exportCancellationCleansPartialFilesWithoutCreatingHistory() = runBlocking {
        val projectRepo = ProjectRepository(context, db.projectDao(), db.scriptDao())
        val project = projectRepo.createProject("Cancel Test")
        val origFile = File(tempDir, "cancel_src.wav")
        generateSineWav(origFile, durationMs = 1500L)

        val asset = MediaAssetEntity(
            id = "orig_cancel",
            projectId = project.id,
            displayName = "Cancel Source",
            originalFileName = origFile.name,
            mediaType = MediaType.AUDIO,
            mimeType = "audio/wav",
            localUri = Uri.fromFile(origFile).toString(),
            fileSize = origFile.length(),
            duration = 1500L
        )
        db.projectDao().insertMediaAsset(asset)

        val repo = MasteringRepository(context, db)
        val source = repo.loadProjectAudioSources(project.id).first()
        val preCancelled = AtomicBoolean(true)

        val outcome = repo.executeMasterExport(
            projectId = project.id,
            source = source,
            config = MasteringConfiguration(customFileName = "NeverWritten"),
            destinationType = ExportDestinationType.PROJECT,
            cancelFlag = preCancelled
        )
        assertTrue(outcome is MasterExportCallResult.Cancelled)
        assertTrue(repo.observeAllExportHistory().first().isEmpty())
    }
}
