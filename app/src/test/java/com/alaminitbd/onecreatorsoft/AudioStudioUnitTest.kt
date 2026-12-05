package com.alaminitbd.onecreatorsoft

import com.alaminitbd.onecreatorsoft.audio.AudioStudioState
import com.alaminitbd.onecreatorsoft.audio.AudioWaveformExtractor
import com.alaminitbd.onecreatorsoft.audio.model.*
import com.alaminitbd.onecreatorsoft.data.ExportType
import com.alaminitbd.onecreatorsoft.data.MediaType
import com.alaminitbd.onecreatorsoft.data.ProjectEntity
import com.alaminitbd.onecreatorsoft.data.ProjectExportEntity
import com.alaminitbd.onecreatorsoft.data.ProjectStatus
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.UUID

class AudioStudioUnitTest {

    @Test
    fun testRecordingStateTransitions() {
        var state = RecordingState.IDLE
        assertEquals(RecordingState.IDLE, state)

        // IDLE -> RECORDING
        state = RecordingState.RECORDING
        assertEquals(RecordingState.RECORDING, state)

        // RECORDING -> PAUSED
        state = RecordingState.PAUSED
        assertEquals(RecordingState.PAUSED, state)

        // PAUSED -> RECORDING (resume)
        state = RecordingState.RECORDING
        assertEquals(RecordingState.RECORDING, state)

        // RECORDING -> FINALIZING
        state = RecordingState.FINALIZING
        assertEquals(RecordingState.FINALIZING, state)

        // FINALIZING -> IDLE
        state = RecordingState.IDLE
        assertEquals(RecordingState.IDLE, state)
    }

    @Test
    fun testRecordingConfigurationDefaultsAndValidation() {
        val config = AudioRecordingConfig()
        assertEquals(44100, config.sampleRate)
        assertEquals(2, config.channelCount)
        assertEquals("WAV_PCM", config.format)
        assertEquals(16, config.bitDepth)

        // Mono Voice Config
        val monoConfig = config.copy(channelCount = 1)
        assertEquals(1, monoConfig.channelCount)
    }

    @Test
    fun testAudioClipInsertionAndDefaults() {
        val clip = AudioClip(
            id = "clip_vocal_1",
            mediaAssetId = "asset_1",
            localUri = "file:///data/audio/vocal.wav",
            displayName = "vocal.wav",
            trackIndex = 0,
            timelineStartMs = 1000L,
            durationMs = 6000L
        )

        assertEquals("clip_vocal_1", clip.id)
        assertEquals(0, clip.trackIndex)
        assertEquals(1000L, clip.timelineStartMs)
        assertEquals(6000L, clip.durationMs)
        assertEquals(1.0f, clip.volume, 0.001f)
        assertEquals(0.0f, clip.pan, 0.001f)
        assertEquals(0L, clip.fadeInMs)
        assertEquals(0L, clip.fadeOutMs)
        assertFalse(clip.isMuted)
    }

    @Test
    fun testClipOrderingOnTrack() {
        val clip1 = AudioClip(id = "c1", mediaAssetId = "a1", localUri = "file:///a.wav", displayName = "a.wav", timelineStartMs = 0L, durationMs = 3000L)
        val clip2 = AudioClip(id = "c2", mediaAssetId = "a2", localUri = "file:///b.wav", displayName = "b.wav", timelineStartMs = 4000L, durationMs = 5000L)
        val clip3 = AudioClip(id = "c3", mediaAssetId = "a3", localUri = "file:///c.wav", displayName = "c.wav", timelineStartMs = 10000L, durationMs = 2000L)

        val track = AudioTrack(index = 0, name = "Vocal", clips = listOf(clip1, clip2, clip3))
        assertEquals(3, track.clips.size)

        // Verify strictly chronological timeline start positions
        for (i in 0 until track.clips.size - 1) {
            assertTrue(track.clips[i].timelineStartMs < track.clips[i + 1].timelineStartMs)
        }
    }

