package com.alaminitbd.onecreatorsoft

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.alaminitbd.onecreatorsoft.data.Announcement
import com.alaminitbd.onecreatorsoft.data.FirebaseRepository
import com.alaminitbd.onecreatorsoft.data.PreferencesManager
import com.alaminitbd.onecreatorsoft.data.ProjectEntity
import com.alaminitbd.onecreatorsoft.data.ProjectStatus
import com.alaminitbd.onecreatorsoft.data.ScriptEntity
import com.alaminitbd.onecreatorsoft.data.ScriptLibraryEntity
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import com.alaminitbd.onecreatorsoft.services.ExternalIntentService
import com.alaminitbd.onecreatorsoft.ui.editor.VideoEditorRouteResolver
import com.alaminitbd.onecreatorsoft.ui.screens.ContinueWorkTarget
import com.alaminitbd.onecreatorsoft.ui.screens.QrDataType
import com.alaminitbd.onecreatorsoft.ui.screens.buildHomeTools
import com.alaminitbd.onecreatorsoft.ui.screens.clearTemporaryCacheDirectory
import com.alaminitbd.onecreatorsoft.ui.screens.resolveContinueWorkTarget
import com.alaminitbd.onecreatorsoft.ui.screens.resolveQrInputOnTypeChange
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase051UnitTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
    }

    @Test
    fun videoEditorRouteResolverPrefersMostRecentActiveVideoProjectAndNeverCreatesNew() {
        assertNull(VideoEditorRouteResolver.pickRecommendedProject(emptyList()))

        val archivedVideo = ProjectEntity(
            id = "proj_archived",
            name = "Archived Video",
            projectType = "video",
            status = ProjectStatus.ARCHIVED,
            updatedAt = 9_000L,
            lastOpenedAt = 9_000L
        )
        val trashVideo = ProjectEntity(
            id = "proj_trash",
            name = "Trashed Video",
            projectType = "video",
            status = ProjectStatus.TRASH,
            updatedAt = 10_000L,
            lastOpenedAt = 10_000L
        )
        assertNull(VideoEditorRouteResolver.pickRecommendedProject(listOf(archivedVideo, trashVideo)))

        val activeAudio = ProjectEntity(
            id = "proj_audio",
            name = "Audio Session",
            projectType = "audio",
            status = ProjectStatus.ACTIVE,
            updatedAt = 8_000L,
            lastOpenedAt = 8_000L
        )
        val olderVideo = ProjectEntity(
            id = "proj_video_old",
            name = "Old Video",
            projectType = "video",
            status = ProjectStatus.ACTIVE,
            updatedAt = 2_000L,
            lastOpenedAt = 2_000L
        )
        val recentVideo = ProjectEntity(
            id = "proj_video_recent",
            name = "Recent Video",
            projectType = "video",
            status = ProjectStatus.ACTIVE,
            updatedAt = 3_000L,
            lastOpenedAt = 5_000L
        )

        val picked = VideoEditorRouteResolver.pickRecommendedProject(
            listOf(archivedVideo, trashVideo, activeAudio, olderVideo, recentVideo)
        )
        assertNotNull(picked)
        assertEquals("proj_video_recent", picked?.id)

        val sorted = VideoEditorRouteResolver.sortProjectsForPicker(
            listOf(archivedVideo, trashVideo, activeAudio, olderVideo, recentVideo)
        )
        assertEquals(listOf("proj_video_recent", "proj_video_old", "proj_audio"), sorted.map { it.id })
    }

    @Test
    fun homeDashboardIncludesScriptLibraryAndResolvesContinueTargetAccurately() {
        for (lang in AppLanguage.values()) {
            val tools = buildHomeTools(lang)
            assertTrue("Missing script_lib in $lang", tools.any { it.id == "script_lib" })
            assertTrue("Missing video_edit in $lang", tools.any { it.id == "video_edit" })
            assertTrue("Missing audio_studio in $lang", tools.any { it.id == "audio_studio" })
            assertTrue("Missing ai_idea in $lang", tools.any { it.id == "ai_idea" })
        }

        assertEquals(
            ContinueWorkTarget.EmptyTarget,
            resolveContinueWorkTarget(null, null, null)
        )

        val project = ProjectEntity(
            id = "proj_1",
            name = "Documentary",
            updatedAt = 100L,
            lastOpenedAt = 300L
        )
        val libScript = ScriptLibraryEntity(
            id = "script_1",
            title = "Opening Monologue",
            content = "Salam everyone",
            updatedAt = 500L
        )
        val legacyScript = ScriptEntity(
            id = 7L,
            title = "Legacy Draft",
            content = "Notes",
            updatedAt = 200L
        )

        val scriptWins = resolveContinueWorkTarget(project, libScript, legacyScript)
        assertTrue(scriptWins is ContinueWorkTarget.LibraryScriptTarget)
        assertEquals("script_1", (scriptWins as ContinueWorkTarget.LibraryScriptTarget).script.id)

        val reopenedProject = project.copy(lastOpenedAt = 900L)
        val projectWins = resolveContinueWorkTarget(reopenedProject, libScript, legacyScript)
        assertTrue(projectWins is ContinueWorkTarget.ProjectTarget)
        assertEquals("proj_1", (projectWins as ContinueWorkTarget.ProjectTarget).project.id)
    }

    @Test
    fun qrTemplateSwitchingReplacesOnlyBlankOrPreviousTemplateAndPreservesCustomInput() {
        var current = ""
        current = resolveQrInputOnTypeChange(current, QrDataType.LINK, QrDataType.WIFI)
        assertEquals(QrDataType.WIFI.defaultTemplate, current)

        current = resolveQrInputOnTypeChange(current, QrDataType.WIFI, QrDataType.VCARD)
        assertEquals(QrDataType.VCARD.defaultTemplate, current)

        current = resolveQrInputOnTypeChange(current, QrDataType.VCARD, QrDataType.TEXT)
        assertEquals(QrDataType.TEXT.defaultTemplate, current)

        val customInput = "https://youtube.com/@alaminitbd"
        val preserved = resolveQrInputOnTypeChange(customInput, QrDataType.LINK, QrDataType.WHATSAPP)
        assertEquals(customInput, preserved)
    }

    @Test
    fun externalIntentServiceValidatesUrlsAndHandlesMissingActivityWithoutCrashing() {
        assertNull(ExternalIntentService.buildSafeUrlIntent("", requireNewTask = true))
        assertNull(ExternalIntentService.buildSafeUrlIntent("javascript:alert(1)", requireNewTask = true))
        assertNull(ExternalIntentService.buildSafeUrlIntent("file:///etc/passwd", requireNewTask = false))

        val validIntent = ExternalIntentService.buildSafeUrlIntent(
            "https://onecreatorsoft.web.app/privacy",
            requireNewTask = true
        )
        assertNotNull(validIntent)
        assertEquals(Intent.ACTION_VIEW, validIntent?.action)
        assertTrue((validIntent!!.flags and Intent.FLAG_ACTIVITY_NEW_TASK) != 0)

        val invalidSchemeResult = ExternalIntentService.openUrl(
            context = context,
            url = "ftp://example.com/file",
            fallbackMessage = ""
        )
        assertTrue(invalidSchemeResult.isFailure)

        // Simulate device without compatible browser / share target throwing ActivityNotFoundException
        val noHandlerContext = object : android.content.ContextWrapper(context) {
            override fun startActivity(intent: Intent?) {
                throw android.content.ActivityNotFoundException("No Activity found to handle Intent")
            }
        }

        val openResult = ExternalIntentService.openUrl(
            context = noHandlerContext,
            url = "https://onecreatorsoft.web.app/terms",
            fallbackMessage = "No browser"
        )
        assertTrue(openResult.isFailure)
        assertTrue(openResult.exceptionOrNull() is android.content.ActivityNotFoundException)

        val shareResult = ExternalIntentService.shareChooser(
            context = noHandlerContext,
            intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, "Test QR")
            },
            chooserTitle = "Share",
            fallbackMessage = "No share app"
        )
        assertTrue(shareResult.isFailure)
        assertTrue(shareResult.exceptionOrNull() is android.content.ActivityNotFoundException)
    }

    @Test
    fun preferencesManagerPersistsNotificationsToggleAcrossReads() = runBlocking {
        val prefs = PreferencesManager(context)
        assertTrue(prefs.notificationsEnabledFlow.first())

        prefs.setNotificationsEnabled(false)
        val secondInstance = PreferencesManager(context)
        assertFalse(secondInstance.notificationsEnabledFlow.first())

        secondInstance.setNotificationsEnabled(true)
        assertTrue(PreferencesManager(context).notificationsEnabledFlow.first())
    }

    @Test
    fun clearTemporaryCacheDeletesOnlyCacheContentsAndPreservesUserDirectories() {
        val sandboxRoot = File(context.cacheDir.parentFile, "phase051_cache_sandbox").apply {
            deleteRecursively()
            mkdirs()
        }
        val fakeCacheDir = File(sandboxRoot, "cache").apply { mkdirs() }
        val nestedCache = File(fakeCacheDir, "ExoPlayerCache").apply { mkdirs() }
        val tempFile1 = File(fakeCacheDir, "shared_qr.png").apply { writeBytes(ByteArray(2048)) }
        val tempFile2 = File(nestedCache, "chunk.tmp").apply { writeBytes(ByteArray(4096)) }

        val userProjectsDir = File(sandboxRoot, "files/projects").apply { mkdirs() }
        val userScriptFile = File(userProjectsDir, "my_script.txt").apply { writeText("Important Script") }
        val userAudioExport = File(userProjectsDir, "master.wav").apply { writeBytes(ByteArray(1024)) }

        val freedBytes = clearTemporaryCacheDirectory(fakeCacheDir)

        assertEquals(6144L, freedBytes)
        assertTrue("cache directory root should still exist", fakeCacheDir.exists())
        assertFalse(tempFile1.exists())
        assertFalse(tempFile2.exists())
        assertFalse(nestedCache.exists())
        assertTrue("User script file must never be deleted", userScriptFile.exists())
        assertTrue("User audio export must never be deleted", userAudioExport.exists())

        sandboxRoot.deleteRecursively()
    }

    @Test
    fun announcementsFilterSortsLatestFirstAndRespectsLanguage() {
        val list = listOf(
            Announcement(id = "1", title = "BlankOnly", body = "", lang = "en", createdAt = 100L),
            Announcement(id = "2", title = "Hindi Notice", body = "Update", lang = "hi", createdAt = 500L),
            Announcement(id = "3", title = "Bangla Notice", body = "নতুন আপডেট", lang = "bn", createdAt = 200L),
            Announcement(id = "4", title = "Global Notice", body = "Welcome", lang = "all", createdAt = 400L)
        )

        val bnFiltered = FirebaseRepository.filterAnnouncementsForLanguage(list, "bn")
        assertEquals(listOf("4", "3", "1"), bnFiltered.map { it.id })
        assertTrue(FirebaseRepository.filterAnnouncementsForLanguage(emptyList(), "en").isEmpty())
    }

    @Test
    fun phase051StringKeysExistInAllLanguages() {
        val keys = listOf(
            "video_editor_picker_title",
            "video_editor_picker_subtitle",
            "resume_recent_project",
            "resume_editing",
            "all_active_projects",
            "new_video_project",
            "no_video_projects_hint",
            "featured_workflows",
            "studio_alerts_title",
            "cue_guide_title",
            "cue_guide_desc",
            "no_app_for_link",
            "cache_cleared_detail",
            "no_announcements_title",
            "no_announcements_desc",
            "notifications_paused_hint"
        )
        for (lang in AppLanguage.values()) {
            for (key in keys) {
                val resolved = Strings.get(lang, key)
                assertFalse("Missing value for $lang.$key", resolved.isBlank())
                assertNotEquals("Unresolved key $lang.$key", key, resolved)
            }
        }
    }
}
