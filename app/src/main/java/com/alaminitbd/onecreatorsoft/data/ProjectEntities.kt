package com.alaminitbd.onecreatorsoft.data

import androidx.room.*

enum class ProjectStatus {
    ACTIVE, ARCHIVED, TRASH
}

enum class MediaType {
    VIDEO, AUDIO, IMAGE, PHOTO, LOGO, THUMBNAIL, SUBTITLE, NEWS_TEMPLATE, OTHER
}

enum class ExportType {
    VIDEO_MP4, AUDIO_MP3, AUDIO_WAV, AUDIO_M4A, IMAGE_PNG, IMAGE_JPG, TEXT_SRT, JSON_TIMELINE
}

@Entity(
    tableName = "projects",
    indices = [
        Index(value = ["status"]),
        Index(value = ["updatedAt"]),
        Index(value = ["isFavorite"])
    ]
)
data class ProjectEntity(
    @PrimaryKey val id: String, // UUID
    val name: String,
    val description: String = "",
    val projectType: String = "video", // "video", "audio", "script", "news"
    val coverImageUri: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val lastOpenedAt: Long = System.currentTimeMillis(),
    val status: ProjectStatus = ProjectStatus.ACTIVE,
    val isFavorite: Boolean = false,
    val language: String = "bn",
    val metadata: String = "{}"
)

@Entity(
    tableName = "project_folders",
    foreignKeys = [
        ForeignKey(
            entity = ProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["projectId"])]
)
data class ProjectFolderEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val folderName: String,
    val folderType: String, // "scripts", "original_media", "imported_media", "recorded_media", "audio", "images", "thumbnails", "subtitles", "news_templates", "timeline", "exports"
    val parentFolderId: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "media_assets",
    foreignKeys = [
        ForeignKey(
            entity = ProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["projectId"]),
        Index(value = ["mediaType"]),
        Index(value = ["isFavorite"])
    ]
)
data class MediaAssetEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val folderId: String? = null,
    val displayName: String,
    val originalFileName: String,
    val mediaType: MediaType,
    val mimeType: String,
    val localUri: String,
    val thumbnailUri: String? = null,
    val fileSize: Long = 0L,
    val duration: Long = 0L, // In milliseconds
    val width: Int = 0,
    val height: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val isFavorite: Boolean = false,
    val isMissing: Boolean = false,
    val isDeleted: Boolean = false,
    val deletedAt: Long? = null,
    val metadata: String = "{}"
)

@Entity(
    tableName = "project_scripts",
    foreignKeys = [
        ForeignKey(
            entity = ProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["projectId"])]
)
data class ProjectScriptEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val title: String,
    val content: String,
    val language: String = "bn",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "project_exports",
    foreignKeys = [
        ForeignKey(
            entity = ProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["projectId"])]
)
data class ProjectExportEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val fileUri: String,
    val fileName: String,
    val exportType: ExportType = ExportType.VIDEO_MP4,
    val resolution: String = "1080p",
    val duration: Long = 0L,
    val fileSize: Long = 0L,
    val createdAt: Long = System.currentTimeMillis(),
    val status: String = "COMPLETED"
)

@Entity(
    tableName = "project_timelines",
    foreignKeys = [
        ForeignKey(
            entity = ProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["projectId"])]
)
data class ProjectTimelineEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val timelineData: String = "{}",
    val version: Int = 1,
    val updatedAt: Long = System.currentTimeMillis()
)