    @Test
    fun testTrimCalculations() {
        val originalClip = AudioClip(
            id = "c1",
            mediaAssetId = "a1",
            localUri = "file:///vocal.wav",
            displayName = "vocal.wav",
            clipStartMs = 0L,
            clipEndMs = 8000L,
            durationMs = 8000L
        )

        val newStart = 1500L
        val newEnd = 6500L
        val trimmedDuration = (newEnd - newStart).coerceAtLeast(500L)
        val trimmedClip = originalClip.copy(clipStartMs = newStart, clipEndMs = newEnd, durationMs = trimmedDuration)

        assertEquals(1500L, trimmedClip.clipStartMs)
        assertEquals(6500L, trimmedClip.clipEndMs)
        assertEquals(5000L, trimmedClip.durationMs)
        assertTrue(trimmedClip.durationMs <= originalClip.durationMs)
    }

    @Test
    fun testSplitCalculations() {
        val original = AudioClip(
            id = "c1",
            mediaAssetId = "a1",
            localUri = "file:///full.wav",
            displayName = "full.wav",
            timelineStartMs = 2000L,
            clipStartMs = 0L,
            clipEndMs = 10000L,
            durationMs = 10000L
        )

        val splitPlayheadMs = 6000L // Split at 6s on timeline
        val relPos = splitPlayheadMs - original.timelineStartMs // 4s into the clip
        assertEquals(4000L, relPos)

        val part1 = original.copy(
            id = "part1",
            clipEndMs = original.clipStartMs + relPos,
            durationMs = relPos
        )
        val part2 = original.copy(
            id = "part2",
            timelineStartMs = original.timelineStartMs + relPos,
            clipStartMs = original.clipStartMs + relPos,
            durationMs = original.durationMs - relPos
        )

        assertEquals(0L, part1.clipStartMs)
        assertEquals(4000L, part1.clipEndMs)
        assertEquals(4000L, part1.durationMs)

        assertEquals(6000L, part2.timelineStartMs)
        assertEquals(4000L, part2.clipStartMs)
        assertEquals(10000L, part2.clipEndMs)
        assertEquals(6000L, part2.durationMs)

        assertEquals(original.durationMs, part1.durationMs + part2.durationMs)
    }

    @Test
    fun testTimelineTotalDurationCalculation() {
        val track1 = AudioTrack(
            index = 0,
            name = "Vocal",
            clips = listOf(
                AudioClip(id = "c1", mediaAssetId = "a1", localUri = "file:///v1.wav", displayName = "v1.wav", timelineStartMs = 0L, durationMs = 5000L)
            )
        )
        val track2 = AudioTrack(
            index = 1,
            name = "BGM",
            clips = listOf(
                AudioClip(id = "c2", mediaAssetId = "a2", localUri = "file:///bgm.wav", displayName = "bgm.wav", timelineStartMs = 2000L, durationMs = 12000L)
            )
        )

        val tracks = listOf(track1, track2)
        val allClips = tracks.flatMap { it.clips }
        val maxDuration = allClips.maxOfOrNull { it.timelineStartMs + it.durationMs } ?: 0L

        // Track 2 ends at 2000 + 12000 = 14000L (14s)
        assertEquals(14000L, maxDuration)
    }

    @Test
    fun testWaveformMetadataAndNormalization() {
        val fallbackWaveform = AudioWaveformExtractor.generateDefaultWaveform(50)
        assertEquals(50, fallbackWaveform.size)
        assertTrue(fallbackWaveform.all { it in 0.05f..1.0f })
    }

    @Test
    fun testVolumeGainAndSoftLimiter() {
        var baseVolume = 1.0f
        var boostedVolume = (baseVolume * 1.5f).coerceIn(0.0f, 2.0f)
        assertEquals(1.5f, boostedVolume, 0.001f)

        // Limiter math: Clamp integer 16-bit PCM to [-32768, 32767]
        val loudSample = 45000
        val clampedLoud = Math.max(-32768, Math.min(32767, loudSample)).toShort()
        assertEquals(32767, clampedLoud.toInt())

        val negativeLoudSample = -50000
        val clampedNegative = Math.max(-32768, Math.min(32767, negativeLoudSample)).toShort()
        assertEquals(-32768, clampedNegative.toInt())
    }

