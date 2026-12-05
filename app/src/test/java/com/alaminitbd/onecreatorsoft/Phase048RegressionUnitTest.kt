package com.alaminitbd.onecreatorsoft

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.alaminitbd.onecreatorsoft.audio.AudioStudioRepository
import com.alaminitbd.onecreatorsoft.audio.dsp.AudioProcessingRepository
import com.alaminitbd.onecreatorsoft.audio.dsp.VoiceEnhancementPreset
import com.alaminitbd.onecreatorsoft.audio.mastering.ChannelOutputMode
import com.alaminitbd.onecreatorsoft.audio.mastering.MasteringConfiguration
import com.alaminitbd.onecreatorsoft.audio.mastering.MasteringExportFormat
import com.alaminitbd.onecreatorsoft.audio.mastering.MasteringPreset
import com.alaminitbd.onecreatorsoft.audio.mastering.MasteringRepository
import com.alaminitbd.onecreatorsoft.audio.model.AudioClip
import com.alaminitbd.onecreatorsoft.audio.model.AudioTrack
import com.alaminitbd.onecreatorsoft.data.AppDatabase
import com.alaminitbd.onecreatorsoft.data.MediaType
import com.alaminitbd.onecreatorsoft.data.ProjectEntity
import com.alaminitbd.onecreatorsoft.data.ProjectStatus
import com.alaminitbd.onecreatorsoft.data.ProjectTimelineEntity
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import com.alaminitbd.onecreatorsoft.ui.editor.TimelineClip
import com.alaminitbd.onecreatorsoft.ui.editor.VideoEditorRepository
import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase048RegressionUnitTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun allFiveLanguagesHaveCompleteKeyParityAndUiKeys() {
        val field = Strings::class.java.getDeclaredField("translations")
        field.isAccessible = true
        @Suppress("UNCHECKED_CAST")
        val translations = field.get(Strings) as Map<AppLanguage, Map<String, String>>

        assertEquals(AppLanguage.values().toSet(), translations.keys)

        val englishKeys = translations[AppLanguage.ENGLISH]?.keys.orEmpty()
        assertTrue("Expected rich localization catalog", englishKeys.size > 350)

        for (lang in AppLanguage.values()) {
            val langMap = translations[lang] ?: error("Missing map for $lang")
            val missingFromEnglish = englishKeys - langMap.keys
            val extraOverEnglish = langMap.keys - englishKeys
            assertTrue("Missing keys in $lang: $missingFromEnglish", missingFromEnglish.isEmpty())
            assertTrue("Extra keys in $lang: $extraOverEnglish", extraOverEnglish.isEmpty())

            for ((key, value) in langMap) {
                assertTrue("Blank value for $lang.$key", value.isNotBlank())
            }
        }

        val uiRequiredKeys = listOf(
            "subscribe_monthly",
            "subscribe_quarterly",
            "subscribe_yearly",
            "benefit_unlimited_tools",
            "benefit_4k_recording",
            "benefit_no_limits",
            "subscribe",
            "auto_renew_disclaimer",
            "devices_limit_msg",
            "close",
            "back",
            "delete_account_confirm",
            "project_manager",
            "audio_studio_dashboard_title",
            "mastering_title",
            "recycle_bin_title"
        )

        for (lang in AppLanguage.values()) {
            for (key in uiRequiredKeys) {
                val resolved = Strings.get(lang, key)
                assertFalse("Key $key blank for $lang", resolved.isBlank())
                assertNotEquals("Key $key fell back to raw key in $lang", key, resolved)
            }
        }
    }

    @Test
    fun audioAndVideoTimelinesPersistWithoutCollisionOnSameProject() = runBlocking {
        val dao = db.projectDao()
        val projectId = "proj_shared_048"
        val now = System.currentTimeMillis()
        dao.insertProject(
            ProjectEntity(
                id = projectId,
                name = "Shared Audio Video Project",
                status = ProjectStatus.ACTIVE,
                createdAt = now - 5000L,
                updatedAt = now - 5000L,
                lastOpenedAt = now - 5000L
            )
        )

        // Simulate empty placeholder created on project initialization
        dao.insertTimeline(
            ProjectTimelineEntity(
                id = "tl_init_$projectId",
                projectId = projectId,
                timelineData = "{}",
                version = 1,
                updatedAt = now - 4000L
            )
        )

        val audioRepo = AudioStudioRepository(context, db)
        val videoRepo = VideoEditorRepository(context, db)

        val audioTracks = listOf(
            AudioTrack(
                index = 0,
                name = "Vocal",
                trackType = "vocal",
                clips = listOf(
                    AudioClip(
                        id = "ac_1",
                        mediaAssetId = "asset_a1",
                        localUri = "file:///vocal.wav",
                        displayName = "vocal.wav",
                        trackIndex = 0,
                        timelineStartMs = 0L,
                        clipStartMs = 0L,
                        clipEndMs = 4000L,
                        durationMs = 4000L
                    )
                )
            )
        )
        audioRepo.saveTimeline(projectId, audioTracks)

        // Verify getTimelineForProject returns latest non-empty timeline rather than older "{}"
        val latest = dao.getTimelineForProject(projectId)
        assertNotNull(latest)
        assertEquals("AUDIO_TL_$projectId", latest?.id)

        // Save a Video timeline later on the SAME project
        val videoClips = listOf(
            TimelineClip(
                id = "vc_1",
                mediaAssetId = "asset_v1",
                mediaUri = "file:///clip.mp4",
                displayName = "clip.mp4",
                mediaType = MediaType.VIDEO,
                startTimeMs = 0L,
                endTimeMs = 8000L,
                timelineStartMs = 0L,
                durationMs = 8000L
            )
        )
        videoRepo.saveTimeline(projectId, videoClips)

        // Both Audio and Video timelines must reload their own clips intact
        val reloadedAudio = audioRepo.loadTimeline(projectId)
        assertEquals(1, reloadedAudio.first().clips.size)
        assertEquals("ac_1", reloadedAudio.first().clips.first().id)

        val reloadedVideo = videoRepo.loadTimeline(projectId)
        assertEquals(1, reloadedVideo.size)
        assertEquals("vc_1", reloadedVideo.first().id)
    }

    @Test
    fun zxingQrGenerationWorksWithoutMlKit() {
        val bitMatrix = MultiFormatWriter().encode(
            "https://onecreatorsoft.web.app",
            BarcodeFormat.QR_CODE,
            256,
            256
        )
        assertEquals(256, bitMatrix.width)
        assertEquals(256, bitMatrix.height)
        var darkModules = 0
        for (x in 0 until bitMatrix.width) {
            for (y in 0 until bitMatrix.height) {
                if (bitMatrix[x, y]) darkModules++
            }
        }
        assertTrue("Expected encoded QR modules", darkModules > 500)
    }

    @Test
    fun moshiMasteringAndDspPresetPersistenceWorksAfterDependencyCleanup() = runBlocking {
        val masteringRepo = MasteringRepository(context, db)
        val builtInMastering = MasteringPreset.getBuiltInPresets()
        assertEquals(7, builtInMastering.size)

        for (preset in builtInMastering) {
            val encoded = masteringRepo.encodeConfig(preset.config)
            val decoded = masteringRepo.decodeConfig(encoded)
            assertNotNull("Failed to decode mastering preset ${preset.id}", decoded)
            assertEquals(preset.config, decoded)
        }

        val customConfig = MasteringConfiguration(
            presetId = "custom_check",
            bypassMastering = false,
            masterGainDb = 2.5f,
            warmthEqDb = 1.75f,
            clarityEqDb = -0.5f,
            gentleGlueCompressorEnabled = true,
            compressorThresholdDb = -16.0f,
            compressorRatio = 2.8f,
            normalizeEnabled = true,
            targetRmsDb = -16.5f,
            limiterEnabled = true,
            limiterCeilingDb = -0.8f,
            exportFormat = MasteringExportFormat.WAV_24,
            targetSampleRate = 48000,
            channelMode = ChannelOutputMode.STEREO,
            aacBitrateKbps = 256,
            customFileName = "audit_check"
        )
        val savedEntity = masteringRepo.saveCustomPreset("Audit Custom Master", customConfig)
        val persistedList = masteringRepo.observeCustomPresets().first()
        assertEquals(1, persistedList.size)
        assertEquals(savedEntity.id, persistedList.first().id)
        val restoredConfig = masteringRepo.decodeConfig(persistedList.first().settingsJson)
        assertNotNull(restoredConfig)
        assertEquals(MasteringExportFormat.WAV_24, restoredConfig!!.exportFormat)
        assertEquals(ChannelOutputMode.STEREO, restoredConfig.channelMode)
        assertEquals(256, restoredConfig.aacBitrateKbps)
        assertEquals(2.5f, restoredConfig.masterGainDb, 0.001f)
        assertEquals("Audit Custom Master", restoredConfig.presetId)

        val dspRepo = AudioProcessingRepository(context, db)
        val builtInDsp = VoiceEnhancementPreset.getBuiltInPresets()
        assertEquals(7, builtInDsp.size)
        for (preset in builtInDsp) {
            val encoded = dspRepo.encodeSettings(preset.settings)
            val decoded = dspRepo.decodeSettings(encoded)
            assertNotNull("Failed to decode DSP preset ${preset.id}", decoded)
            assertEquals(preset.settings, decoded)
        }
    }
}
