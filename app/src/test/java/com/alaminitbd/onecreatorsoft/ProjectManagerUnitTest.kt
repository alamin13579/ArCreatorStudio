package com.alaminitbd.onecreatorsoft

import com.alaminitbd.onecreatorsoft.data.*
import org.junit.Assert.*
import org.junit.Test
import java.util.UUID

class ProjectManagerUnitTest {

    @Test
    fun `project entity status and default fields are valid`() {
        val now = System.currentTimeMillis()
        val project = ProjectEntity(
            id = UUID.randomUUID().toString(),
            name = "বাংলা ভিডিও টেস্ট",
            description = "Creator Studio Test",
            projectType = "video",
            coverImageUri = null,
            createdAt = now,
            updatedAt = now,
            lastOpenedAt = now,
            status = ProjectStatus.ACTIVE,
            isFavorite = true,
            language = "bn"
        )

        assertEquals("বাংলা ভিডিও টেস্ট", project.name)
        assertEquals(ProjectStatus.ACTIVE, project.status)
        assertTrue(project.isFavorite)
        assertEquals("bn", project.language)
    }

    @Test
    fun `project duplication correctly assigns new id and duplicate title`() {
        val originalId = UUID.randomUUID().toString()
        val original = ProjectEntity(
            id = originalId,
            name = "My Main Video",
            description = "High quality 4K video",
            projectType = "video",
            status = ProjectStatus.ACTIVE,
            isFavorite = true
        )

        val newId = UUID.randomUUID().toString()
        val copy = original.copy(
            id = newId,
            name = "${original.name} (Copy)",
            isFavorite = false
        )

        assertNotEquals(original.id, copy.id)
        assertEquals("My Main Video (Copy)", copy.name)
        assertFalse(copy.isFavorite)
        assertEquals(original.projectType, copy.projectType)
    }

    @Test
    fun `project status transitions work cleanly`() {
        val project = ProjectEntity(
            id = UUID.randomUUID().toString(),
            name = "Project Lifecycle",
            status = ProjectStatus.ACTIVE
        )

        val archived = project.copy(status = ProjectStatus.ARCHIVED)
        assertEquals(ProjectStatus.ARCHIVED, archived.status)

        val trashed = archived.copy(status = ProjectStatus.TRASH)
        assertEquals(ProjectStatus.TRASH, trashed.status)

        val restored = trashed.copy(status = ProjectStatus.ACTIVE)
        assertEquals(ProjectStatus.ACTIVE, restored.status)
    }

    @Test
    fun `project script entity supports Bengali and English Unicode content`() {
        val script = ProjectScriptEntity(
            id = UUID.randomUUID().toString(),
            projectId = UUID.randomUUID().toString(),
            title = "আজকের প্রযুক্তি ট্রেন্ডস ২০২৬",
            content = "স্বাগতম AR Creator Studio-তে। আজ আমরা কথা বলব AI ভিডিও এডিটিং নিয়ে। Welcome creators!",
            language = "bn"
        )

        assertTrue(script.content.contains("স্বাগতম"))
        assertTrue(script.content.contains("Welcome creators!"))
        assertEquals("আজকের প্রযুক্তি ট্রেন্ডস ২০২৬", script.title)
    }

    @Test
    fun `media asset entity stores accurate dimensions and media type`() {
        val asset = MediaAssetEntity(
            id = UUID.randomUUID().toString(),
            projectId = UUID.randomUUID().toString(),
            folderId = null,
            displayName = "intro_shot.mp4",
            originalFileName = "intro_shot.mp4",
            mediaType = MediaType.VIDEO,
            mimeType = "video/mp4",
            localUri = "file:///data/user/0/com.alaminitbd.onecreatorsoft/files/projects/123/imported_media/intro_shot.mp4",
            thumbnailUri = "file:///data/user/0/com.alaminitbd.onecreatorsoft/files/projects/123/thumbnails/thumb_intro.jpg",
            fileSize = 104857600L, // 100 MB
            duration = 45000L, // 45 seconds
            width = 3840,
            height = 2160,
            isFavorite = true,
            isMissing = false
        )

        assertEquals(MediaType.VIDEO, asset.mediaType)
        assertEquals(104857600L, asset.fileSize)
        assertEquals(3840, asset.width)
        assertEquals(2160, asset.height)
        assertFalse(asset.isMissing)
    }

    @Test
    fun `project storage manager standard folders are complete`() {
        val folders = ProjectStorageManager.ALL_FOLDERS
        assertTrue(folders.contains("scripts"))
        assertTrue(folders.contains("original_media"))
        assertTrue(folders.contains("imported_media"))
        assertTrue(folders.contains("recorded_media"))
        assertTrue(folders.contains("audio"))
        assertTrue(folders.contains("images"))
        assertTrue(folders.contains("thumbnails"))
        assertTrue(folders.contains("subtitles"))
        assertTrue(folders.contains("news_templates"))
        assertTrue(folders.contains("timeline"))
        assertTrue(folders.contains("exports"))
        assertEquals(11, folders.size)
    }
}