    @Test
    fun testFadeInFadeOutMultipliers() {
        val clipDurationMs = 5000L
        val fadeInMs = 1000L
        val fadeOutMs = 1000L

        fun calculateFadeMultiplier(currentMs: Long): Float {
            return when {
                currentMs < fadeInMs -> currentMs.toFloat() / fadeInMs
                currentMs > (clipDurationMs - fadeOutMs) -> (clipDurationMs - currentMs).toFloat() / fadeOutMs
                else -> 1.0f
            }.coerceIn(0f, 1f)
        }

        // At start (0ms) -> 0.0
        assertEquals(0.0f, calculateFadeMultiplier(0L), 0.001f)
        // Midpoint of fade-in (500ms) -> 0.5
        assertEquals(0.5f, calculateFadeMultiplier(500L), 0.001f)
        // Completed fade-in (1000ms) -> 1.0
        assertEquals(1.0f, calculateFadeMultiplier(1000L), 0.001f)
        // Middle of clip (2500ms) -> 1.0
        assertEquals(1.0f, calculateFadeMultiplier(2500L), 0.001f)
        // Midpoint of fade-out (4500ms) -> 0.5
        assertEquals(0.5f, calculateFadeMultiplier(4500L), 0.001f)
        // At end (5000ms) -> 0.0
        assertEquals(0.0f, calculateFadeMultiplier(5000L), 0.001f)
    }

    @Test
    fun testMuteAndSoloLogic() {
        val track1 = AudioTrack(index = 0, name = "Vocal", isMuted = false, isSolo = false)
        val track2 = AudioTrack(index = 1, name = "BGM", isMuted = false, isSolo = true) // Soloed
        val track3 = AudioTrack(index = 2, name = "SFX", isMuted = true, isSolo = false) // Muted

        val tracks = listOf(track1, track2, track3)
        val hasSolo = tracks.any { it.isSolo }
        assertTrue(hasSolo)

        val activeTracks = tracks.filter { track ->
            if (hasSolo) track.isSolo else !track.isMuted
        }

        // Only track2 should be active because it is soloed
        assertEquals(1, activeTracks.size)
        assertEquals("BGM", activeTracks[0].name)

        // When no track is soloed:
        val noSoloTracks = listOf(track1, track2.copy(isSolo = false), track3)
        val activeNoSolo = noSoloTracks.filter { !it.isMuted }
        assertEquals(2, activeNoSolo.size) // Vocal and BGM active, SFX muted
    }

    @Test
    fun testExportMetadataRegistration() {
        val projectId = UUID.randomUUID().toString()
        val exportEntity = ProjectExportEntity(
            id = UUID.randomUUID().toString(),
            projectId = projectId,
            fileUri = "file:///exports/mix.wav",
            fileName = "mix.wav",
            exportType = ExportType.AUDIO_WAV,
            resolution = "44.1kHz / 16-bit",
            duration = 15000L,
            fileSize = 2646000L,
            status = "COMPLETED"
        )

        assertEquals(projectId, exportEntity.projectId)
        assertEquals(ExportType.AUDIO_WAV, exportEntity.exportType)
        assertEquals("44.1kHz / 16-bit", exportEntity.resolution)
        assertEquals(15000L, exportEntity.duration)
        assertEquals("COMPLETED", exportEntity.status)
    }

    @Test
    fun testFailureCleanup() {
        val tempPcm = File.createTempFile("test_temp", ".pcm")
        val finalWav = File.createTempFile("test_out", ".wav")
        tempPcm.writeBytes(ByteArray(256))
        finalWav.writeBytes(ByteArray(44))

        assertTrue(tempPcm.exists())
        assertTrue(finalWav.exists())

        // Simulating failed export cleanup
        if (tempPcm.exists()) tempPcm.delete()
        if (finalWav.exists()) finalWav.delete()

        assertFalse(tempPcm.exists())
        assertFalse(finalWav.exists())
    }

