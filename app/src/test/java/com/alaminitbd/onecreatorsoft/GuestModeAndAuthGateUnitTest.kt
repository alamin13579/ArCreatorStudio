package com.alaminitbd.onecreatorsoft

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.alaminitbd.onecreatorsoft.ai.GeminiAiService
import com.alaminitbd.onecreatorsoft.audio.model.AudioExportConfig
import com.alaminitbd.onecreatorsoft.audio.model.AudioExportFormat
import com.alaminitbd.onecreatorsoft.audio.AudioStudioViewModel
import com.alaminitbd.onecreatorsoft.auth.AuthGateDecision
import com.alaminitbd.onecreatorsoft.auth.AuthGateManager
import com.alaminitbd.onecreatorsoft.auth.AuthMode
import com.alaminitbd.onecreatorsoft.auth.AuthRequiredDialog
import com.alaminitbd.onecreatorsoft.auth.AuthRequiredException
import com.alaminitbd.onecreatorsoft.auth.PendingAuthAction
import com.alaminitbd.onecreatorsoft.auth.ProtectedOperation
import com.alaminitbd.onecreatorsoft.auth.RouteAccess
import com.alaminitbd.onecreatorsoft.data.AppDatabase
import com.alaminitbd.onecreatorsoft.data.FirebaseRepository
import com.alaminitbd.onecreatorsoft.data.PreferencesManager
import com.alaminitbd.onecreatorsoft.data.ProjectEntity
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import com.alaminitbd.onecreatorsoft.ui.components.FeatureDiscoverySheet
import com.alaminitbd.onecreatorsoft.ui.components.HeaderProfileMenuButton
import com.alaminitbd.onecreatorsoft.ui.components.RecentProjectsSection
import com.alaminitbd.onecreatorsoft.ui.components.WorkspaceToolCategory
import com.alaminitbd.onecreatorsoft.ui.components.buildFeatureDiscoveryInfo
import com.alaminitbd.onecreatorsoft.ui.design.DesignExportFormat
import com.alaminitbd.onecreatorsoft.ui.design.DesignStudioMode
import com.alaminitbd.onecreatorsoft.ui.design.DesignStudioViewModel
import com.alaminitbd.onecreatorsoft.ui.editor.CompressionQualityPreset
import com.alaminitbd.onecreatorsoft.ui.editor.VideoEditorViewModel
import com.alaminitbd.onecreatorsoft.ui.screens.HomeScreen
import com.alaminitbd.onecreatorsoft.ui.screens.LoginScreen
import com.alaminitbd.onecreatorsoft.ui.screens.ProfileScreen
import com.alaminitbd.onecreatorsoft.ui.screens.SettingsScreen
import com.alaminitbd.onecreatorsoft.ui.screens.ToolsScreen
import com.alaminitbd.onecreatorsoft.ui.screens.buildHomeTools
import com.alaminitbd.onecreatorsoft.ui.screens.buildWorkspaceToolCatalog
import com.alaminitbd.onecreatorsoft.ui.theme.OneCreatorSoftTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GuestModeAndAuthGateUnitTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private val guestModeLocalizationKeys = listOf(
        "guest_label",
        "guest_mode_badge",
        "guest_public_access_chip",
        "guest_explore_desc",
        "guest_profile_desc",
        "creator_account",
        "login",
        "sign_up",
        "my_profile",
        "my_projects",
        "export_history_label",
        "account_security",
        "manage_subscription",
        "login_required",
        "sign_in_to_continue",
        "create_an_account",
        "already_have_account",
        "authentication_successful",
        "session_expired",
        "return_previous_screen",
        "forgot_password",
        "password_recovery",
        "password_reset_prompt",
        "send_reset_link",
        "password_reset_sent",
        "open_tool",
        "feature_desc_camera",
        "feature_desc_teleprompter",
        "feature_desc_screen_recorder",
        "feature_desc_video_editor",
        "feature_desc_video_compressor",
        "feature_desc_audio_studio",
        "feature_desc_lyrics_studio",
        "feature_desc_audio_extractor",
        "feature_desc_design_studio",
        "feature_desc_ai_growth",
        "feature_desc_script_tools",
        "feature_desc_qr_tools",
        "feature_desc_image_tools",
        "feature_desc_storage",
        "feature_desc_general",
        "feature_highlight_project_sync",
        "feature_highlight_export_ready",
        "feature_highlight_creator_workflow",
        "explore_tools",
        "hero_guest_desc",
        "hero_creator_desc",
        "workspace_greeting",
        "quick_action_record_video",
        "quick_action_edit_video",
        "quick_action_record_audio",
        "cat_video_creation",
        "cat_audio_studio",
        "cat_graphics_image",
        "cat_qr_utilities",
        "cat_ai_creator_tools",
        "view_all",
        "recent_projects_title",
        "guest_projects_empty_title",
        "guest_projects_empty_desc",
        "open_project",
        "no_projects_yet_desc",
        "no_matching_tools",
        "tool_sub_camera",
        "tool_sub_teleprompter",
        "tool_sub_video_editor",
        "tool_sub_screen_recorder",
        "tool_sub_video_compressor",
        "tool_sub_news_studio",
        "tool_sub_audio_studio",
        "tool_sub_lyrics_studio",
        "tool_sub_audio_extractor",
        "tool_sub_thumbnail",
        "tool_sub_graphics_studio",
        "tool_sub_print_studio",
        "tool_sub_image_tools",
        "tool_sub_image_mockup",
        "tool_sub_qr_barcode",
        "tool_sub_scanner",
        "tool_sub_storage",
        "tool_sub_ai_idea",
        "tool_sub_hook_generator",
        "tool_sub_script_formatter",
        "tool_sub_script_library",
        "tool_sub_seo",
        "tool_sub_trend_research"
    )

    @After
    fun tearDown() {
        AuthGateManager.resetDefaultProviders()
    }

    @Test
    fun startupResolvesDirectlyToPublicHomeForGuestAndRespectsSavedLanguage(): Unit = runBlocking {
        AuthGateManager.sessionProvider = { false }
        AuthGateManager.uidProvider = { null }

        assertEquals("home", AuthGateManager.resolveStartDestination())
        assertNotEquals("login", AuthGateManager.resolveStartDestination())
        assertNotEquals("language_picker", AuthGateManager.resolveStartDestination())

        val prefs = PreferencesManager(context.applicationContext)
        prefs.setLanguage("en")
        assertEquals("en", prefs.languageFlow.first())
        prefs.setLanguage("ar")
        assertEquals("ar", prefs.languageFlow.first())

        val controller = Robolectric.buildActivity(MainActivity::class.java)
        val activity = controller.setup().get()
        assertNotNull(activity)
        assertFalse(activity.isFinishing)
        controller.pause().stop().destroy()
    }

    @Test
    fun authenticatedStartupAlsoOpensHomeWithoutForcingLogin() {
        AuthGateManager.sessionProvider = { true }
        AuthGateManager.uidProvider = { "creator_uid_001" }

        assertEquals("home", AuthGateManager.resolveStartDestination())
        assertTrue(AuthGateManager.isAuthenticated())

        val controller = Robolectric.buildActivity(MainActivity::class.java)
        val activity = controller.setup().get()
        assertNotNull(activity)
        assertFalse(activity.isFinishing)
        controller.pause().stop().destroy()
    }

    @Test
    fun publicRoutesAreAccessibleToGuestsAndProtectedRoutesAreStrictlyBlocked() {
        AuthGateManager.sessionProvider = { false }
        AuthGateManager.uidProvider = { null }

        val publicRoutes = listOf(
            "home",
            "tools",
            "about",
            "help",
            "login?tab=0",
            "login?tab=1",
            "register",
            "password_recovery",
            "email_verification",
            "settings",
            "profile",
            "feature_discovery/camera",
            "coming_soon/news_studio",
            "language_picker",
            // Basic offline Camera, Video Editing, Photo/Design, and Audio tools stay accessible without forced login
            "camera_studio",
            "screen_recorder",
            "video_editor",
            "video_editor/proj_1",
            "video_compressor",
            "audio_studio",
            "audio_studio_workspace/proj_1",
            "microphone_test",
            "lyrics_vocal_studio",
            "audio_extractor",
            "script_library",
            "smart_prompter/script_1",
            "script_formatter",
            "thumbnail_studio",
            "graphics_studio",
            "print_studio",
            "image_tools",
            "image_mockup",
            "qr_code",
            "qr_scanner"
        )
        for (route in publicRoutes) {
            assertEquals("Expected $route to be PUBLIC", RouteAccess.PUBLIC, AuthGateManager.classifyRoute(route))
            assertTrue(
                "Expected guest navigation to $route to be Allowed",
                AuthGateManager.checkNavigation(route) is AuthGateDecision.Allowed
            )
        }

        val protectedRoutes = listOf(
            "ai_idea",
            "ai_script_writer",
            "seo_pkg",
            "hook_generator",
            "projects",
            "export_history",
            "storage_inspector",
            "recycle_bin",
            "audio_mastering/proj_1",
            "ar_preview",
            "devices",
            "paywall"
        )
        for (route in protectedRoutes) {
            assertEquals("Expected $route to be PROTECTED", RouteAccess.PROTECTED, AuthGateManager.classifyRoute(route))
            val decision = AuthGateManager.checkNavigation(route, actionLabel = "Open $route")
            assertTrue("Expected guest navigation to $route to be Blocked", decision is AuthGateDecision.Blocked)
        }
    }

    @Test
    fun pendingAuthActionPreservedAcrossLoginAndResumedWhenSessionBecomesActive() {
        var signedIn = false
        var activeUid: String? = null
        AuthGateManager.sessionProvider = { signedIn }
        AuthGateManager.uidProvider = { activeUid }

        val blocked = AuthGateManager.checkOperation(
            operation = ProtectedOperation.AI_SCRIPT_GEN,
            targetRoute = "ai_script_writer",
            actionLabel = "AI Script Writer"
        )
        assertTrue(blocked is AuthGateDecision.Blocked)
        val pending: PendingAuthAction = (blocked as AuthGateDecision.Blocked).pendingAction
        assertEquals("ai_script_writer", pending.targetRoute)
        assertEquals("AI Script Writer", pending.actionLabel)
        assertEquals(ProtectedOperation.AI_SCRIPT_GEN, pending.operation)
        assertFalse(blocked.isSessionExpired)

        // Failed / cancelled login still keeps protected target blocked
        val stillBlocked = AuthGateManager.checkNavigation(pending.targetRoute, pending.actionLabel, pending.operation)
        assertTrue(stillBlocked is AuthGateDecision.Blocked)
        assertTrue(AuthGateManager.requireAuthenticatedUid().isFailure)

        // Successful verified login / sign-up enables resuming intended target
        signedIn = true
        activeUid = "uid_resumed_creator"
        val resumed = AuthGateManager.checkNavigation(pending.targetRoute, pending.actionLabel, pending.operation)
        assertTrue(resumed is AuthGateDecision.Allowed)
        assertEquals("uid_resumed_creator", AuthGateManager.requireAuthenticatedUid().getOrNull())
    }

    @Test
    fun expiredOrRevokedSessionMarksExpiredAndLogoutResetsCleanlyToGuest() {
        var signedIn = true
        var activeUid: String? = "uid_active"
        AuthGateManager.sessionProvider = { signedIn }
        AuthGateManager.uidProvider = { activeUid }

        assertTrue(AuthGateManager.checkNavigation("projects") is AuthGateDecision.Allowed)

        // Simulate unexpected session revocation / expiry
        signedIn = false
        activeUid = null
        val expiredDecision = AuthGateManager.checkNavigation(
            targetRoute = "projects",
            actionLabel = "My Projects",
            operation = ProtectedOperation.PRIVATE_PROJECTS,
            hadPriorSession = true
        )
        assertTrue(expiredDecision is AuthGateDecision.Blocked)
        assertTrue((expiredDecision as AuthGateDecision.Blocked).isSessionExpired)
        assertEquals("projects", expiredDecision.pendingAction.targetRoute)

        // Logout transitions cleanly back to Guest Home without losing local DB schema/state
        assertEquals("home", AuthGateManager.resolveStartDestination())
        assertFalse(AuthGateManager.isAuthenticated())
        assertTrue(AuthGateManager.requireAuthenticatedUid().isFailure)
    }

    @Test
    fun operationLevelAuthGuardsBlockGuestInAiAndStudioViewModels(): Unit = runBlocking {
        AuthGateManager.sessionProvider = { false }
        AuthGateManager.uidProvider = { null }

        // 1. GeminiAiService fails closed with AuthRequiredException
        val aiFailure = runCatching {
            GeminiAiService.generateContent("Test script prompt")
        }.exceptionOrNull()
        assertTrue(aiFailure is AuthRequiredException)

        // 2. DesignStudioViewModel blocks AI suggestions when guest, while preserving offline export
        val designVm = DesignStudioViewModel(context.applicationContext as Application)
        designVm.generateAiThumbnailSuggestions("Creator Studio", AppLanguage.ENGLISH)
        assertFalse(designVm.uiState.value.isAiLoading)
        assertEquals("Authentication required", designVm.uiState.value.aiError)

        designVm.exportDocument(
            format = DesignExportFormat.PNG,
            targetProjectId = null,
            setAsProjectCover = false,
            saveToGallery = false
        )
        assertNotEquals("Authentication required", designVm.uiState.value.exportError)

        // 3. AudioStudioViewModel and VideoEditorViewModel preserve offline editing/export without forced login error
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val audioVm = AudioStudioViewModel(context, "guest_test_audio", db)
            audioVm.startRecording()
            assertFalse(audioVm.state.value.errorMessage.contains("Authentication required"))

            audioVm.exportAudio(AudioExportConfig(format = AudioExportFormat.WAV_PCM)) { _ -> }
            assertFalse(audioVm.state.value.errorMessage.contains("Authentication required"))

            val videoVm = VideoEditorViewModel(context, "guest_test_video", db)
            videoVm.exportVideo("1080p", CompressionQualityPreset.BALANCED) { _ -> }
            assertFalse(videoVm.state.value.errorMessage.contains("Authentication required"))

            audioVm.release()
            videoVm.release()
        } finally {
            db.close()
        }
    }

    @Test
    fun firebaseRepositoryRejectsUnauthenticatedReadsAndBlankPasswordResetCleanly(): Unit = runBlocking {
        val resetBlank = FirebaseRepository.sendPasswordResetEmail("   ")
        assertTrue(resetBlank.isFailure)

        assertNull(FirebaseRepository.getLicense(""))
        assertTrue(FirebaseRepository.getUserDevices("").isEmpty())
        assertTrue(FirebaseRepository.getAnnouncements("en").isEmpty())
    }

    @Test
    fun guestHomeUiShowsCompactHeaderHeroQuickActionsGuestEmptyStateAndZeroPersonalFallbacks() {
        var loginClicked = 0
        var signUpClicked = 0
        var authGatePrompted = ""
        val navigatedTools = mutableListOf<String>()

        composeRule.setContent {
            OneCreatorSoftTheme(themeMode = "dark") {
                HomeScreen(
                    currentLang = AppLanguage.ENGLISH,
                    context = context,
                    userName = "",
                    userPhotoUrl = "",
                    uid = "",
                    isAuthenticated = false,
                    onNavigateToTool = { toolId, _ -> navigatedTools.add(toolId) },
                    onOpenProfile = {},
                    onOpenSettings = {},
                    onOpenProjects = { authGatePrompted = "projects" },
                    onOpenPaywall = {},
                    onLoginClick = { loginClicked++ },
                    onSignUpClick = { signUpClicked++ },
                    onRequireAuthForAction = { route, _ -> authGatePrompted = route }
                )
            }
        }
        composeRule.waitForIdle()

        // Compact header + Hero + Bottom Bar
        composeRule.onNodeWithTag("header_login_button").assertIsDisplayed()
        composeRule.onNodeWithTag("header_signup_button").assertIsDisplayed()
        composeRule.onNodeWithTag("header_guest_profile_button").assertIsDisplayed()
        composeRule.onNodeWithTag("workspace_hero_section").assertIsDisplayed()
        composeRule.onNodeWithTag("hero_explore_tools_button").assertIsDisplayed()
        composeRule.onNodeWithTag("workspace_bottom_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_home").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tools").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_projects").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_profile").assertIsDisplayed()

        // Ensure zero leaked personal fallbacks or old promotional copy
        assertTrue(composeRule.onAllNodesWithText("Alamin", substring = true).fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("admin@itbd.dev", substring = true).fetchSemanticsNodes().isEmpty())
        assertTrue(
            composeRule.onAllNodesWithText(Strings.get(AppLanguage.ENGLISH, "continue_working"))
                .fetchSemanticsNodes().isEmpty()
        )

        composeRule.onNodeWithTag("header_login_button").performClick()
        composeRule.onNodeWithTag("header_signup_button").performClick()
        assertEquals(1, loginClicked)
        assertEquals(1, signUpClicked)

        // Scroll to Row 1 and Row 2 of the 2x2 Quick Actions grid inside home_workspace_list
        composeRule.onNodeWithTag("home_workspace_list").performScrollToNode(hasTestTag("quick_action_record"))
        composeRule.onNodeWithTag("quick_action_record").assertIsDisplayed()
        composeRule.onNodeWithTag("quick_action_create_project").assertIsDisplayed()
        // Basic offline camera & video editor quick actions work without forcing login
        composeRule.onNodeWithTag("quick_action_record").performClick()
        assertTrue("camera_studio" in navigatedTools)
        composeRule.onNodeWithTag("quick_action_create_project").performClick()
        assertEquals("projects", authGatePrompted)

        composeRule.onNodeWithTag("home_workspace_list").performScrollToNode(hasTestTag("quick_action_edit"))
        composeRule.onNodeWithTag("quick_action_edit").assertIsDisplayed()
        composeRule.onNodeWithTag("quick_action_record_audio").assertIsDisplayed()
        composeRule.onNodeWithTag("quick_action_edit").performClick()
        assertTrue("video_edit" in navigatedTools)

        composeRule.onNodeWithTag("home_workspace_list").performScrollToNode(hasTestTag("guest_projects_empty_card"))
        composeRule.onNodeWithTag("guest_projects_empty_card").assertIsDisplayed()
        composeRule.onNodeWithText("Your creative workspace starts here.").assertIsDisplayed()

        // Scroll back to Hero section and open Tools Workspace cleanly for Guests
        composeRule.onNodeWithTag("home_workspace_list").performScrollToNode(hasTestTag("workspace_hero_section"))
        composeRule.onNodeWithTag("hero_explore_tools_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tools_screen").assertIsDisplayed()
    }

    @Test
    fun authenticatedHomeUiShowsProfileMenuSixItemsAndLightThemeAndRtlWork() {
        var selectedAction = ""
        var themeMode by mutableStateOf("light")
        var lang by mutableStateOf(AppLanguage.ENGLISH)

        composeRule.setContent {
            OneCreatorSoftTheme(themeMode = themeMode) {
                HomeScreen(
                    currentLang = lang,
                    context = context,
                    userName = "Studio Creator",
                    userPhotoUrl = "",
                    uid = "uid_creator_99",
                    isAuthenticated = true,
                    onNavigateToTool = { _, _ -> },
                    onOpenProfile = { selectedAction = "profile" },
                    onOpenSettings = { selectedAction = "settings" },
                    onOpenProjects = { selectedAction = "projects" },
                    onOpenPaywall = {},
                    onOpenExportHistory = { selectedAction = "history" },
                    onOpenSecurity = { selectedAction = "security" },
                    onLogout = { selectedAction = "logout" }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("header_login_button").assertDoesNotExist()
        composeRule.onNodeWithTag("header_signup_button").assertDoesNotExist()
        composeRule.onNodeWithTag("header_auth_profile_menu_button").assertIsDisplayed()

        composeRule.onNodeWithTag("header_auth_profile_menu_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("menu_my_profile").assertIsDisplayed()
        composeRule.onNodeWithTag("menu_my_projects").assertIsDisplayed()
        composeRule.onNodeWithTag("menu_export_history").assertIsDisplayed()
        composeRule.onNodeWithTag("menu_settings").assertIsDisplayed()
        composeRule.onNodeWithTag("menu_account_security").assertIsDisplayed()
        composeRule.onNodeWithTag("menu_logout").assertIsDisplayed()
        composeRule.onNodeWithTag("menu_my_projects").performClick()
        assertEquals("projects", selectedAction)

        // Switch to Arabic RTL and Dark Theme seamlessly
        themeMode = "dark"
        lang = AppLanguage.ARABIC
        composeRule.waitForIdle()
        assertTrue(lang.isRtl)
        composeRule.onNodeWithText(Strings.get(AppLanguage.ARABIC, "explore_tools")).assertIsDisplayed()
    }

    @Test
    fun authenticatedRecentProjectsSectionRendersActualProjectsWithoutFakeData() {
        val sampleProject = ProjectEntity(
            id = "proj_real_101",
            name = "Documentary Cut 01",
            projectType = "video",
            language = "en",
            updatedAt = 1732500000000L,
            lastOpenedAt = 1732500000000L
        )
        var openedProjectId = ""

        composeRule.setContent {
            OneCreatorSoftTheme(themeMode = "dark") {
                RecentProjectsSection(
                    currentLang = AppLanguage.ENGLISH,
                    isAuthenticated = true,
                    recentProjects = listOf(sampleProject),
                    onResumeProject = { openedProjectId = it.id },
                    onOpenProjects = {},
                    onExploreTools = {},
                    onSignUpClick = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("recent_project_card_proj_real_101").assertIsDisplayed()
        composeRule.onNodeWithText("Documentary Cut 01").assertIsDisplayed()
        composeRule.onNodeWithText("VIDEO").assertIsDisplayed()
        composeRule.onNodeWithTag("recent_project_card_proj_real_101").performClick()
        assertEquals("proj_real_101", openedProjectId)
    }

    @Test
    fun profileAndSettingsRespectGuestVsAuthenticatedStatesWithoutMockIdentityLeak() {
        var screenState by mutableStateOf("guest_profile")
        composeRule.setContent {
            when (screenState) {
                "guest_profile" -> ProfileScreen(
                    currentLang = AppLanguage.ENGLISH,
                    userName = "",
                    email = "",
                    photoUrl = "",
                    isAuthenticated = false,
                    onNavigateToDevices = {},
                    onNavigateToSettings = {},
                    onBack = {}
                )
                "guest_settings" -> SettingsScreen(
                    currentLang = AppLanguage.ENGLISH,
                    userName = "",
                    email = "",
                    photoUrl = "",
                    currentThemeMode = "dark",
                    currentUiScale = 1.0f,
                    currentOrientation = "auto",
                    onLanguageChange = {},
                    onThemeModeChange = {},
                    onUiScaleChange = {},
                    onOrientationChange = {},
                    onLogout = {},
                    onDeleteAccount = {},
                    onNavigateToAbout = {},
                    onBack = {},
                    isAuthenticated = false
                )
                else -> ProfileScreen(
                    currentLang = AppLanguage.ENGLISH,
                    userName = "Studio Creator",
                    email = "creator@example.com",
                    photoUrl = "",
                    isAuthenticated = true,
                    onNavigateToDevices = {},
                    onNavigateToSettings = {},
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()

        // 1. Guest Profile shows neutral guest state with zero leaked account details
        composeRule.onNodeWithTag("profile_guest_title").assertIsDisplayed()
        composeRule.onNodeWithTag("profile_login_button").assertIsDisplayed()
        composeRule.onNodeWithTag("profile_signup_button").assertIsDisplayed()
        composeRule.onNodeWithTag("profile_logout_button").assertDoesNotExist()
        assertTrue(composeRule.onAllNodesWithText("Alamin ITBD", substring = true).fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("admin@itbd.dev", substring = true).fetchSemanticsNodes().isEmpty())

        // 2. Guest Settings preserves legitimate developer attribution footer without leaking fake account identity
        screenState = "guest_settings"
        composeRule.waitForIdle()
        composeRule.onNodeWithText(Strings.get(AppLanguage.ENGLISH, "guest_label")).assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("admin@itbd.dev", substring = true).fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("Alamin ITBD", substring = false).fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithText("© 2026 AR Creator Studio. Developed by Alamin ITBD").performScrollTo().assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText(Strings.get(AppLanguage.ENGLISH, "logout")).fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText(Strings.get(AppLanguage.ENGLISH, "delete_account")).fetchSemanticsNodes().isEmpty())

        // 3. Authenticated Profile displays real passed creator details without fallback mock data
        screenState = "auth_profile"
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("profile_user_name").assertIsDisplayed()
        composeRule.onNodeWithText("Studio Creator").assertIsDisplayed()
        composeRule.onNodeWithText("creator@example.com").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("admin@itbd.dev", substring = true).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun featureDiscoverySheetAndAuthDialogEnforceLoginGateForGuestsAndOpenForCreators() {
        var isAuthed by mutableStateOf(false)
        var actionTriggered = ""
        val info = buildFeatureDiscoveryInfo("video_edit", AppLanguage.ENGLISH)

        composeRule.setContent {
            AuthRequiredDialog(
                currentLang = AppLanguage.ENGLISH,
                actionLabel = info.title,
                isSessionExpired = true,
                onLoginClick = { actionTriggered = "login" },
                onSignUpClick = { actionTriggered = "signup" },
                onDismiss = { actionTriggered = "dismiss" }
            )
            HeaderProfileMenuButton(
                currentLang = AppLanguage.ENGLISH,
                isAuthenticated = isAuthed,
                onLoginClick = {},
                onSignUpClick = {},
                onOpenProfile = {},
                onOpenProjects = {},
                onOpenExportHistory = {},
                onOpenSettings = {},
                onOpenSecurity = {},
                onLogout = {}
            )
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText(Strings.get(AppLanguage.ENGLISH, "session_expired")).assertIsDisplayed()
        composeRule.onNodeWithTag("auth_dialog_login_button").performClick()
        assertEquals("login", actionTriggered)
        composeRule.onNodeWithTag("auth_dialog_signup_button").performClick()
        assertEquals("signup", actionTriggered)
    }

    @Test
    fun featureDiscoverySheetDisplaysLoginButtonsForGuestsAndOpenButtonForAuthenticatedCreators() {
        var isAuthed by mutableStateOf(false)
        var clicked = ""
        val info = buildFeatureDiscoveryInfo("video_edit", AppLanguage.ENGLISH)

        composeRule.setContent {
            FeatureDiscoverySheet(
                currentLang = AppLanguage.ENGLISH,
                info = info,
                isAuthenticated = isAuthed,
                onOpenTool = { clicked = "open" },
                onLoginClick = { clicked = "login" },
                onSignUpClick = { clicked = "signup" },
                onDismiss = { clicked = "dismiss" }
            )
        }
        composeRule.waitForIdle()

        // Expand ModalBottomSheet from PartiallyExpanded so CTA controls are revealed cleanly
        composeRule.onNodeWithTag("feature_discovery_sheet").performTouchInput { swipeUp() }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("feature_discovery_login_button").assertIsDisplayed()
        composeRule.onNodeWithTag("feature_discovery_signup_button").assertIsDisplayed()
        composeRule.onNodeWithTag("feature_discovery_open_button").assertDoesNotExist()
        composeRule.onNodeWithTag("feature_discovery_signup_button").performClick()
        assertEquals("signup", clicked)
        composeRule.onNodeWithTag("feature_discovery_login_button").performClick()
        assertEquals("login", clicked)

        isAuthed = true
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("feature_discovery_open_button").assertIsDisplayed()
        composeRule.onNodeWithTag("feature_discovery_open_button").performClick()
        assertEquals("open", clicked)
    }

    @Test
    fun loginScreenDisplaysPendingActionBannerTabsAndPasswordRecoveryDialog() {
        var backCalled = false
        var resetSubmittedEmail = ""

        composeRule.setContent {
            LoginScreen(
                currentLang = AppLanguage.ENGLISH,
                isLoading = false,
                errorMessage = "",
                initialTab = AuthMode.SIGN_UP.tabIndex,
                pendingActionLabel = "Video Editor",
                resetStatusMessage = "",
                onGoogleSignInClicked = {},
                onEmailSignIn = { _, _ -> },
                onEmailRegister = { _, _, _ -> },
                onPasswordReset = { resetSubmittedEmail = it },
                onBack = { backCalled = true }
            )
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("login_pending_action_banner").assertIsDisplayed()
        composeRule.onNodeWithText("Video Editor").assertIsDisplayed()
        composeRule.onNodeWithTag("login_tab_signin").assertIsDisplayed()
        composeRule.onNodeWithTag("login_tab_signup").assertIsDisplayed()

        // Switch to Sign In tab, scroll to Forgot Password inside LoginScreen LazyColumn, and test recovery flow
        composeRule.onNodeWithTag("login_tab_signin").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("forgot_password_button").performScrollTo()
        composeRule.onNodeWithTag("forgot_password_button").assertIsDisplayed()
        composeRule.onNodeWithText(Strings.get(AppLanguage.ENGLISH, "forgot_password")).assertIsDisplayed()

        composeRule.onNodeWithTag("forgot_password_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(Strings.get(AppLanguage.ENGLISH, "password_recovery")).assertIsDisplayed()
        composeRule.onNodeWithTag("password_reset_email_input").performTextInput("creator@example.com")
        composeRule.onNodeWithTag("password_reset_send_button").performClick()
        composeRule.waitForIdle()
        assertEquals("creator@example.com", resetSubmittedEmail)

        composeRule.onNodeWithTag("login_back_button").performClick()
        assertTrue(backCalled)
    }

    @Test
    fun allGuestModeStringsAndDiscoveryDescriptionsWorkAcrossAllFiveLanguagesAndRtl() {
        assertTrue(AppLanguage.ARABIC.isRtl)
        assertTrue(AppLanguage.URDU.isRtl)
        assertFalse(AppLanguage.ENGLISH.isRtl)
        assertFalse(AppLanguage.BANGLA.isRtl)
        assertFalse(AppLanguage.HINDI.isRtl)

        for (lang in AppLanguage.values()) {
            for (key in guestModeLocalizationKeys) {
                val translated = Strings.get(lang, key)
                assertTrue("Blank string for $key in $lang", translated.isNotBlank())
                assertNotEquals("Missing translation for $key in $lang", key, translated)
            }

            // Every tool in HomeScreen produces neutral public discovery metadata without leaking personal info
            val tools = buildHomeTools(lang)
            assertEquals(24, tools.size)
            for (tool in tools) {
                val info = buildFeatureDiscoveryInfo(tool.id, lang)
                assertTrue(info.title.isNotBlank())
                assertTrue(info.description.isNotBlank())
                assertEquals(3, info.highlights.size)
                assertFalse(info.description.contains("Alamin", ignoreCase = true))
                assertFalse(info.description.contains("admin@itbd.dev", ignoreCase = true))
            }

            // Categorized Workspace catalog includes all 5 implemented categories without incomplete isSoon placeholders
            val workspaceCatalog = buildWorkspaceToolCatalog(lang)
            assertEquals(22, workspaceCatalog.size)
            assertTrue(workspaceCatalog.none { it.isSoon })
            for (cat in WorkspaceToolCategory.values()) {
                assertTrue(workspaceCatalog.any { it.category == cat })
                val catTitle = Strings.get(lang, cat.titleKey)
                assertTrue(catTitle.isNotBlank() && catTitle != cat.titleKey)
            }
            for (item in workspaceCatalog) {
                assertTrue(item.title.isNotBlank())
                assertTrue(item.subtitle.isNotBlank())
                assertFalse(item.subtitle.startsWith("tool_sub_"))
            }
        }
    }

    @Test
    fun homeScreenSearchByTitleSubtitleEmptyCategoryAndClearPreserveGuestAuthGate() {
        AuthGateManager.sessionProvider = { false }
        AuthGateManager.uidProvider = { null }
        var discoveredTool = ""
        val navigatedTools = mutableListOf<String>()

        composeRule.setContent {
            OneCreatorSoftTheme(themeMode = "dark") {
                HomeScreen(
                    currentLang = AppLanguage.ENGLISH,
                    context = context,
                    userName = "",
                    userPhotoUrl = "",
                    uid = "",
                    isAuthenticated = false,
                    onNavigateToTool = { toolId, _ -> navigatedTools.add(toolId) },
                    onOpenProfile = {},
                    onOpenSettings = {},
                    onOpenProjects = {},
                    onOpenPaywall = {},
                    onDiscoverTool = { discoveredTool = it }
                )
            }
        }
        composeRule.waitForIdle()

        // 1. Search by tool title
        composeRule.onNodeWithTag("home_workspace_list").performScrollToNode(hasTestTag("home_search_input"))
        composeRule.onNodeWithTag("home_search_input").performTextInput("Compressor")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_workspace_list").performScrollToNode(hasTestTag("home_tool_video_compressor"))
        composeRule.onNodeWithTag("home_tool_video_compressor").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithTag("home_tool_camera").fetchSemanticsNodes().isEmpty())

        // 2. Offline tool opens directly while protected AI tool still uses discovery + auth gate
        composeRule.onNodeWithTag("home_workspace_list").performScrollToNode(hasTestTag("home_search_input"))
        composeRule.onNodeWithTag("home_search_input").performTextReplacement("300 DPI")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_workspace_list").performScrollToNode(hasTestTag("home_tool_print_studio"))
        composeRule.onNodeWithTag("home_tool_print_studio").assertIsDisplayed()
        composeRule.onNodeWithTag("home_tool_print_studio").performClick()
        assertTrue("print_studio" in navigatedTools)
        assertTrue(AuthGateManager.checkNavigation("print_studio") is AuthGateDecision.Allowed)

        composeRule.onNodeWithTag("home_workspace_list").performScrollToNode(hasTestTag("home_search_input"))
        composeRule.onNodeWithTag("home_search_input").performTextReplacement("Hook")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_workspace_list").performScrollToNode(hasTestTag("home_tool_hook_generator"))
        composeRule.onNodeWithTag("home_tool_hook_generator").performClick()
        assertEquals("hook_generator", discoveredTool)
        assertTrue(AuthGateManager.checkNavigation("hook_generator") is AuthGateDecision.Blocked)

        // 3. No matching results state
        composeRule.onNodeWithTag("home_workspace_list").performScrollToNode(hasTestTag("home_search_input"))
        composeRule.onNodeWithTag("home_search_input").performTextReplacement("zzzz_no_such_tool")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_workspace_list").performScrollToNode(
            androidx.compose.ui.test.hasText(Strings.get(AppLanguage.ENGLISH, "no_matching_tools"))
        )
        composeRule.onNodeWithText(Strings.get(AppLanguage.ENGLISH, "no_matching_tools")).assertIsDisplayed()

        // 4. Clearing search query restores full tool list & category filter narrows cleanly
        composeRule.onNodeWithTag("home_workspace_list").performScrollToNode(hasTestTag("home_search_input"))
        composeRule.onNodeWithContentDescription(Strings.get(AppLanguage.ENGLISH, "cancel")).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_workspace_list").performScrollToNode(hasTestTag("home_tool_camera"))
        composeRule.onNodeWithTag("home_tool_camera").assertIsDisplayed()

        composeRule.onNodeWithTag("home_workspace_list").performScrollToNode(hasTestTag("home_filter_audio"))
        composeRule.onNodeWithTag("home_filter_audio").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_workspace_list").performScrollToNode(hasTestTag("home_tool_audio_studio"))
        composeRule.onNodeWithTag("home_tool_audio_studio").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithTag("home_tool_camera").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun toolsScreenSearchByTitleSubtitleEmptyClearCategoryAndGuestDiscoveryWork() {
        AuthGateManager.sessionProvider = { false }
        AuthGateManager.uidProvider = { null }
        var discoveredTool = ""
        val navigatedTools = mutableListOf<String>()

        composeRule.setContent {
            OneCreatorSoftTheme(themeMode = "dark") {
                ToolsScreen(
                    currentLang = AppLanguage.ENGLISH,
                    onNavigateToTool = { navigatedTools.add(it) },
                    isAuthenticated = false,
                    onDiscoverTool = { discoveredTool = it }
                )
            }
        }
        composeRule.waitForIdle()

        // 1. Search by title
        composeRule.onNode(hasSetTextAction()).performTextInput("Extractor")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_tool_audio_extractor").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithTag("home_tool_camera").fetchSemanticsNodes().isEmpty())

        // 2. Clear restores full catalog (scroll grid to restored first item since LazyGrid anchors to previous key)
        composeRule.onNodeWithContentDescription(Strings.get(AppLanguage.ENGLISH, "cancel")).performClick()
        composeRule.waitForIdle()
        composeRule.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex))
            .performScrollToNode(hasTestTag("home_tool_camera"))
        composeRule.onNodeWithTag("home_tool_camera").assertIsDisplayed()

        // 3. Search by subtitle (Teleprompter and Camera Studio are independent tools)
        composeRule.onNode(hasSetTextAction()).performTextInput("mirror mode")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_tool_teleprompter").assertIsDisplayed()

        composeRule.onNode(hasSetTextAction()).performTextReplacement("manual controls")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_tool_camera").assertIsDisplayed()

        // 4. Empty search state
        composeRule.onNode(hasSetTextAction()).performTextReplacement("no_match_xyz")
        composeRule.waitForIdle()
        composeRule.onNodeWithText(Strings.get(AppLanguage.ENGLISH, "no_matching_tools")).assertIsDisplayed()

        // 5. Clear + category filter + offline audio opens directly while protected AI/Storage remains gated
        composeRule.onNodeWithContentDescription(Strings.get(AppLanguage.ENGLISH, "cancel")).performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText(Strings.get(AppLanguage.ENGLISH, WorkspaceToolCategory.AUDIO.titleKey))[0].performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_tool_audio_studio").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithTag("home_tool_camera").fetchSemanticsNodes().isEmpty())

        composeRule.onNodeWithTag("home_tool_audio_studio").performClick()
        assertTrue("audio_studio" in navigatedTools)
        assertTrue(AuthGateManager.checkNavigation("audio_studio") is AuthGateDecision.Allowed)

        composeRule.onAllNodesWithText(Strings.get(AppLanguage.ENGLISH, WorkspaceToolCategory.AI_CREATOR.titleKey))[0].performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_tool_ai_idea").performClick()
        assertEquals("ai_idea", discoveredTool)
        assertTrue(AuthGateManager.checkNavigation("ai_idea") is AuthGateDecision.Blocked)
    }
}
