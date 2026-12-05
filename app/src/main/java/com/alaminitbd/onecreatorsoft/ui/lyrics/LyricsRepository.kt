package com.alaminitbd.onecreatorsoft.ui.lyrics

import android.content.Context
import android.net.Uri
import com.alaminitbd.onecreatorsoft.data.ChordPlacement
import com.alaminitbd.onecreatorsoft.data.ChordPlacementCodec
import com.alaminitbd.onecreatorsoft.data.LyricsDao
import com.alaminitbd.onecreatorsoft.data.LyricsDocumentAggregate
import com.alaminitbd.onecreatorsoft.data.LyricsDocumentEntity
import com.alaminitbd.onecreatorsoft.data.LyricsDocumentStatus
import com.alaminitbd.onecreatorsoft.data.LyricsLineEntity
import com.alaminitbd.onecreatorsoft.data.LyricsPracticeNoteEntity
import com.alaminitbd.onecreatorsoft.data.LyricsSectionEntity
import com.alaminitbd.onecreatorsoft.data.LyricsSectionType
import com.alaminitbd.onecreatorsoft.data.LyricsSectionWithLines
import com.alaminitbd.onecreatorsoft.data.LyricsSyncStatus
import com.alaminitbd.onecreatorsoft.data.VocalCueEntity
import com.alaminitbd.onecreatorsoft.data.VocalCueType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.UUID

enum class LyricsSortOption {
    UPDATED_DESC,
    CREATED_DESC,
    TITLE_ASC
}

object NasheedCategories {
    val DEFAULTS = listOf(
        "Islamic Nasheed",
        "Hamd",
        "Naat",
        "Dua",
        "Islamic Poetry",
        "Other"
    )

    fun isNasheedCategory(category: String): Boolean {
        return category in DEFAULTS && category != "Other"
    }
}