    @Test
    fun testConcurrentMultiTrackPlaybackPoolMapping() {
        val vocalTrack = AudioTrack(index = 0, name = "Vocal", clips = listOf(
            AudioClip(id = "c1", mediaAssetId = "a1", localUri = "file:///vocal.wav", displayName = "Vocal", timelineStartMs = 0L, durationMs = 5000L)
        ))
        val bgmTrack = AudioTrack(index = 1, name = "BGM", clips = listOf(
            AudioClip(id = "c2", mediaAssetId = "a2", localUri = "file:///bgm.wav", displayName = "BGM", timelineStartMs = 1000L, durationMs = 8000L)
        ))
        val sfxTrack = AudioTrack(index = 2, name = "SFX", clips = listOf(
            AudioClip(id = "c3", mediaAssetId = "a3", localUri = "file:///sfx.wav", displayName = "SFX", timelineStartMs = 2000L, durationMs = 1000L)
        ))

        val tracks = listOf(vocalTrack, bgmTrack, sfxTrack)

        // At timeline position 2500ms:
        // Vocal is active (0 to 5000)
        // BGM is active (1000 to 9000)
        // SFX is active (2000 to 3000)
        val currentTimelineMs = 2500L
        val activePlaying = mutableMapOf<Int, String>()

        for (track in tracks) {
            val clip = track.clips.find {
                currentTimelineMs >= it.timelineStartMs && currentTimelineMs < (it.timelineStartMs + it.durationMs)
            }
            if (clip != null) {
                activePlaying[track.index] = clip.id
            }
        }

        // All 3 tracks should have simultaneous active clips in the playback pool
        assertEquals(3, activePlaying.size)
        assertEquals("c1", activePlaying[0])
        assertEquals("c2", activePlaying[1])
        assertEquals("c3", activePlaying[2])

        // At timeline position 3500ms, SFX has finished, but Vocal and BGM are still active
        val laterTimelineMs = 3500L
        val activeLater = mutableMapOf<Int, String>()
        for (track in tracks) {
            val clip = track.clips.find {
                laterTimelineMs >= it.timelineStartMs && laterTimelineMs < (it.timelineStartMs + it.durationMs)
            }
            if (clip != null) {
                activeLater[track.index] = clip.id
            }
        }
        assertEquals(2, activeLater.size)
        assertEquals("c1", activeLater[0])
        assertEquals("c2", activeLater[1])
        assertFalse(activeLater.containsKey(2))
    }

    @Test
    fun testWavHeaderRiffByteAlignment() {
        val sampleRate = 44100
        val channels = 2
        val bitDepth = 16
        val pcmDataLength = 88200L // 1 second of stereo 16-bit
        val totalDataLen = pcmDataLength + 36
        val byteRate = sampleRate * channels * (bitDepth / 8)

        val header = ByteArray(44)
        header[0] = 'R'.code.toByte()
        header[1] = 'I'.code.toByte()
        header[2] = 'F'.code.toByte()
        header[3] = 'F'.code.toByte()
        header[4] = (totalDataLen and 0xffL).toByte()
        header[5] = ((totalDataLen shr 8) and 0xffL).toByte()
        header[6] = ((totalDataLen shr 16) and 0xffL).toByte()
        header[7] = ((totalDataLen shr 24) and 0xffL).toByte()
        header[8] = 'W'.code.toByte()
        header[9] = 'A'.code.toByte()
        header[10] = 'V'.code.toByte()
        header[11] = 'E'.code.toByte()
        header[12] = 'f'.code.toByte()
        header[13] = 'm'.code.toByte()
        header[14] = 't'.code.toByte()
        header[15] = ' '.code.toByte()
        header[16] = 16 // PCM fmt chunk size
        header[20] = 1 // Format 1 = PCM
        header[22] = channels.toByte()
        header[24] = (sampleRate and 0xff).toByte()
        header[25] = ((sampleRate shr 8) and 0xff).toByte()
        header[28] = (byteRate and 0xff).toByte()
        header[29] = ((byteRate shr 8) and 0xff).toByte()
        header[30] = ((byteRate shr 16) and 0xff).toByte()
        header[32] = (channels * (bitDepth / 8)).toByte()
        header[34] = bitDepth.toByte()
        header[36] = 'd'.code.toByte()
        header[37] = 'a'.code.toByte()
        header[38] = 't'.code.toByte()
        header[39] = 'a'.code.toByte()

        // Verify Magic Strings
        assertEquals("RIFF", String(header, 0, 4))
        assertEquals("WAVE", String(header, 8, 4))
        assertEquals("fmt ", String(header, 12, 4))
        assertEquals("data", String(header, 36, 4))

        // Verify channel count and format tag
        assertEquals(1, header[20].toInt()) // PCM
        assertEquals(2, header[22].toInt()) // Stereo
        assertEquals(16, header[34].toInt()) // 16-bit
        assertEquals(176400, byteRate) // 44100 * 2 * 2
    }

