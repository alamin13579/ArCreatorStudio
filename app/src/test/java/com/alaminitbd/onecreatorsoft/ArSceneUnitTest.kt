package com.alaminitbd.onecreatorsoft

import com.alaminitbd.onecreatorsoft.auth.AuthGateDecision
import com.alaminitbd.onecreatorsoft.auth.AuthGateManager
import com.alaminitbd.onecreatorsoft.auth.ProtectedOperation
import com.alaminitbd.onecreatorsoft.auth.RouteAccess
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import com.alaminitbd.onecreatorsoft.ui.ar.ArElementType
import com.alaminitbd.onecreatorsoft.ui.ar.ArNormalizedPose
import com.alaminitbd.onecreatorsoft.ui.ar.ArPreviewBindState
import com.alaminitbd.onecreatorsoft.ui.ar.ArSceneController
import com.alaminitbd.onecreatorsoft.ui.ar.ArTrackingStatus
import com.alaminitbd.onecreatorsoft.ui.components.buildFeatureDiscoveryInfo
import com.alaminitbd.onecreatorsoft.ui.screens.buildHomeTools
import com.alaminitbd.onecreatorsoft.ui.screens.buildWorkspaceToolCatalog
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArSceneUnitTest {

    @After
    fun tearDown() {
        AuthGateManager.resetDefaultProviders()
    }

    @Test
    fun initialSceneProvidesPlaceholderElementsAndTrackingLifecycle() {
        val controller = ArSceneController()
        val initial = controller.uiState.value

        assertEquals(3, initial.elements.size)
        assertNotNull(initial.selectedElement)
        assertEquals(ArPreviewBindState.INITIALIZING, initial.previewBindState)
        assertEquals(ArTrackingStatus.SCANNING_SURFACE, initial.trackingStatus)
        assertTrue(initial.showFloorGrid)
        assertTrue(initial.showAxesGizmo)
        assertTrue(initial.showReticle)
        assertTrue(initial.isHudVisible)

        controller.onPreviewStateChanged(ArPreviewBindState.LIVE_CAMERA)
        assertEquals(ArTrackingStatus.COMPOSING, controller.uiState.value.trackingStatus)
    }

    @Test
    fun normalizedPoseClampsCoordinatesScaleDepthAndWrapsRotation() {
        val clamped = ArNormalizedPose(
            x = -0.5f,
            y = 1.4f,
            zDepth = 5.0f,
            scale = 0.1f,
            rotationDeg = -30f
        ).clamped()

        assertEquals(ArNormalizedPose.MIN_NORM_X, clamped.x, 0.0001f)
        assertEquals(ArNormalizedPose.MAX_NORM_Y, clamped.y, 0.0001f)
        assertEquals(ArNormalizedPose.MAX_DEPTH, clamped.zDepth, 0.0001f)
        assertEquals(ArNormalizedPose.MIN_SCALE, clamped.scale, 0.0001f)
        assertEquals(330f, clamped.rotationDeg, 0.0001f)
    }

    @Test
    fun tapSelectsExistingElementOrPlacesNewPlaceholderElement() {
        val controller = ArSceneController()
        controller.selectElement("ar_cube_1")

        // Tap near ar_anchor_2 (0.50f, 0.70f) -> selects existing anchor instead of spawning
        controller.selectOrPlaceAt(0.51f, 0.69f)
        assertEquals(3, controller.uiState.value.elements.size)
        assertEquals("ar_anchor_2", controller.uiState.value.selectedElementId)

        // Tap empty region -> spawns active placement type (WIREFRAME_CUBE)
        controller.setActivePlacementType(ArElementType.SPATIAL_ORB)
        controller.selectOrPlaceAt(0.22f, 0.35f)
        val afterPlace = controller.uiState.value
        assertEquals(4, afterPlace.elements.size)
        val placed = afterPlace.selectedElement!!
        assertEquals(ArElementType.SPATIAL_ORB, placed.type)
        assertEquals(0.22f, placed.pose.x, 0.0001f)
        assertEquals(0.35f, placed.pose.y, 0.0001f)
    }

    @Test
    fun lockPreventsTransformAndUnlockRestoresEditingAndResetRestoresDefaults() {
        val controller = ArSceneController()
        val targetId = "ar_cube_1"
        controller.selectElement(targetId)
        val beforePose = controller.uiState.value.selectedElement!!.pose

        controller.toggleSelectedLock()
        assertTrue(controller.uiState.value.selectedElement!!.isLocked)

        controller.moveElementBy(targetId, 0.15f, -0.10f)
        controller.scaleSelected(0.4f)
        controller.rotateSelected(45f)
        controller.adjustSelectedDepth(0.3f)

        // Pose must remain unchanged while locked
        assertEquals(beforePose, controller.uiState.value.selectedElement!!.pose)

        // Unlock and edit
        controller.toggleSelectedLock()
        controller.moveElementBy(targetId, 0.10f, -0.05f)
        controller.scaleSelected(0.25f)
        controller.rotateSelected(30f)
        val editedPose = controller.uiState.value.selectedElement!!.pose
        assertEquals(beforePose.x + 0.10f, editedPose.x, 0.0001f)
        assertEquals(beforePose.y - 0.05f, editedPose.y, 0.0001f)
        assertEquals(beforePose.scale + 0.25f, editedPose.scale, 0.0001f)
        assertEquals(beforePose.rotationDeg + 30f, editedPose.rotationDeg, 0.0001f)

        // Remove and reset
        controller.removeSelectedElement()
        assertEquals(2, controller.uiState.value.elements.size)
        assertFalse(controller.uiState.value.elements.any { it.id == targetId })

        controller.resetScene()
        assertEquals(3, controller.uiState.value.elements.size)
        assertEquals(targetId, controller.uiState.value.selectedElementId)
    }

    @Test
    fun togglesSwitchHudGridAxesReticleAndCameraLensCleanly() {
        val controller = ArSceneController()
        controller.onPreviewStateChanged(ArPreviewBindState.LIVE_CAMERA)

        controller.toggleFloorGrid()
        controller.toggleAxesGizmo()
        controller.toggleReticle()
        controller.toggleHudVisibility()
        controller.toggleTapToPlace()
        controller.toggleCameraLens()

        val state = controller.uiState.value
        assertFalse(state.showFloorGrid)
        assertFalse(state.showAxesGizmo)
        assertFalse(state.showReticle)
        assertFalse(state.isHudVisible)
        assertFalse(state.tapToPlaceEnabled)
        assertFalse(state.isBackCamera)
        assertEquals(ArPreviewBindState.INITIALIZING, state.previewBindState)

        // Tap-to-place disabled means tapping empty space won't add elements
        controller.selectOrPlaceAt(0.18f, 0.25f)
        assertEquals(3, controller.uiState.value.elements.size)

        controller.selectElement(null)
        assertNull(controller.uiState.value.selectedElement)
    }

    @Test
    fun arPreviewIsWiredInAuthGateAndCatalogAcrossAllFiveLanguages() {
        assertEquals("ar_preview", AuthGateManager.mapToolIdToRoute("ar_preview"))
        assertEquals(ProtectedOperation.CAMERA_RECORD, AuthGateManager.mapToolIdToOperation("ar_preview"))
        assertEquals(RouteAccess.PROTECTED, AuthGateManager.classifyRoute("ar_preview"))

        AuthGateManager.sessionProvider = { false }
        AuthGateManager.uidProvider = { null }
        assertTrue(AuthGateManager.checkNavigation("ar_preview") is AuthGateDecision.Blocked)

        AuthGateManager.sessionProvider = { true }
        AuthGateManager.uidProvider = { "uid_creator_1" }
        assertTrue(AuthGateManager.checkNavigation("ar_preview") is AuthGateDecision.Allowed)

        val requiredKeys = listOf(
            "tool_ar_preview",
            "tool_sub_ar_preview",
            "feature_desc_ar_preview",
            "ar_preview_title",
            "ar_status_scanning",
            "ar_status_ready",
            "ar_camera_unavailable_hint",
            "ar_camera_permission_title",
            "ar_camera_permission_desc",
            "ar_grid_toggle",
            "ar_axes_toggle",
            "ar_reticle_toggle",
            "ar_flip_camera",
            "ar_toggle_hud",
            "ar_tap_to_place_hint",
            "ar_element_anchor",
            "ar_element_cube",
            "ar_element_orb",
            "ar_element_card",
            "ar_element_light",
            "ar_add_element",
            "ar_reset_scene",
            "ar_scale_down",
            "ar_scale_up",
            "ar_rotate_element",
            "ar_lock_element",
            "ar_delete_element",
            "ar_depth_label"
        )

        for (lang in AppLanguage.values()) {
            for (key in requiredKeys) {
                val resolved = Strings.get(lang, key)
                assertTrue("Blank string for $key in $lang", resolved.isNotBlank())
                assertNotEquals("Missing translation for $key in $lang", key, resolved)
            }

            assertTrue(buildHomeTools(lang).any { it.id == "ar_preview" && !it.isSoon })
            assertTrue(buildWorkspaceToolCatalog(lang).any { it.id == "ar_preview" && !it.isSoon })
            val discovery = buildFeatureDiscoveryInfo("ar_preview", lang)
            assertEquals("ar_preview", discovery.toolId)
            assertFalse(discovery.isComingSoon)
            assertTrue(discovery.description.isNotBlank())
        }
    }
}