class LyricsRepository(
    private val lyricsDao: LyricsDao,
    val cloudSyncAdapter: LyricsCloudSyncAdapter
) {
    companion object {
        const val MAX_TXT_IMPORT_BYTES = 2 * 1024 * 1024 // 2 MB cap
    }

    fun observeActiveDocuments(): Flow<List<LyricsDocumentEntity>> = lyricsDao.observeActiveDocuments()
    fun observeDeletedDocuments(): Flow<List<LyricsDocumentEntity>> = lyricsDao.observeDeletedDocuments()
    fun observeFavoriteDocuments(): Flow<List<LyricsDocumentEntity>> = lyricsDao.observeFavoriteDocuments()
    fun observeRecentDocuments(limit: Int = 10): Flow<List<LyricsDocumentEntity>> = lyricsDao.observeRecentDocuments(limit)
    fun observeNasheedDocuments(): Flow<List<LyricsDocumentEntity>> = lyricsDao.observeNasheedDocuments()

    suspend fun loadActivePage(limit: Int, offset: Int): List<LyricsDocumentEntity> =
        lyricsDao.getActiveDocumentsPaged(limit, offset)

    suspend fun getAggregate(documentId: String): LyricsDocumentAggregate? =
        lyricsDao.getDocumentAggregate(documentId)

    suspend fun markOpened(documentId: String) {
        lyricsDao.markOpened(documentId, System.currentTimeMillis())
    }

    suspend fun saveAggregate(aggregate: LyricsDocumentAggregate) {
        val derivedFlat = buildFlatLyricsFromSections(aggregate.sections).ifBlank {
            aggregate.document.lyricsContent
        }
        val nextSyncStatus = when (aggregate.document.cloudSyncStatus) {
            LyricsSyncStatus.SYNCED.code -> LyricsSyncStatus.PENDING_SYNC.code
            else -> aggregate.document.cloudSyncStatus
        }
        val normalizedDoc = aggregate.document.copy(
            lyricsContent = derivedFlat,
            isNasheed = aggregate.document.isNasheed || NasheedCategories.isNasheedCategory(aggregate.document.category),
            cloudSyncStatus = nextSyncStatus,
            updatedAt = System.currentTimeMillis()
        )
        lyricsDao.saveDocumentAggregate(aggregate.copy(document = normalizedDoc))
    }

    suspend fun createDocument(
        title: String,
        artistAuthor: String = "",
        language: String = "bn",
        category: String = "Song",
        isNasheed: Boolean = false,
        initialLines: List<String> = listOf("")
    ): LyricsDocumentAggregate {
        val now = System.currentTimeMillis()
        val docId = UUID.randomUUID().toString()
        val secId = UUID.randomUUID().toString()
        val lines = initialLines.ifEmpty { listOf("") }.mapIndexed { idx, lineText ->
            LyricsLineEntity(
                id = UUID.randomUUID().toString(),
                documentId = docId,
                sectionId = secId,
                sortOrder = idx,
                text = lineText
            )
        }
        val section = LyricsSectionEntity(
            id = secId,
            documentId = docId,
            sectionType = LyricsSectionType.VERSE.code,
            title = "Verse 1",
            sortOrder = 0
        )
        val doc = LyricsDocumentEntity(
            id = docId,
            title = title.trim().ifBlank { "Untitled Lyrics" },
            artistAuthor = artistAuthor.trim(),
            language = language,
            category = category.trim().ifBlank { if (isNasheed) "Islamic Nasheed" else "Song" },
            isNasheed = isNasheed || NasheedCategories.isNasheedCategory(category),
            lyricsContent = initialLines.joinToString("\n"),
            status = LyricsDocumentStatus.DRAFT.code,
            lastOpenedAt = now,
            createdAt = now,
            updatedAt = now
        )
        val aggregate = LyricsDocumentAggregate(
            document = doc,
            sections = listOf(LyricsSectionWithLines(section, lines))
        )
        lyricsDao.saveDocumentAggregate(aggregate)
        return aggregate
    }

    suspend fun duplicateDocument(sourceId: String, copySuffix: String = "Copy"): LyricsDocumentAggregate? {
        val original = lyricsDao.getDocumentAggregate(sourceId) ?: return null
        val now = System.currentTimeMillis()
        val newDocId = UUID.randomUUID().toString()
        val sectionIdMap = mutableMapOf<String, String>()
        val lineIdMap = mutableMapOf<String, String>()

        val newSections = original.sections.map { swl ->
            val newSecId = UUID.randomUUID().toString()
            sectionIdMap[swl.section.id] = newSecId
            val newLines = swl.lines.map { line ->
                val newLineId = UUID.randomUUID().toString()
                lineIdMap[line.id] = newLineId
                line.copy(id = newLineId, documentId = newDocId, sectionId = newSecId)
            }
            LyricsSectionWithLines(
                section = swl.section.copy(id = newSecId, documentId = newDocId),
                lines = newLines
            )
        }

        val newCues = original.vocalCues.map { cue ->
            cue.copy(
                id = UUID.randomUUID().toString(),
                documentId = newDocId,
                sectionId = cue.sectionId?.let { sectionIdMap[it] },
                lineId = cue.lineId?.let { lineIdMap[it] },
                createdAt = now
            )
        }

        val newDoc = original.document.copy(
            id = newDocId,
            title = "${original.document.title} ($copySuffix)",
            status = LyricsDocumentStatus.DRAFT.code,
            cloudSyncStatus = LyricsSyncStatus.LOCAL_ONLY.code,
            lastSyncedAt = null,
            cloudVersion = 0L,
            syncErrorMessage = null,
            lastOpenedAt = now,
            isDeleted = false,
            deletedAt = null,
            createdAt = now,
            updatedAt = now
        )

        val copy = LyricsDocumentAggregate(
            document = newDoc,
            sections = newSections,
            vocalCues = newCues
        )
        lyricsDao.saveDocumentAggregate(copy)
        return copy
    }

    suspend fun toggleFavorite(documentId: String, currentValue: Boolean) {
        lyricsDao.setFavorite(documentId, !currentValue, System.currentTimeMillis())
    }

    suspend fun softDelete(documentId: String) {
        lyricsDao.softDeleteDocument(documentId, System.currentTimeMillis())
    }

    suspend fun restoreFromTrash(documentId: String) {
        lyricsDao.restoreDocument(documentId, System.currentTimeMillis())
    }

    suspend fun hardDelete(documentId: String) {
        lyricsDao.hardDeleteDocument(documentId)
    }

    suspend fun saveTeleprompterPosition(documentId: String, position: Float, sectionId: String?) {
        lyricsDao.updateTeleprompterPosition(documentId, position.coerceIn(0f, 1f), sectionId)
    }

    suspend fun addPracticeNote(note: LyricsPracticeNoteEntity) {
        lyricsDao.upsertPracticeNote(note)
    }

    suspend fun deletePracticeNote(noteId: String) {
        lyricsDao.deletePracticeNoteById(noteId)
    }

    suspend fun importTxtFromUri(context: Context, uri: Uri, defaultTitle: String): Result<LyricsDocumentAggregate> =
        withContext(Dispatchers.IO) {
            try {
                val rawBytes = context.contentResolver.openInputStream(uri)?.use { stream ->
                    val buffer = ByteArray(8192)
                    val out = ByteArrayOutputStream()
                    var total = 0
                    while (true) {
                        val read = stream.read(buffer)
                        if (read == -1) break
                        total += read
                        if (total > MAX_TXT_IMPORT_BYTES) {
                            return@withContext Result.failure(IllegalArgumentException("Text file exceeds 2 MB safety limit"))
                        }
                        out.write(buffer, 0, read)
                    }
                    out.toByteArray()
                } ?: return@withContext Result.failure(IllegalStateException("Cannot open selected text file"))

                val rawText = String(rawBytes, StandardCharsets.UTF_8)
                    .removePrefix("\uFEFF")
                    .replace("\r\n", "\n")
                    .trim()

                if (rawText.isBlank()) {
                    return@withContext Result.failure(IllegalArgumentException("Imported text file is empty"))
                }

                val lang = detectLanguageCode(rawText)
                val parsedSections = parsePlainTextIntoSections(rawText)
                val docId = UUID.randomUUID().toString()
                val now = System.currentTimeMillis()
                val materializedSections = parsedSections.mapIndexed { sIdx, (secTitle, secType, lineList) ->
                    val secId = UUID.randomUUID().toString()
                    val sec = LyricsSectionEntity(
                        id = secId,
                        documentId = docId,
                        sectionType = secType.code,
                        title = secTitle,
                        sortOrder = sIdx
                    )
                    val lines = lineList.mapIndexed { lIdx, txt ->
                        LyricsLineEntity(
                            id = UUID.randomUUID().toString(),
                            documentId = docId,
                            sectionId = secId,
                            sortOrder = lIdx,
                            text = txt
                        )
                    }
                    LyricsSectionWithLines(sec, lines)
                }

                val doc = LyricsDocumentEntity(
                    id = docId,
                    title = defaultTitle.ifBlank { "Imported Lyrics" },
                    language = lang,
                    category = "Song",
                    lyricsContent = rawText,
                    lastOpenedAt = now,
                    createdAt = now,
                    updatedAt = now
                )
                val aggregate = LyricsDocumentAggregate(document = doc, sections = materializedSections)
                lyricsDao.saveDocumentAggregate(aggregate)
                Result.success(aggregate)
            } catch (t: Throwable) {
                Result.failure(t)
            }
        }

    suspend fun seedInitialSamplesIfEmpty() {
        if (lyricsDao.countActiveDocuments() > 0) return
        val now = System.currentTimeMillis()

        // Original creative song sample with chord placements
        val songId = UUID.randomUUID().toString()
        val verseId = UUID.randomUUID().toString()
        val chorusId = UUID.randomUUID().toString()
        val songAggregate = LyricsDocumentAggregate(
            document = LyricsDocumentEntity(
                id = songId,
                title = "Morning Horizon (Sample Arrangement)",
                artistAuthor = "AR Creator Studio",
                language = "en",
                category = "Song",
                isNasheed = false,
                description = "Sample creator song arrangement with editable verses, chords, and vocal cues.",
                songKey = "C",
                originalKey = "C",
                capo = 0,
                status = LyricsDocumentStatus.DRAFT.code,
                lastOpenedAt = now,
                createdAt = now,
                updatedAt = now
            ),
            sections = listOf(
                LyricsSectionWithLines(
                    section = LyricsSectionEntity(
                        id = verseId,
                        documentId = songId,
                        sectionType = LyricsSectionType.VERSE.code,
                        title = "Verse 1",
                        sortOrder = 0,
                        vocalNote = "Start gently on breath support",
                        transitionInstruction = "Build warmth toward Chorus"
                    ),
                    lines = listOf(
                        LyricsLineEntity(
                            id = UUID.randomUUID().toString(),
                            documentId = songId,
                            sectionId = verseId,
                            sortOrder = 0,
                            text = "Soft golden light across the quiet sky",
                            chordsJson = ChordPlacementCodec.encode(
                                listOf(
                                    ChordPlacement(chordSymbol = "C", charOffset = 0),
                                    ChordPlacement(chordSymbol = "G", charOffset = 20)
                                )
                            )
                        ),
                        LyricsLineEntity(
                            id = UUID.randomUUID().toString(),
                            documentId = songId,
                            sectionId = verseId,
                            sortOrder = 1,
                            text = "Every small step finds a brighter melody",
                            chordsJson = ChordPlacementCodec.encode(
                                listOf(
                                    ChordPlacement(chordSymbol = "Am", charOffset = 0),
                                    ChordPlacement(chordSymbol = "F", charOffset = 24)
                                )
                            )
                        )
                    )
                ),
                LyricsSectionWithLines(
                    section = LyricsSectionEntity(
                        id = chorusId,
                        documentId = songId,
                        sectionType = LyricsSectionType.CHORUS.code,
                        title = "Chorus",
                        sortOrder = 1,
                        vocalNote = "Open resonance, sustained final phrase"
                    ),
                    lines = listOf(
                        LyricsLineEntity(
                            id = UUID.randomUUID().toString(),
                            documentId = songId,
                            sectionId = chorusId,
                            sortOrder = 0,
                            text = "Sing with heart until the echoes rise",
                            chordsJson = ChordPlacementCodec.encode(
                                listOf(
                                    ChordPlacement(chordSymbol = "F", charOffset = 0),
                                    ChordPlacement(chordSymbol = "G", charOffset = 18),
                                    ChordPlacement(chordSymbol = "C", charOffset = 31)
                                )
                            )
                        )
                    )
                )
            ),
            vocalCues = listOf(
                VocalCueEntity(
                    documentId = songId,
                    sectionId = verseId,
                    cueType = VocalCueType.DYNAMIC.code,
                    label = "Start softly",
                    sortOrder = 0
                ),
                VocalCueEntity(
                    documentId = songId,
                    sectionId = chorusId,
                    cueType = VocalCueType.TRANSITION.code,
                    label = "Increase vocal intensity",
                    sortOrder = 1
                )
            )
        )
        saveAggregate(songAggregate)

        // Original Bangla/Arabic Nasheed studio workspace template (clearly non-attributed organizational template)
        val nasheedId = UUID.randomUUID().toString()
        val nasheedSecId = UUID.randomUUID().toString()
        val nasheedAggregate = LyricsDocumentAggregate(
            document = LyricsDocumentEntity(
                id = nasheedId,
                title = "নূর-এ-রহমত (নমুনা নাশিদ)",
                artistAuthor = "Studio Template",
                language = "bn",
                category = "Islamic Nasheed",
                isNasheed = true,
                description = "Sample Nasheed template with translation and transliteration fields for vocal arrangement.",
                songKey = "Dm",
                originalKey = "Dm",
                status = LyricsDocumentStatus.DRAFT.code,
                lastOpenedAt = now - 1000L,
                createdAt = now - 1000L,
                updatedAt = now - 1000L
            ),
            sections = listOf(
                LyricsSectionWithLines(
                    section = LyricsSectionEntity(
                        id = nasheedSecId,
                        documentId = nasheedId,
                        sectionType = LyricsSectionType.CHORUS.code,
                        title = "Chorus (স্থায়ী)",
                        sortOrder = 0,
                        translation = "Peace and gratitude illuminate the peaceful heart",
                        transliteration = "Noor-e-rahmat-e bhora ei shanto hridoy",
                        vocalNote = "Clean acapella vocal, steady breath"
                    ),
                    lines = listOf(
                        LyricsLineEntity(
                            id = UUID.randomUUID().toString(),
                            documentId = nasheedId,
                            sectionId = nasheedSecId,
                            sortOrder = 0,
                            text = "শান্ত ভোরের আলোয় জাগে হৃদয় প্রাণ",
                            translation = "In the peaceful dawn light, the heart awakens",
                            transliteration = "Shanto bhorer aloy jage hridoy pran"
                        ),
                        LyricsLineEntity(
                            id = UUID.randomUUID().toString(),
                            documentId = nasheedId,
                            sectionId = nasheedSecId,
                            sortOrder = 1,
                            text = "স্রষ্টার শোকরিয়ায় গাই পবিত্র গীতগান",
                            translation = "In gratitude to the Creator, we sing a serene praise",
                            transliteration = "Sroshtar shokriyay gai pobitro geetgan"
                        )
                    )
                )
            )
        )
        saveAggregate(nasheedAggregate)
    }

    fun filterAndSort(
        documents: List<LyricsDocumentEntity>,
        query: String,
        languageFilter: String?,
        categoryFilter: String?,
        favoritesOnly: Boolean,
        sortOption: LyricsSortOption
    ): List<LyricsDocumentEntity> {
        val q = query.trim().lowercase()
        val filtered = documents.filter { doc ->
            val matchesQuery = q.isBlank() ||
                doc.title.lowercase().contains(q) ||
                doc.artistAuthor.lowercase().contains(q) ||
                doc.category.lowercase().contains(q) ||
                doc.language.lowercase().contains(q) ||
                doc.lyricsContent.lowercase().contains(q)
            val matchesLang = languageFilter.isNullOrBlank() || doc.language.equals(languageFilter, ignoreCase = true)
            val matchesCat = categoryFilter.isNullOrBlank() || doc.category.equals(categoryFilter, ignoreCase = true)
            val matchesFav = !favoritesOnly || doc.isFavorite
            matchesQuery && matchesLang && matchesCat && matchesFav
        }
        return when (sortOption) {
            LyricsSortOption.UPDATED_DESC -> filtered.sortedByDescending { it.updatedAt }
            LyricsSortOption.CREATED_DESC -> filtered.sortedByDescending { it.createdAt }
            LyricsSortOption.TITLE_ASC -> filtered.sortedBy { it.title.lowercase() }
        }
    }

    fun buildFlatLyricsFromSections(sections: List<LyricsSectionWithLines>): String {
        return sections.joinToString("\n\n") { swl ->
            buildString {
                append("[").append(swl.section.title).append("]\n")
                swl.lines.forEach { line ->
                    append(line.text).append("\n")
                }
            }.trimEnd()
        }
    }

    fun parsePlainTextIntoSections(rawText: String): List<Triple<String, LyricsSectionType, List<String>>> {
        val normalized = rawText.replace("\r\n", "\n")
        val blocks = normalized.split(Regex("\n\\s*\n")).filter { it.isNotBlank() }
        if (blocks.isEmpty()) {
            return listOf(Triple("Verse 1", LyricsSectionType.VERSE, listOf(normalized.trim())))
        }
        return blocks.mapIndexed { idx, block ->
            val rawLines = block.lines().map { it.trimEnd() }.filter { it.isNotBlank() }
            val firstLine = rawLines.firstOrNull().orEmpty()
            val headerMatch = Regex("^\\[(.*?)]$").find(firstLine.trim())
            if (headerMatch != null) {
                val secTitle = headerMatch.groupValues[1].trim().ifBlank { "Section ${idx + 1}" }
                val secType = inferSectionType(secTitle)
                val bodyLines = rawLines.drop(1).ifEmpty { listOf("") }
                Triple(secTitle, secType, bodyLines)
            } else {
                Triple("Verse ${idx + 1}", LyricsSectionType.VERSE, rawLines.ifEmpty { listOf("") })
            }
        }
    }

    private fun inferSectionType(title: String): LyricsSectionType {
        val lower = title.lowercase()
        return when {
            lower.contains("intro") -> LyricsSectionType.INTRO
            lower.contains("chorus") || lower.contains("refrain") -> LyricsSectionType.CHORUS
            lower.contains("bridge") -> LyricsSectionType.BRIDGE
            lower.contains("outro") -> LyricsSectionType.OUTRO
            lower.contains("verse") -> LyricsSectionType.VERSE
            else -> LyricsSectionType.CUSTOM
        }
    }

    fun detectLanguageCode(text: String): String {
        return when {
            text.any { it in '\u0980'..'\u09FF' } -> "bn"
            text.any { it in '\u0900'..'\u097F' } -> "hi"
            text.any { it in listOf('\u0679', '\u0688', '\u0691', '\u06BA', '\u06C1', '\u06D2') } -> "ur"
            text.any { it in '\u0600'..'\u06FF' } -> "ar"
            else -> "en"
        }
    }
}