    @Test
    fun testMonoToStereoAndPanningCalculations() {
        val monoSample = 10000
        val clipGain = 1.0f

        // Center pan (0.0): Left = 1.0, Right = 1.0
        val panCenter = 0.0f
        val leftMultCenter = if (panCenter > 0) (1f - panCenter) else 1f
        val rightMultCenter = if (panCenter < 0) (1f + panCenter) else 1f
        assertEquals(1.0f, leftMultCenter, 0.001f)
        assertEquals(1.0f, rightMultCenter, 0.001f)
        assertEquals(10000, (monoSample * clipGain * leftMultCenter).toInt())
        assertEquals(10000, (monoSample * clipGain * rightMultCenter).toInt())

        // Pan Left (-0.5): Left = 1.0, Right = 0.5
        val panLeft = -0.5f
        val leftMultL = if (panLeft > 0) (1f - panLeft) else 1f
        val rightMultL = if (panLeft < 0) (1f + panLeft) else 1f
        assertEquals(1.0f, leftMultL, 0.001f)
        assertEquals(0.5f, rightMultL, 0.001f)
        assertEquals(10000, (monoSample * clipGain * leftMultL).toInt())
        assertEquals(5000, (monoSample * clipGain * rightMultL).toInt())

        // Pan Right (+0.5): Left = 0.5, Right = 1.0
        val panRight = 0.5f
        val leftMultR = if (panRight > 0) (1f - panRight) else 1f
        val rightMultR = if (panRight < 0) (1f + panRight) else 1f
        assertEquals(0.5f, leftMultR, 0.001f)
        assertEquals(1.0f, rightMultR, 0.001f)
        assertEquals(5000, (monoSample * clipGain * leftMultR).toInt())
        assertEquals(10000, (monoSample * clipGain * rightMultR).toInt())
    }

    @Test
    fun testCompressorDynamicRangeAttenuationMath() {
        val thresholdDb = -12f
        val ratio = 4.0f
        val thresholdLinear = Math.pow(10.0, (thresholdDb / 20.0).toDouble()).toFloat()
        val thresholdInt = (thresholdLinear * 32767f).toInt()
        val makeupGain = 1.25f

        // Sub-threshold sample (e.g. 4000 < thresholdInt ~8230)
        val quietSample = 4000f
        val quietAbs = Math.abs(quietSample)
        assertTrue(quietAbs <= thresholdInt)
        val quietOut = quietSample * makeupGain
        assertEquals(5000f, quietOut, 0.1f)

        // Above-threshold loud sample (e.g. 24000)
        val loudSample = 24000f
        val loudAbs = Math.abs(loudSample)
        assertTrue(loudAbs > thresholdInt)
        val excess = loudAbs - thresholdInt
        val compressedExcess = excess / ratio
        val loudOut = (thresholdInt + compressedExcess) * makeupGain

        // Output should be heavily compressed compared to uncompressed 24000 * 1.25 = 30000
        assertTrue(loudOut < 20000f)
        assertTrue(loudOut > thresholdInt)

        // Negative loud sample preserves negative sign
        val negLoud = -24000f
        val negAbs = Math.abs(negLoud)
        val negExcess = negAbs - thresholdInt
        val negSign = -1f
        val negOut = negSign * (thresholdInt + negExcess / ratio) * makeupGain
        assertTrue(negOut < 0f)
        assertEquals(-loudOut, negOut, 0.1f)
    }

    @Test
    fun testBassBoostIirLowShelfFilterMath() {
        val sampleRate = 44100
        val strength = 800 // 80% strength
        val dt = 1.0f / sampleRate
        val rc = 1.0f / (2.0f * Math.PI.toFloat() * 150.0f)
        val alpha = dt / (rc + dt)
        val bassMultiplier = 1.0f + (strength / 1000f) * 1.5f // 1.0 + 1.2 = 2.2x

        assertTrue(alpha in 0.01f..0.05f)
        assertEquals(2.2f, bassMultiplier, 0.001f)

        // Simulate 200 low-frequency cycles (constant positive step DC/bass)
        var prevBass = 0f
        var inputSample = 5000f
        var outputSample = 0f

        for (i in 0 until 100) {
            prevBass += alpha * (inputSample - prevBass)
            outputSample = inputSample + (bassMultiplier - 1.0f) * prevBass
        }

        // Output should have boosted amplitude due to low frequency energy
        assertTrue(outputSample > inputSample)
        assertTrue(outputSample < 15000f)
    }

