package com.alaminitbd.onecreatorsoft

import android.content.Context
import android.content.Intent
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.alaminitbd.onecreatorsoft.audio.mastering.ShareIntentResult
import com.alaminitbd.onecreatorsoft.data.AppDatabase
import com.alaminitbd.onecreatorsoft.data.ChordPlacement
import com.alaminitbd.onecreatorsoft.data.ChordPlacementCodec
import com.alaminitbd.onecreatorsoft.data.LyricsDocumentAggregate
import com.alaminitbd.onecreatorsoft.data.LyricsDocumentEntity
import com.alaminitbd.onecreatorsoft.data.LyricsDocumentStatus
import com.alaminitbd.onecreatorsoft.data.LyricsLineEntity
import com.alaminitbd.onecreatorsoft.data.LyricsSectionEntity
import com.alaminitbd.onecreatorsoft.data.LyricsSectionType
import com.alaminitbd.onecreatorsoft.data.LyricsSectionWithLines
import com.alaminitbd.onecreatorsoft.data.LyricsSyncStatus
import com.alaminitbd.onecreatorsoft.data.MIGRATION_1_5
import com.alaminitbd.onecreatorsoft.data.MIGRATION_1_6
import com.alaminitbd.onecreatorsoft.data.MIGRATION_5_6
import com.alaminitbd.onecreatorsoft.data.VocalCueEntity
import com.alaminitbd.onecreatorsoft.data.VocalCueType
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import com.alaminitbd.onecreatorsoft.ui.lyrics.ChordMusicEngine
import com.alaminitbd.onecreatorsoft.ui.lyrics.ChordQuality
import com.alaminitbd.onecreatorsoft.ui.lyrics.CloudLyricsPayload
import com.alaminitbd.onecreatorsoft.ui.lyrics.CloudLyricsRemoteGateway
import com.alaminitbd.onecreatorsoft.ui.lyrics.CloudSyncErrorCode
import com.alaminitbd.onecreatorsoft.ui.lyrics.CloudSyncOutcome
import com.alaminitbd.onecreatorsoft.ui.lyrics.ConflictResolutionStrategy
import com.alaminitbd.onecreatorsoft.ui.lyrics.ExportFormattingOptions
import com.alaminitbd.onecreatorsoft.ui.lyrics.LyricsCloudSyncAdapter
import com.alaminitbd.onecreatorsoft.ui.lyrics.LyricsExportEngine
import com.alaminitbd.onecreatorsoft.ui.lyrics.LyricsRepository
import com.alaminitbd.onecreatorsoft.ui.lyrics.LyricsSortOption
import com.alaminitbd.onecreatorsoft.ui.lyrics.NasheedCategories
import com.alaminitbd.onecreatorsoft.ui.lyrics.TeleprompterMath
import com.alaminitbd.onecreatorsoft.ui.screens.buildHomeTools
import com.google.firebase.firestore.FirebaseFirestoreException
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
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase055LyricsStudioUnitTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    // -------------------------------------------------------------------------
    // 1. LOCAL LYRICS MANAGER: CRUD, UNICODE, SEARCH, SORT, DUPLICATE, TRASH
    // -------------------------------------------------------------------------

    @Test
    fun localLyricsCrudUnicodeSearchSortDuplicateAndSoftDeleteRestore() = runBlocking {
        val adapter = LyricsCloudSyncAdapter(db.lyricsDao(), FakeRemoteGateway("user_1"))
        val repo = LyricsRepository(db.lyricsDao(), adapter)

        val bnSong = repo.createDocument(
            title = "আমার সোনার সুর",
            artistAuthor = "আরিফ",
            language = "bn",
            category = "Song",
            initialLines = listOf("প্রভাতের আলো ভরে মন")
        )
        val arNasheed = repo.createDocument(
            title = "نُورُ السَّمَاءِ",
            artistAuthor = "منشد",
            language = "ar",
            category = "Islamic Nasheed",
            isNasheed = true,
            initialLines = listOf("سُبْحَانَ اللَّهِ وَبِحَمْدِهِ")
        )
        val hiPoem = repo.createDocument(
            title = "नई सुबह की धुन",
            artistAuthor = "रचनाकार",
            language = "hi",
            category = "Poetry",
            initialLines = listOf("मीठे सुरों की बहती धारा")
        )
        val urNaat = repo.createDocument(
            title = "رحمتوں کا نور",
            artistAuthor = "نعت خواں",
            language = "ur",
            category = "Naat",
            isNasheed = true,
            initialLines = listOf("دل میں اُترے سکونِ جان")
        )

        val active = repo.observeActiveDocuments().first()
        assertEquals(4, active.size)

        // Unicode fidelity
        val fetchedBn = repo.getAggregate(bnSong.document.id)!!
        assertEquals("আমার সোনার সুর", fetchedBn.document.title)
        assertEquals("প্রভাতের আলো ভরে মন", fetchedBn.sections[0].lines[0].text)

        val fetchedAr = repo.getAggregate(arNasheed.document.id)!!
        assertEquals("سُبْحَانَ اللَّهِ وَبِحَمْدِهِ", fetchedAr.sections[0].lines[0].text)
        assertTrue(fetchedAr.document.isNasheed)

        // Search & Sort
        val hiSearch = repo.filterAndSort(active, "धुन", null, null, false, LyricsSortOption.TITLE_ASC)
        assertEquals(1, hiSearch.size)
        assertEquals(hiPoem.document.id, hiSearch[0].id)

        val urLangFilter = repo.filterAndSort(active, "", "ur", null, false, LyricsSortOption.UPDATED_DESC)
        assertEquals(1, urLangFilter.size)
        assertEquals(urNaat.document.id, urLangFilter[0].id)

        val sortedByTitle = repo.filterAndSort(active, "", null, null, false, LyricsSortOption.TITLE_ASC)
        assertEquals(4, sortedByTitle.size)

        // Duplicate preserves sections/lines and resets cloud metadata cleanly
        val dup = repo.duplicateDocument(bnSong.document.id)
        assertNotNull(dup)
        assertNotEquals(bnSong.document.id, dup!!.document.id)
        assertTrue(dup.document.title.contains("(Copy)"))
        assertEquals(LyricsSyncStatus.LOCAL_ONLY.code, dup.document.cloudSyncStatus)

        // Soft delete & restore
        repo.softDelete(hiPoem.document.id)
        assertEquals(4, repo.observeActiveDocuments().first().size)
        assertEquals(1, repo.observeDeletedDocuments().first().size)

        repo.restoreFromTrash(hiPoem.document.id)
        assertEquals(5, repo.observeActiveDocuments().first().size)
        assertEquals(0, repo.observeDeletedDocuments().first().size)
    }

    // -------------------------------------------------------------------------
    // 2. VERSE & CHORD EDITOR: 9 QUALITIES, SLASH BASS, TRANSPOSE, DETACHED TEXT
    // -------------------------------------------------------------------------

    @Test
    fun chordParsingLibraryAndNonMutatingSemitoneTranspositionWorkAccurately() {
        val supported = listOf("C", "Am", "G7", "Fmaj7", "Dm7", "Dsus2", "Esus4", "Bdim", "Caug", "G/B")
        supported.forEach { sym ->
            assertNotNull("Failed to parse chord: $sym", ChordMusicEngine.parseChord(sym))
        }

        // Semitone transposition accuracy including slash bass
        assertEquals("D", ChordMusicEngine.transposeChord("C", 2, preferFlats = false))
        assertEquals("Bm", ChordMusicEngine.transposeChord("Am", 2, preferFlats = false))
        assertEquals("A/C#", ChordMusicEngine.transposeChord("G/B", 2, preferFlats = false))
        assertEquals("F", ChordMusicEngine.transposeChord("G", -2, preferFlats = true))

        // Library has guitar & piano voicings
        val results = ChordMusicEngine.searchChordLibrary("Am7", ChordQuality.MINOR_SEVENTH)
        assertTrue(results.isNotEmpty())
        val am7 = results.first { it.symbol == "Am7" }
        assertEquals("x02010", am7.guitarFrets)
        assertEquals(listOf("A", "C", "E", "G"), am7.pianoNotes)

        // Transpose aggregate WITHOUT mutating any lyric line text
        val docId = "song_transpose_1"
        val secId = "sec_1"
        val originalLineText = "Soft golden light across the sky"
        val agg = LyricsDocumentAggregate(
            document = LyricsDocumentEntity(id = docId, title = "Test Song", songKey = "C", originalKey = "C"),
            sections = listOf(
                LyricsSectionWithLines(
                    section = LyricsSectionEntity(id = secId, documentId = docId, title = "Verse 1"),
                    lines = listOf(
                        LyricsLineEntity(
                            id = "l1",
                            documentId = docId,
                            sectionId = secId,
                            text = originalLineText,
                            chordsJson = ChordPlacementCodec.encode(
                                listOf(
                                    ChordPlacement(chordSymbol = "C", charOffset = 0),
                                    ChordPlacement(chordSymbol = "G/B", charOffset = 18)
                                )
                            )
                        )
                    )
                )
            )
        )

        val transposed = ChordMusicEngine.transposeAggregateChords(agg, 2)
        assertEquals("D", transposed.document.songKey)
        assertEquals("C", transposed.document.originalKey)
        assertEquals(originalLineText, transposed.sections[0].lines[0].text)
        val newChords = ChordPlacementCodec.decode(transposed.sections[0].lines[0].chordsJson)
        assertEquals(listOf("D", "A/C#"), newChords.map { it.chordSymbol })
    }

    // -------------------------------------------------------------------------
    // 3. ISLAMIC NASHEED STUDIO: RTL, DIACRITICS, TRANSLATION/TRANSLITERATION
    // -------------------------------------------------------------------------

    @Test
    fun nasheedStudioPreservesArabicDiacriticsRtlFlagsAndBilingualFields() = runBlocking {
        assertTrue(LyricsExportEngine.isRtlLanguage("ar"))
        assertTrue(LyricsExportEngine.isRtlLanguage("ur"))
        assertFalse(LyricsExportEngine.isRtlLanguage("bn"))
        assertFalse(LyricsExportEngine.isRtlLanguage("en"))
        assertFalse(LyricsExportEngine.isRtlLanguage("hi"))

        assertTrue(NasheedCategories.isNasheedCategory("Islamic Nasheed"))
        assertTrue(NasheedCategories.isNasheedCategory("Hamd"))
        assertTrue(NasheedCategories.isNasheedCategory("Naat"))

        val adapter = LyricsCloudSyncAdapter(db.lyricsDao(), FakeRemoteGateway("u1"))
        val repo = LyricsRepository(db.lyricsDao(), adapter)
        val doc = repo.createDocument(
            title = "طَلَعَ الْبَدْرُ",
            language = "ar",
            category = "Naat",
            isNasheed = true
        )
        val sec = doc.sections.first()
        val updated = doc.copy(
            sections = listOf(
                sec.copy(
                    section = sec.section.copy(
                        translation = "Peaceful light shines over the horizon",
                        transliteration = "Tala'a al-badru"
                    ),
                    lines = listOf(
                        sec.lines.first().copy(
                            text = "سُبْحَانَ اللَّهِ الْعَظِيمِ",
                            translation = "Glory be to God, the Almighty",
                            transliteration = "Subhanallahi al-Adheem"
                        )
                    )
                )
            )
        )
        repo.saveAggregate(updated)

        val loaded = repo.getAggregate(doc.document.id)!!
        assertEquals("سُبْحَانَ اللَّهِ الْعَظِيمِ", loaded.sections[0].lines[0].text)
        assertEquals("Glory be to God, the Almighty", loaded.sections[0].lines[0].translation)
        assertEquals("Subhanallahi al-Adheem", loaded.sections[0].lines[0].transliteration)
    }

    // -------------------------------------------------------------------------
    // 4. TELEPROMPTER MATH & POSITION PERSISTENCE
    // -------------------------------------------------------------------------

    @Test
    fun teleprompterMathAndPositionPersistenceWorkAccurately() = runBlocking {
        // 60px/s over 500ms = 30px (clamped cleanly at 0.1s per step inside frame loop)
        val step1 = TeleprompterMath.computeFrameDeltaPx(60f, 50_000_000L)
        assertEquals(3.0f, step1, 0.05f)

        val frac = TeleprompterMath.computeProgressFraction(250, 1000)
        assertEquals(0.25f, frac, 0.001f)
        assertEquals(250, TeleprompterMath.computeScrollValueFromFraction(frac, 1000))

        val repo = LyricsRepository(db.lyricsDao(), LyricsCloudSyncAdapter(db.lyricsDao(), FakeRemoteGateway("u1")))
        val doc = repo.createDocument(title = "Stage Song")
        val secId = doc.sections.first().section.id
        repo.saveTeleprompterPosition(doc.document.id, 0.62f, secId)

        val reloaded = repo.getAggregate(doc.document.id)!!
        assertEquals(0.62f, reloaded.document.lastScrollPosition, 0.001f)
        assertEquals(secId, reloaded.document.lastSectionId)
    }

    // -------------------------------------------------------------------------
    // 5. EXPORT & IMPORT (TXT, JSON BACKUP + MALFORMED REJECTION, PDF, SHARE)
    // -------------------------------------------------------------------------

    @Test
    fun exportTxtJsonPdfAndFileProviderShareWorkAndRejectMalformedJson() {
        val docId = "exp_song_1"
        val secId = "exp_sec_1"
        val agg = LyricsDocumentAggregate(
            document = LyricsDocumentEntity(
                id = docId,
                title = "Peaceful Nasheed",
                artistAuthor = "Studio Creator",
                language = "ar",
                category = "Islamic Nasheed",
                isNasheed = true,
                songKey = "Dm",
                capo = 2
            ),
            sections = listOf(
                LyricsSectionWithLines(
                    section = LyricsSectionEntity(
                        id = secId,
                        documentId = docId,
                        sectionType = LyricsSectionType.CHORUS.code,
                        title = "Chorus",
                        vocalNote = "Keep steady breath",
                        transitionInstruction = "Soft fade into Verse"
                    ),
                    lines = listOf(
                        LyricsLineEntity(
                            id = "exp_l1",
                            documentId = docId,
                            sectionId = secId,
                            text = "اَلْحَمْدُ لِلّٰهِ رَبِّ الْعَالَمِيْنَ",
                            translation = "All praise belongs to God",
                            chordsJson = ChordPlacementCodec.encode(
                                listOf(ChordPlacement(chordSymbol = "Dm", charOffset = 0))
                            )
                        )
                    )
                )
            ),
            vocalCues = listOf(
                VocalCueEntity(documentId = docId, sectionId = secId, cueType = VocalCueType.BREATH.code, label = "Deep breath before Chorus")
            )
        )

        // TXT output preserves sections, chords, author, cues, translation
        val txt = LyricsExportEngine.formatAsPlainText(agg, ExportFormattingOptions())
        assertTrue(txt.contains("Peaceful Nasheed"))
        assertTrue(txt.contains("Author: Studio Creator"))
        assertTrue(txt.contains("[Chorus]"))
        assertTrue(txt.contains("Dm"))
        assertTrue(txt.contains("اَلْحَمْدُ لِلّٰهِ رَبِّ الْعَالَمِيْنَ"))

        // JSON backup roundtrip
        val json = LyricsExportEngine.exportBackupJson(listOf(agg))
        val parsedOk = LyricsExportEngine.parseBackupJson(json)
        assertTrue(parsedOk.isSuccess)
        val restored = parsedOk.getOrThrow().single()
        assertEquals("Peaceful Nasheed", restored.document.title)
        assertEquals("Dm", restored.document.songKey)
        assertEquals(2, restored.document.capo)
        assertEquals("اَلْحَمْدُ لِلّٰهِ رَبِّ الْعَالَمِيْنَ", restored.sections[0].lines[0].text)

        // Malformed JSON rejected safely
        assertTrue(LyricsExportEngine.parseBackupJson("not json").isFailure)
        assertTrue(LyricsExportEngine.parseBackupJson("{}").isFailure)
        assertTrue(LyricsExportEngine.parseBackupJson("""{"documents": []}""").isFailure)

        // PDF generation produces real non-empty %PDF output and flags RTL correctly
        val pdfResult = LyricsExportEngine.exportPdfFile(context, agg)
        assertTrue("PDF generation failed: ${pdfResult.exceptionOrNull()?.message}", pdfResult.isSuccess)
        val pdfInfo = pdfResult.getOrThrow()
        assertTrue(pdfInfo.isRtl)
        assertTrue(pdfInfo.file.exists())
        assertTrue(pdfInfo.file.length() > 100L)

        // FileProvider share intent builds valid ACTION_SEND with READ permission flag
        val share = LyricsExportEngine.buildShareFileIntent(
            context = context,
            file = pdfInfo.file,
            mimeType = "application/pdf",
            subjectTitle = agg.document.title,
            chooserTitle = "Share"
        )
        assertTrue(share is ShareIntentResult.Ready)
        val ready = share as ShareIntentResult.Ready
        assertEquals(Intent.ACTION_SEND, ready.shareIntent.action)
        assertTrue((ready.shareIntent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)
    }

    // -------------------------------------------------------------------------
    // 6. DATABASE V5 -> V6 AND V1 -> V6 MIGRATION DATA PRESERVATION
    // -------------------------------------------------------------------------

    @Test
    fun databaseMigrationV5ToV6AndV1ToV6PreservesAllExistingRecords() {
        val dbFile1 = File(context.cacheDir, "v1_to_v6_${UUID.randomUUID()}.db")
        val dbV1 = openRawDatabaseAtVersion(dbFile1, 1) { sqlDb ->
            sqlDb.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `scripts` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `title` TEXT NOT NULL,
                    `content` TEXT NOT NULL,
                    `folder` TEXT NOT NULL,
                    `platform` TEXT NOT NULL,
                    `createdAt` INTEGER NOT NULL,
                    `updatedAt` INTEGER NOT NULL
                )
                """.trimIndent()
            )
        }
        dbV1.execSQL(
            """
            INSERT INTO `scripts` (`id`, `title`, `content`, `folder`, `platform`, `createdAt`, `updatedAt`)
            VALUES (77, 'V1 Legacy Script', 'Preserved V1 content', 'General', 'YouTube', 1000, 1000)
            """.trimIndent()
        )
        MIGRATION_1_5.migrate(dbV1)
        dbV1.execSQL(
            """
            INSERT INTO `projects` (`id`, `name`, `description`, `projectType`, `createdAt`, `updatedAt`, `lastOpenedAt`, `status`, `isFavorite`, `language`, `metadata`)
            VALUES ('p_v5', 'V5 Project', 'Existing V5 project', 'audio', 5000, 5000, 5000, 'ACTIVE', 1, 'bn', '{}')
            """.trimIndent()
        )
        // Migrate V5 -> V6
        MIGRATION_5_6.migrate(dbV1)

        // Confirm V1 & V5 rows intact
        val c1 = dbV1.query("SELECT title FROM scripts WHERE id = 77")
        assertTrue(c1.moveToFirst())
        assertEquals("V1 Legacy Script", c1.getString(0))
        c1.close()

        val c5 = dbV1.query("SELECT name FROM projects WHERE id = 'p_v5'")
        assertTrue(c5.moveToFirst())
        assertEquals("V5 Project", c5.getString(0))
        c5.close()

        // Confirm all 5 new V6 tables exist
        val tables = mutableListOf<String>()
        val tCur = dbV1.query("SELECT name FROM sqlite_master WHERE type='table'")
        while (tCur.moveToNext()) tables.add(tCur.getString(0))
        tCur.close()
        assertTrue(tables.containsAll(listOf("lyrics_documents", "lyrics_sections", "lyrics_lines", "lyrics_vocal_cues", "lyrics_practice_notes")))

        dbV1.close()
        dbFile1.delete()

        // Also test direct MIGRATION_1_6
        val dbFile2 = File(context.cacheDir, "direct_v1_v6_${UUID.randomUUID()}.db")
        val dbDirect = openRawDatabaseAtVersion(dbFile2, 1) { sqlDb ->
            sqlDb.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `scripts` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `title` TEXT NOT NULL,
                    `content` TEXT NOT NULL,
                    `folder` TEXT NOT NULL,
                    `platform` TEXT NOT NULL,
                    `createdAt` INTEGER NOT NULL,
                    `updatedAt` INTEGER NOT NULL
                )
                """.trimIndent()
            )
        }
        dbDirect.execSQL("INSERT INTO `scripts` VALUES (88, 'Direct V1->V6', 'Text', 'General', 'YouTube', 1000, 1000)")
        MIGRATION_1_6.migrate(dbDirect)
        val cDirect = dbDirect.query("SELECT title FROM scripts WHERE id = 88")
        assertTrue(cDirect.moveToFirst())
        assertEquals("Direct V1->V6", cDirect.getString(0))
        cDirect.close()
        dbDirect.close()
        dbFile2.delete()
    }

    // -------------------------------------------------------------------------
    // 7. CLOUD SYNC ADAPTER: AUTH, OFFLINE QUEUE, CONFLICT, RETRY, PERMISSION_DENIED
    // -------------------------------------------------------------------------

    @Test
    fun cloudSyncAdapterHandlesAuthConflictOfflineRetryAndPermissionDenied() = runBlocking {
        // Unauthenticated fails safely
        val noAuthGateway = FakeRemoteGateway(uid = null)
        val noAuthAdapter = LyricsCloudSyncAdapter(db.lyricsDao(), noAuthGateway) { true }
        val repo = LyricsRepository(db.lyricsDao(), noAuthAdapter)
        val doc = repo.createDocument("Cloud Song")

        val noAuthOutcome = noAuthAdapter.syncDocument(doc.document.id)
        assertTrue(noAuthOutcome is CloudSyncOutcome.Failure)
        assertEquals(CloudSyncErrorCode.UNAUTHENTICATED, (noAuthOutcome as CloudSyncOutcome.Failure).code)

        // Offline queues cleanly without crash
        val fakeGateway = FakeRemoteGateway(uid = "user_abc")
        var onlineFlag = false
        val offlineAdapter = LyricsCloudSyncAdapter(db.lyricsDao(), fakeGateway) { onlineFlag }
        val offlineOutcome = offlineAdapter.syncDocument(doc.document.id)
        assertTrue(offlineOutcome is CloudSyncOutcome.Failure)
        assertEquals(CloudSyncErrorCode.OFFLINE_OR_UNAVAILABLE, (offlineOutcome as CloudSyncOutcome.Failure).code)
        assertEquals(LyricsSyncStatus.PENDING_SYNC.code, db.lyricsDao().getDocumentById(doc.document.id)!!.cloudSyncStatus)

        // Come back online and retry pending
        onlineFlag = true
        val retryOutcomes = offlineAdapter.retryFailedAndPending()
        assertEquals(1, retryOutcomes.size)
        assertTrue(retryOutcomes[0] is CloudSyncOutcome.Success)
        assertEquals(LyricsSyncStatus.SYNCED.code, db.lyricsDao().getDocumentById(doc.document.id)!!.cloudSyncStatus)

        // Remote advances -> conflict detection & resolution
        val existingRemote = fakeGateway.store["user_abc:${doc.document.id}"]!!
        fakeGateway.store["user_abc:${doc.document.id}"] = existingRemote.copy(
            cloudVersion = existingRemote.cloudVersion + 3L,
            title = "Edited Elsewhere",
            contentHash = "different_hash"
        )
        val conflictOutcome = offlineAdapter.syncDocument(doc.document.id)
        assertTrue(conflictOutcome is CloudSyncOutcome.Conflict)

        val resolvedKeepCloud = offlineAdapter.resolveConflict(
            doc.document.id,
            ConflictResolutionStrategy.KEEP_CLOUD_OVERWRITE_LOCAL
        )
        assertTrue(resolvedKeepCloud is CloudSyncOutcome.Success)
        assertEquals("Edited Elsewhere", db.lyricsDao().getDocumentById(doc.document.id)!!.title)

        // PERMISSION_DENIED maps gracefully without crashing or corrupting Room
        fakeGateway.throwPermissionDenied = true
        val permDenied = offlineAdapter.syncDocument(doc.document.id)
        assertTrue(permDenied is CloudSyncOutcome.Failure)
        val permFail = permDenied as CloudSyncOutcome.Failure
        assertEquals(CloudSyncErrorCode.PERMISSION_DENIED, permFail.code)
        assertTrue(permFail.permissionRuleBlocked)
        assertEquals("Edited Elsewhere", db.lyricsDao().getDocumentById(doc.document.id)!!.title)
    }

    // -------------------------------------------------------------------------
    // 8. 5-LANGUAGE LOCALIZATION & NAVIGATION CATALOG
    // -------------------------------------------------------------------------

    @Test
    fun allPhase055StringsAndNavigationToolsExistAcrossFiveLanguages() {
        val keys = listOf(
            "lyrics_studio_title", "lyrics_studio_subtitle", "lyrics_tab_my_lyrics",
            "lyrics_tab_cloud", "lyrics_tab_chords", "lyrics_tab_nasheed",
            "lyrics_tab_teleprompter", "lyrics_tab_vocal_guide", "lyrics_tab_export",
            "lyrics_new_document", "lyrics_new_nasheed", "lyrics_import_txt",
            "lyrics_import_json", "lyrics_search_hint", "lyrics_sort_updated",
            "lyrics_sort_created", "lyrics_sort_title", "lyrics_filter_all_langs",
            "lyrics_favorites_only", "lyrics_recent_label", "lyrics_trash_btn",
            "lyrics_trash_title", "lyrics_trash_empty", "lyrics_restore_action",
            "lyrics_delete_forever", "lyrics_duplicate_action", "lyrics_autosave_saved",
            "lyrics_autosave_saving", "lyrics_autosave_dirty", "lyrics_status_draft",
            "lyrics_status_published", "lyrics_field_title", "lyrics_field_artist",
            "lyrics_field_category", "lyrics_field_language", "lyrics_field_description",
            "lyrics_empty_list", "lyrics_cloud_title", "lyrics_cloud_sync_now",
            "lyrics_cloud_pull_all", "lyrics_cloud_retry_all", "lyrics_cloud_signed_out",
            "lyrics_cloud_status_local", "lyrics_cloud_status_pending",
            "lyrics_cloud_status_synced", "lyrics_cloud_status_error",
            "lyrics_cloud_status_conflict", "lyrics_cloud_conflict_title",
            "lyrics_cloud_keep_local", "lyrics_cloud_keep_cloud",
            "lyrics_cloud_rules_notice_title", "lyrics_cloud_rules_notice_body",
            "lyrics_cloud_view_rules", "lyrics_song_key_label", "lyrics_original_key_label",
            "lyrics_capo_label", "lyrics_transpose_down", "lyrics_transpose_up",
            "lyrics_add_section", "lyrics_add_line", "lyrics_move_up", "lyrics_move_down",
            "lyrics_add_chord", "lyrics_chord_library_title", "lyrics_chord_search_hint",
            "lyrics_chord_offset_label", "lyrics_guitar_voicing", "lyrics_piano_notes",
            "lyrics_arrangement_preview", "lyrics_chords_detached_note",
            "lyrics_nasheed_title", "lyrics_nasheed_disclaimer", "lyrics_translation_label",
            "lyrics_transliteration_label", "lyrics_add_custom_category", "lyrics_rtl_active",
            "lyrics_prompter_start", "lyrics_prompter_pause", "lyrics_prompter_resume",
            "lyrics_prompter_stop", "lyrics_prompter_restart", "lyrics_prompter_fullscreen",
            "lyrics_prompter_exit_fullscreen", "lyrics_prompter_font_size",
            "lyrics_prompter_line_spacing", "lyrics_prompter_speed",
            "lyrics_prompter_margins", "lyrics_prompter_high_contrast",
            "lyrics_prompter_section_jump", "lyrics_vocal_cues_title",
            "lyrics_vocal_presets_label", "lyrics_vocal_transition_label",
            "lyrics_vocal_section_note_label", "lyrics_tts_title", "lyrics_tts_play",
            "lyrics_tts_speed", "lyrics_practice_rec_title", "lyrics_practice_rec_start",
            "lyrics_practice_rec_permission_needed", "lyrics_practice_notes_title",
            "lyrics_practice_note_hint", "lyrics_export_preview_title",
            "lyrics_export_include_author", "lyrics_export_include_date",
            "lyrics_export_include_chords", "lyrics_export_include_cues",
            "lyrics_export_include_trans", "lyrics_export_txt", "lyrics_export_pdf",
            "lyrics_export_json_one", "lyrics_export_json_all", "lyrics_share_txt",
            "lyrics_share_pdf", "lyrics_pdf_glyph_warning"
        )

        for (lang in AppLanguage.entries) {
            for (k in keys) {
                val resolved = Strings.get(lang, k)
                assertTrue("Blank string for $k in $lang", resolved.isNotBlank())
                assertNotEquals("Unresolved key fallback for $k in $lang", k, resolved)
            }
            val tools = buildHomeTools(lang).associateBy { it.id }
            val studioTool = tools["lyrics_vocal_studio"]
            assertNotNull("Missing lyrics_vocal_studio in buildHomeTools($lang)", studioTool)
            assertFalse(studioTool!!.isSoon)
        }
    }

    private fun openRawDatabaseAtVersion(
        dbFile: File,
        version: Int,
        onCreateBlock: (SupportSQLiteDatabase) -> Unit
    ): SupportSQLiteDatabase {
        if (dbFile.exists()) dbFile.delete()
        val config = androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbFile.name)
            .callback(object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(version) {
                override fun onCreate(db: SupportSQLiteDatabase) = onCreateBlock(db)
                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
            })
            .build()
        return FrameworkSQLiteOpenHelperFactory().create(config).writableDatabase
    }

    private class FakeRemoteGateway(var uid: String?) : CloudLyricsRemoteGateway {
        val store = linkedMapOf<String, CloudLyricsPayload>()
        var throwPermissionDenied: Boolean = false

        override fun currentAuthenticatedUid(): String? = uid

        override suspend fun fetchDocument(uid: String, docId: String): CloudLyricsPayload? {
            if (throwPermissionDenied) {
                throw FirebaseFirestoreException("PERMISSION_DENIED", FirebaseFirestoreException.Code.PERMISSION_DENIED)
            }
            return store["$uid:$docId"]
        }

        override suspend fun upsertDocument(uid: String, payload: CloudLyricsPayload): Result<Long> {
            if (throwPermissionDenied) {
                return Result.failure(
                    FirebaseFirestoreException("PERMISSION_DENIED", FirebaseFirestoreException.Code.PERMISSION_DENIED)
                )
            }
            store["$uid:${payload.documentId}"] = payload
            return Result.success(payload.cloudVersion)
        }

        override suspend fun listDocuments(uid: String): Result<List<CloudLyricsPayload>> {
            if (throwPermissionDenied) {
                return Result.failure(
                    FirebaseFirestoreException("PERMISSION_DENIED", FirebaseFirestoreException.Code.PERMISSION_DENIED)
                )
            }
            return Result.success(store.filterKeys { it.startsWith("$uid:") }.values.toList())
        }

        override suspend fun deleteDocument(uid: String, docId: String): Result<Unit> {
            store.remove("$uid:$docId")
            return Result.success(Unit)
        }
    }
}
