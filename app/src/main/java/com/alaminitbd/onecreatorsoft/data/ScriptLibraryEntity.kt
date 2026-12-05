package com.alaminitbd.onecreatorsoft.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(
    tableName = "script_library_entries",
    indices = [
        Index(value = ["category"]),
        Index(value = ["isFavorite"])
    ]
)
data class ScriptLibraryEntity(
    @PrimaryKey
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val content: String,
    val category: String = "General Scripts", // "Gojol", "Nasheed", "Song", "Poetry", "Recitation", "Audio Story", "Podcast", "General Scripts", "Custom"
    val language: String = "bn", // "bn", "en", "ar", "ur"
    val author: String? = null,
    val description: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val isFavorite: Boolean = false,
    val tags: String = "", // comma-separated tags
    val chapterInfo: String? = null,
    val lrcTimestamps: String? = null, // JSON or serialized time-text pairs
    val lastReadPosition: Float = 0f
)