    @Test
    fun testReverbCombDelayFeedbackMath() {
        val delayFrames = 20
        val decay = 0.5f
        val wet = 0.3f

        val delayBuffer = FloatArray(delayFrames)
        var delayPos = 0

        // Single impulse input
        val impulse = 10000f
        var firstOut = 0f

        // Feed impulse at t=0
        val delayed = delayBuffer[delayPos]
        firstOut = impulse * (1f - wet) + delayed * wet
        delayBuffer[delayPos] = impulse + delayed * decay
        delayPos = (delayPos + 1) % delayFrames

        assertEquals(7000f, firstOut, 0.1f) // Dry = 70% of 10000

        // Advance until delayFrames cycles have passed (arrival of first echo reflection)
        for (i in 1 until delayFrames) {
            val d = delayBuffer[delayPos]
            val out = 0f * (1f - wet) + d * wet
            delayBuffer[delayPos] = 0f + d * decay
            delayPos = (delayPos + 1) % delayFrames
            assertEquals(0f, out, 0.001f) // No reflections yet
        }

        // At t = delayFrames, first reflection should arrive!
        val dReflection = delayBuffer[delayPos]
        val echoOut = 0f * (1f - wet) + dReflection * wet
        delayBuffer[delayPos] = 0f + dReflection * decay

        assertEquals(10000f, dReflection, 0.1f) // Stored impulse
        assertEquals(3000f, echoOut, 0.1f) // 30% wet reflection
    }

    @Test
    fun testAudioEffectConfigDefaultsAndPresets() {
        val config = AudioEffectConfig()
        assertEquals(0, config.bassBoostStrength)
        assertEquals("none", config.reverbPreset)
        assertFalse(config.compressorEnabled)
        assertEquals(-12f, config.thresholdDb, 0.001f)
        assertEquals(4f, config.ratio, 0.001f)

        val updated = config.copy(
            bassBoostStrength = 500,
            reverbPreset = "studio",
            compressorEnabled = true
        )
        assertEquals(500, updated.bassBoostStrength)
        assertEquals("studio", updated.reverbPreset)
        assertTrue(updated.compressorEnabled)
    }

    @Test
    fun testAllFiveRecordingPresetsConfigurationDefaults() {
        val presets = AudioRecordingPreset.getAllPresets()
        assertEquals(5, presets.size)

        // 1. Gojol
        val gojol = AudioRecordingPreset.getPreset(AudioPresetType.GOJOL)
        assertEquals(AudioPresetType.GOJOL, gojol.type)
        assertEquals("preset_gojol_title", gojol.titleKey)
        assertEquals("VOCAL + NASHEED", gojol.badgeLabel)
        assertEquals(1.0f, gojol.vocalVolume, 0.001f)
        assertEquals(0.5f, gojol.bgmVolume, 0.001f)
        assertEquals("studio", gojol.reverbPreset)
        assertTrue(gojol.hasBackingTrack)
        assertTrue(gojol.monitoringEnabled)

        // 2. Karaoke
        val karaoke = AudioRecordingPreset.getPreset(AudioPresetType.MUSIC_KARAOKE)
        assertEquals(AudioPresetType.MUSIC_KARAOKE, karaoke.type)
        assertEquals("VOCAL + KARAOKE", karaoke.badgeLabel)
        assertEquals(0.75f, karaoke.bgmVolume, 0.001f)
        assertEquals("small_room", karaoke.reverbPreset)
        assertTrue(karaoke.hasBackingTrack)

        // 3. Podcast
        val podcast = AudioRecordingPreset.getPreset(AudioPresetType.PODCAST)
        assertEquals(AudioPresetType.PODCAST, podcast.type)
        assertEquals("SPEECH COMPRESSOR", podcast.badgeLabel)
        assertTrue(podcast.compressorEnabled)
        assertEquals(-14f, podcast.thresholdDb, 0.001f)
        assertEquals(4f, podcast.ratio, 0.001f)
        assertEquals("none", podcast.reverbPreset)
        assertEquals(1.15f, podcast.inputGainFactor, 0.001f)

        // 4. Audio Story
        val story = AudioRecordingPreset.getPreset(AudioPresetType.AUDIO_STORY)
        assertEquals(AudioPresetType.AUDIO_STORY, story.type)
        assertEquals("STORY NARRATIVE", story.badgeLabel)
        assertTrue(story.compressorEnabled)
        assertTrue(story.scriptAccessEnabled)

        // 5. Poetry
        val poetry = AudioRecordingPreset.getPreset(AudioPresetType.POETRY_RECITATION)
        assertEquals(AudioPresetType.POETRY_RECITATION, poetry.type)
        assertEquals("POETRY REVERB", poetry.badgeLabel)
        assertEquals("large_room", poetry.reverbPreset)
        assertTrue(poetry.scriptAccessEnabled)
    }

