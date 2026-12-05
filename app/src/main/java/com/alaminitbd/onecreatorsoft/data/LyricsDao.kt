package com.alaminitbd.onecreatorsoft.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface LyricsDao {

    @Query("SELECT * FROM lyrics_documents WHERE isDeleted = 0 ORDER BY updatedAt DESC")
    fun observeActiveDocuments(): Flow<List<LyricsDocumentEntity>>

    @Query("SELECT * FROM lyrics_documents WHERE isDeleted = 1 ORDER BY deletedAt DESC")
    fun observeDeletedDocuments(): Flow<List<LyricsDocumentEntity>>

    @Query("SELECT * FROM lyrics_documents WHERE isDeleted = 0 AND isFavorite = 1 ORDER BY updatedAt DESC")
    fun observeFavoriteDocuments(): Flow<List<LyricsDocumentEntity>>

    @Query("SELECT * FROM lyrics_documents WHERE isDeleted = 0 AND lastOpenedAt > 0 ORDER BY lastOpenedAt DESC LIMIT :limit")
    fun observeRecentDocuments(limit: Int = 10): Flow<List<LyricsDocumentEntity>>

    @Query("SELECT * FROM lyrics_documents WHERE isDeleted = 0 AND isNasheed = 1 ORDER BY updatedAt DESC")
    fun observeNasheedDocuments(): Flow<List<LyricsDocumentEntity>>

    @Query("SELECT * FROM lyrics_documents WHERE isDeleted = 0 ORDER BY updatedAt DESC LIMIT :limit OFFSET :offset")
    suspend fun getActiveDocumentsPaged(limit: Int, offset: Int): List<LyricsDocumentEntity>

    @Query("SELECT COUNT(*) FROM lyrics_documents WHERE isDeleted = 0")
    suspend fun countActiveDocuments(): Int

    @Query("SELECT * FROM lyrics_documents WHERE id = :id LIMIT 1")
    suspend fun getDocumentById(id: String): LyricsDocumentEntity?

    @Query("SELECT * FROM lyrics_documents WHERE isDeleted = 0 AND cloudSyncStatus IN ('PENDING_SYNC', 'SYNC_ERROR') ORDER BY updatedAt DESC")
    suspend fun getDocumentsPendingSync(): List<LyricsDocumentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDocument(document: LyricsDocumentEntity)

    @Query("UPDATE lyrics_documents SET isFavorite = :isFavorite, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setFavorite(id: String, isFavorite: Boolean, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE lyrics_documents SET lastOpenedAt = :openedAt WHERE id = :id")
    suspend fun markOpened(id: String, openedAt: Long = System.currentTimeMillis())

    @Query("UPDATE lyrics_documents SET lastScrollPosition = :position, lastSectionId = :sectionId WHERE id = :id")
    suspend fun updateTeleprompterPosition(id: String, position: Float, sectionId: String?)

    @Query("UPDATE lyrics_documents SET isDeleted = 1, deletedAt = :deletedAt, updatedAt = :deletedAt WHERE id = :id")
    suspend fun softDeleteDocument(id: String, deletedAt: Long = System.currentTimeMillis())

    @Query("UPDATE lyrics_documents SET isDeleted = 0, deletedAt = NULL, updatedAt = :updatedAt WHERE id = :id")
    suspend fun restoreDocument(id: String, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM lyrics_documents WHERE id = :id")
    suspend fun hardDeleteDocument(id: String)

    @Query(
        """
        UPDATE lyrics_documents 
        SET cloudSyncStatus = :syncStatus, 
            lastSyncedAt = :lastSyncedAt, 
            cloudVersion = :cloudVersion, 
            syncErrorMessage = :errorMessage,
            ownerUid = :ownerUid
        WHERE id = :id
        """
    )
    suspend fun updateCloudSyncMetadata(
        id: String,
        syncStatus: String,
        lastSyncedAt: Long?,
        cloudVersion: Long,
        errorMessage: String?,
        ownerUid: String?
    )

    // Sections & Lines
    @Query("SELECT * FROM lyrics_sections WHERE documentId = :documentId ORDER BY sortOrder ASC")
    suspend fun getSectionsForDocument(documentId: String): List<LyricsSectionEntity>

    @Query("SELECT * FROM lyrics_lines WHERE documentId = :documentId ORDER BY sortOrder ASC")
    suspend fun getLinesForDocument(documentId: String): List<LyricsLineEntity>

    @Query("SELECT * FROM lyrics_vocal_cues WHERE documentId = :documentId ORDER BY sortOrder ASC, createdAt ASC")
    suspend fun getVocalCuesForDocument(documentId: String): List<VocalCueEntity>

    @Query("SELECT * FROM lyrics_practice_notes WHERE documentId = :documentId ORDER BY createdAt DESC")
    suspend fun getPracticeNotesForDocument(documentId: String): List<LyricsPracticeNoteEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSections(sections: List<LyricsSectionEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLines(lines: List<LyricsLineEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertVocalCues(cues: List<VocalCueEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPracticeNote(note: LyricsPracticeNoteEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPracticeNotes(notes: List<LyricsPracticeNoteEntity>)

    @Query("DELETE FROM lyrics_sections WHERE documentId = :documentId")
    suspend fun deleteSectionsByDocumentId(documentId: String)

    @Query("DELETE FROM lyrics_vocal_cues WHERE documentId = :documentId")
    suspend fun deleteVocalCuesByDocumentId(documentId: String)

    @Query("DELETE FROM lyrics_vocal_cues WHERE id = :cueId")
    suspend fun deleteVocalCueById(cueId: String)

    @Query("DELETE FROM lyrics_practice_notes WHERE id = :noteId")
    suspend fun deletePracticeNoteById(noteId: String)

    @Transaction
    suspend fun getDocumentAggregate(documentId: String): LyricsDocumentAggregate? {
        val doc = getDocumentById(documentId) ?: return null
        val sections = getSectionsForDocument(documentId)
        val linesBySection = getLinesForDocument(documentId).groupBy { it.sectionId }
        val cues = getVocalCuesForDocument(documentId)
        val notes = getPracticeNotesForDocument(documentId)
        return LyricsDocumentAggregate(
            document = doc,
            sections = sections.map { sec ->
                LyricsSectionWithLines(
                    section = sec,
                    lines = (linesBySection[sec.id] ?: emptyList()).sortedBy { it.sortOrder }
                )
            },
            vocalCues = cues,
            practiceNotes = notes
        )
    }

    @Transaction
    suspend fun saveDocumentAggregate(aggregate: LyricsDocumentAggregate) {
        val doc = aggregate.document
        upsertDocument(doc)
        deleteSectionsByDocumentId(doc.id)
        if (aggregate.sections.isNotEmpty()) {
            val normalizedSections = aggregate.sections.mapIndexed { idx, swl ->
                swl.section.copy(documentId = doc.id, sortOrder = idx)
            }
            upsertSections(normalizedSections)
            val normalizedLines = aggregate.sections.flatMapIndexed { secIdx, swl ->
                val secId = normalizedSections[secIdx].id
                swl.lines.mapIndexed { lineIdx, line ->
                    line.copy(documentId = doc.id, sectionId = secId, sortOrder = lineIdx)
                }
            }
            if (normalizedLines.isNotEmpty()) {
                upsertLines(normalizedLines)
            }
        }
        deleteVocalCuesByDocumentId(doc.id)
        if (aggregate.vocalCues.isNotEmpty()) {
            upsertVocalCues(
                aggregate.vocalCues.mapIndexed { idx, cue ->
                    cue.copy(documentId = doc.id, sortOrder = idx)
                }
            )
        }
        if (aggregate.practiceNotes.isNotEmpty()) {
            upsertPracticeNotes(
                aggregate.practiceNotes.map { it.copy(documentId = doc.id) }
            )
        }
    }
}
