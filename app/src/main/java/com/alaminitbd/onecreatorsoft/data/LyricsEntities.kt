package com.alaminitbd.onecreatorsoft.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class LyricsDocumentStatus(val code: String) {
    DRAFT("DRAFT"),
    PUBLISHED("PUBLISHED");

    companion object {
        fun fromCode(code: String?): LyricsDocumentStatus =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: DRAFT
    }
}

enum class LyricsSyncStatus(val code: String) {
    LOCAL_ONLY("LOCAL_ONLY"),
    PENDING_SYNC("PENDING_SYNC"),
    SYNCED("SYNCED"),
    SYNC_ERROR("SYNC_ERROR"),
    CONFLICT("CONFLICT");

    companion object {
        fun fromCode(code: String?): LyricsSyncStatus =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: LOCAL_ONLY
    }
}

enum class LyricsSectionType(val code: String, val defaultLabel: String) {
    INTRO("INTRO", "Intro"),
    VERSE("VERSE", "Verse"),
    CHORUS("CHORUS", "Chorus"),
    BRIDGE("BRIDGE", "Bridge"),
    OUTRO("OUTRO", "Outro"),
    CUSTOM("CUSTOM", "Section");

    companion object {
        fun fromCode(code: String?): LyricsSectionType =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: VERSE
    }
}

enum class VocalCueType(val code: String, val defaultLabel: String) {
    BREATH("BREATH", "Breath"),
    ENTRY("ENTRY", "Entry"),
    PAUSE("PAUSE", "Pause"),
    EMPHASIS("EMPHASIS", "Emphasis"),
    REPEAT("REPEAT", "Repeat"),
    TRANSITION("TRANSITION", "Transition"),
    DYNAMIC("DYNAMIC", "Dynamic"),
    CUSTOM("CUSTOM", "Cue");

    companion object {
        fun fromCode(code: String?): VocalCueType =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: CUSTOM
    }
}

data class ChordPlacement(
    val id: String = UUID.randomUUID().toString(),
    val chordSymbol: String,
    val charOffset: Int = 0
)

object ChordPlacementCodec {
    fun encode(chords: List<ChordPlacement>): String {
        val array = JSONArray()
        chords.sortedBy { it.charOffset }.forEach { item ->
            if (item.chordSymbol.isNotBlank()) {
                array.put(
                    JSONObject().apply {
                        put("id", item.id)
                        put("chord", item.chordSymbol.trim())
                        put("offset", item.charOffset.coerceAtLeast(0))
                    }
                )
            }
        }
        return array.toString()
    }

    fun decode(json: String?): List<ChordPlacement> {
        if (json.isNullOrBlank() || json == "[]") return emptyList()
        return try {
            val array = JSONArray(json)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val symbol = obj.optString("chord", "").trim()
                    if (symbol.isNotBlank()) {
                        add(
                            ChordPlacement(
                                id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                                chordSymbol = symbol,
                                charOffset = obj.optInt("offset", 0).coerceAtLeast(0)
                            )
                        )
                    }
                }
            }.sortedBy { it.charOffset }
        } catch (_: Throwable) {
            emptyList()
        }
    }
}

@Entity(
    tableName = "lyrics_documents",
    indices = [
        Index(value = ["category"]),
        Index(value = ["language"]),
        Index(value = ["isFavorite"]),
        Index(value = ["status"]),
        Index(value = ["isDeleted"]),
        Index(value = ["updatedAt"]),
        Index(value = ["lastOpenedAt"]),
        Index(value = ["cloudSyncStatus"]),
        Index(value = ["isNasheed"])
    ]
)
data class LyricsDocumentEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val title: String,
    val artistAuthor: String = "",
    val language: String = "bn", // "bn", "en", "hi", "ar", "ur"
    val category: String = "Song", // Song, Islamic Nasheed, Hamd, Naat, Dua, Islamic Poetry, Other, or custom
    val isNasheed: Boolean = false,
    val description: String = "",
    val lyricsContent: String = "",
    val songKey: String = "C",
    val originalKey: String = "C",
    val capo: Int = 0,
    val status: String = LyricsDocumentStatus.DRAFT.code,
    val isFavorite: Boolean = false,
    val lastOpenedAt: Long = 0L,
    val lastScrollPosition: Float = 0f,
    val lastSectionId: String? = null,
    val ownerUid: String? = null,
    val cloudSyncStatus: String = LyricsSyncStatus.LOCAL_ONLY.code,
    val lastSyncedAt: Long? = null,
    val cloudVersion: Long = 0L,
    val syncErrorMessage: String? = null,
    val isDeleted: Boolean = false,
    val deletedAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "lyrics_sections",
    foreignKeys = [
        ForeignKey(
            entity = LyricsDocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["documentId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["documentId"]),
        Index(value = ["documentId", "sortOrder"])
    ]
)
data class LyricsSectionEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val documentId: String,
    val sectionType: String = LyricsSectionType.VERSE.code,
    val title: String = "Verse 1",
    val sortOrder: Int = 0,
    val translation: String = "",
    val transliteration: String = "",
    val vocalNote: String = "",
    val transitionInstruction: String = ""
)

@Entity(
    tableName = "lyrics_lines",
    foreignKeys = [
        ForeignKey(
            entity = LyricsSectionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sectionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["documentId"]),
        Index(value = ["sectionId"])
    ]
)
data class LyricsLineEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val documentId: String,
    val sectionId: String,
    val sortOrder: Int = 0,
    val text: String = "",
    val translation: String = "",
    val transliteration: String = "",
    val chordsJson: String = "[]"
)

@Entity(
    tableName = "lyrics_vocal_cues",
    foreignKeys = [
        ForeignKey(
            entity = LyricsDocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["documentId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["documentId"]),
        Index(value = ["sectionId"])
    ]
)
data class VocalCueEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val documentId: String,
    val sectionId: String? = null,
    val lineId: String? = null,
    val cueType: String = VocalCueType.CUSTOM.code,
    val label: String,
    val sortOrder: Int = 0,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "lyrics_practice_notes",
    foreignKeys = [
        ForeignKey(
            entity = LyricsDocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["documentId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["documentId"]),
        Index(value = ["createdAt"])
    ]
)
data class LyricsPracticeNoteEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val documentId: String,
    val noteText: String,
    val recordingFileUri: String? = null,
    val recordingDurationMs: Long = 0L,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

data class LyricsSectionWithLines(
    val section: LyricsSectionEntity,
    val lines: List<LyricsLineEntity>
)

data class LyricsDocumentAggregate(
    val document: LyricsDocumentEntity,
    val sections: List<LyricsSectionWithLines> = emptyList(),
    val vocalCues: List<VocalCueEntity> = emptyList(),
    val practiceNotes: List<LyricsPracticeNoteEntity> = emptyList()
)