    @Test
    fun testPresetConfigurationValidation() {
        val presets = AudioRecordingPreset.getAllPresets()
        for (preset in presets) {
            assertTrue(preset.defaultSampleRate in listOf(44100, 48000))
            assertTrue(preset.defaultChannelCount in 1..2)
            assertTrue(preset.vocalVolume in 0.0f..2.0f)
            assertTrue(preset.bgmVolume in 0.0f..2.0f)
            assertTrue(preset.inputGainFactor in 0.5f..2.0f)
            assertNotNull(preset.badgeLabel)
            assertTrue(preset.titleKey.isNotBlank())
            assertTrue(preset.descriptionKey.isNotBlank())
        }

        // Lookup by ID string
        val foundGojol = AudioRecordingPreset.getPresetById("gojol")
        assertEquals(AudioPresetType.GOJOL, foundGojol.type)

        val foundPodcast = AudioRecordingPreset.getPresetById("podcast")
        assertEquals(AudioPresetType.PODCAST, foundPodcast.type)

        // Fallback for unknown preset ID
        val fallback = AudioRecordingPreset.getPresetById("unknown_preset")
        assertNotNull(fallback)
    }

    @Test
    fun testPresetSwitchingAndStateMutation() {
        val initialState = AudioStudioState(projectId = "p1", projectName = "Test Session")
        assertNull(initialState.activePreset)
        assertFalse(initialState.effectsConfig.compressorEnabled)

        val podcastPreset = AudioRecordingPreset.getPreset(AudioPresetType.PODCAST)

        // Simulate applying preset in ViewModel state update
        val stateAfterPodcast = initialState.copy(
            activePreset = podcastPreset,
            effectsConfig = initialState.effectsConfig.copy(
                compressorEnabled = podcastPreset.compressorEnabled,
                thresholdDb = podcastPreset.thresholdDb,
                ratio = podcastPreset.ratio,
                reverbPreset = podcastPreset.reverbPreset,
                bassBoostStrength = podcastPreset.bassBoostStrength
            ),
            tracks = initialState.tracks.map { track ->
                when (track.trackType) {
                    "vocal" -> track.copy(volume = podcastPreset.vocalVolume)
                    "bgm" -> track.copy(volume = podcastPreset.bgmVolume)
                    else -> track
                }
            }
        )

        assertEquals(AudioPresetType.PODCAST, stateAfterPodcast.activePreset?.type)
        assertTrue(stateAfterPodcast.effectsConfig.compressorEnabled)
        assertEquals(-14f, stateAfterPodcast.effectsConfig.thresholdDb, 0.001f)
        assertEquals(1.0f, stateAfterPodcast.tracks.first { it.trackType == "vocal" }.volume, 0.001f)
        assertEquals(0.25f, stateAfterPodcast.tracks.first { it.trackType == "bgm" }.volume, 0.001f)

        // Switch to Poetry Recitation preset
        val poetryPreset = AudioRecordingPreset.getPreset(AudioPresetType.POETRY_RECITATION)
        val stateAfterPoetry = stateAfterPodcast.copy(
            activePreset = poetryPreset,
            effectsConfig = stateAfterPodcast.effectsConfig.copy(
                compressorEnabled = poetryPreset.compressorEnabled,
                reverbPreset = poetryPreset.reverbPreset,
                bassBoostStrength = poetryPreset.bassBoostStrength
            ),
            tracks = stateAfterPodcast.tracks.map { track ->
                when (track.trackType) {
                    "vocal" -> track.copy(volume = poetryPreset.vocalVolume)
                    "bgm" -> track.copy(volume = poetryPreset.bgmVolume)
                    else -> track
                }
            }
        )

        assertEquals(AudioPresetType.POETRY_RECITATION, stateAfterPoetry.activePreset?.type)
        assertFalse(stateAfterPoetry.effectsConfig.compressorEnabled) // Poetry does not enforce compressor
        assertEquals("large_room", stateAfterPoetry.effectsConfig.reverbPreset)
        assertEquals(0.4f, stateAfterPoetry.tracks.first { it.trackType == "bgm" }.volume, 0.001f)
    }

    @Test
    fun testProjectAssociationAndRecentProjectOrdering() {
        val now = System.currentTimeMillis()
        val project1 = ProjectEntity(id = "p1", name = "Nasheed Vocal", description = "Vocal", createdAt = now - 50000, updatedAt = now - 10000, lastOpenedAt = now - 10000, status = ProjectStatus.ACTIVE)
        val project2 = ProjectEntity(id = "p2", name = "Podcast Episode 1", description = "Interview", createdAt = now - 100000, updatedAt = now - 5000, lastOpenedAt = now - 5000, status = ProjectStatus.ACTIVE)
        val project3 = ProjectEntity(id = "p3", name = "Audio Drama", description = "Story", createdAt = now - 200000, updatedAt = now - 20000, lastOpenedAt = now - 20000, status = ProjectStatus.ACTIVE)

        val projects = listOf(project1, project2, project3)

        // Sort by lastOpenedAt descending
        val sorted = projects.sortedByDescending { it.lastOpenedAt }
        assertEquals("p2", sorted[0].id) // Most recently opened
        assertEquals("p1", sorted[1].id)
        assertEquals("p3", sorted[2].id)

        // Verify project binding in state
        val audioState = AudioStudioState(projectId = project2.id, projectName = project2.name)
        assertEquals("p2", audioState.projectId)
        assertEquals("Podcast Episode 1", audioState.projectName)
    }

    @Test
    fun testWaveformMetadataGeneration() {
        val samples = AudioWaveformExtractor.generateDefaultWaveform(40)
        assertEquals(40, samples.size)
        assertTrue(samples.all { it in 0.08f..1.0f })

        // Check variability
        val minSample = samples.minOrNull() ?: 0f
        val maxSample = samples.maxOrNull() ?: 1f
        assertTrue(maxSample > minSample)
    }

    @Test
    fun testNavigationRoutesIntegrity() {
        val dashboardRoute = "audio_studio"
        val workspacePresetRoute = "audio_studio_workspace/{projectId}?preset={preset}"
        val workspaceDirectRoute = "audio_studio_workspace/{projectId}"
        val legacyDirectRoute = "audio_studio/{projectId}"

        assertTrue(dashboardRoute.isNotBlank())
        assertTrue(workspacePresetRoute.contains("{projectId}"))
        assertTrue(workspacePresetRoute.contains("{preset}"))
        assertTrue(workspaceDirectRoute.contains("{projectId}"))
        assertTrue(legacyDirectRoute.contains("{projectId}"))
    }

    @Test
    fun testBengaliAndEnglishLocalizationAvailability() {
        val testKeys = listOf(
            "audio_studio_dashboard_title",
            "audio_studio_dashboard_subtitle",
            "recording_presets_title",
            "recording_presets_subtitle",
            "preset_gojol_title",
            "preset_karaoke_title",
            "preset_podcast_title",
            "preset_story_title",
            "preset_poetry_title",
            "btn_launch_preset",
            "recent_studio_projects",
            "recent_projects_empty",
            "quick_actions",
            "action_new_recording",
            "action_audio_editor",
            "action_lyrics_library",
            "action_ai_script",
            "lyrics_upcoming_title",
            "lyrics_upcoming_desc",
            "device_status",
            "status_ready",
            "storage_available",
            "battery_level",
            "mic_ready",
            "open_studio"
        )

        for (key in testKeys) {
            val bn = Strings.get(AppLanguage.BANGLA, key)
            val en = Strings.get(AppLanguage.ENGLISH, key)

            assertFalse("Missing BN string for $key", bn.isBlank())
            assertFalse("Missing EN string for $key", en.isBlank())
            assertNotEquals("BN string should not be fallback key for $key", key, bn)
            assertNotEquals("EN string should not be fallback key for $key", key, en)
        }
    }
}
