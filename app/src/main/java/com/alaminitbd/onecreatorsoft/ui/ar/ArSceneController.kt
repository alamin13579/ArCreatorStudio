package com.alaminitbd.onecreatorsoft.ui.ar

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.hypot

class ArSceneController {

    private var nextSequence = 4

    private val _uiState = MutableStateFlow(
        ArSceneUiState(
            elements = defaultSceneElements(),
            selectedElementId = "ar_cube_1"
        )
    )
    val uiState: StateFlow<ArSceneUiState> = _uiState.asStateFlow()

    fun onPreviewStateChanged(state: ArPreviewBindState, errorMessage: String? = null) {
        _uiState.update { current ->
            current.copy(
                previewBindState = state,
                cameraErrorMessage = errorMessage
            )
        }
    }

    fun toggleCameraLens() {
        _uiState.update { current ->
            current.copy(
                isBackCamera = !current.isBackCamera,
                previewBindState = ArPreviewBindState.INITIALIZING,
                cameraErrorMessage = null
            )
        }
    }

    fun toggleFloorGrid() {
        _uiState.update { it.copy(showFloorGrid = !it.showFloorGrid) }
    }

    fun toggleAxesGizmo() {
        _uiState.update { it.copy(showAxesGizmo = !it.showAxesGizmo) }
    }

    fun toggleReticle() {
        _uiState.update { it.copy(showReticle = !it.showReticle) }
    }

    fun toggleHudVisibility() {
        _uiState.update { it.copy(isHudVisible = !it.isHudVisible) }
    }

    fun toggleTapToPlace() {
        _uiState.update { it.copy(tapToPlaceEnabled = !it.tapToPlaceEnabled) }
    }

    fun setActivePlacementType(type: ArElementType) {
        _uiState.update { it.copy(activePlacementType = type) }
    }

    fun selectElement(id: String?) {
        _uiState.update { current ->
            val resolvedId = if (id != null && current.elements.any { it.id == id }) id else null
            current.copy(selectedElementId = resolvedId)
        }
    }

    fun selectOrPlaceAt(normX: Float, normY: Float) {
        val current = _uiState.value
        val hit = findElementAt(current.elements, normX, normY)
        if (hit != null) {
            selectElement(hit.id)
            return
        }
        if (current.tapToPlaceEnabled) {
            placeElementAt(normX, normY, current.activePlacementType)
        }
    }

    fun placeElementAt(
        normX: Float,
        normY: Float,
        type: ArElementType = _uiState.value.activePlacementType
    ): ArSceneElement {
        val index = nextSequence++
        val element = ArSceneElement(
            id = "ar_${type.name.lowercase()}_$index",
            type = type,
            label = "${defaultLabelPrefix(type)} #$index",
            pose = ArNormalizedPose(
                x = normX,
                y = normY,
                zDepth = if (type == ArElementType.STAGE_LIGHT) 0.9f else 1.0f,
                scale = 1.0f,
                rotationDeg = 0f
            ).clamped(),
            accent = accentForType(type)
        )
        _uiState.update { current ->
            current.copy(
                elements = current.elements + element,
                selectedElementId = element.id
            )
        }
        return element
    }

    fun moveElementBy(id: String, deltaNormX: Float, deltaNormY: Float) {
        _uiState.update { current ->
            val updated = current.elements.map { el ->
                if (el.id == id && !el.isLocked) {
                    el.copy(
                        pose = el.pose.copy(
                            x = el.pose.x + deltaNormX,
                            y = el.pose.y + deltaNormY
                        ).clamped()
                    )
                } else {
                    el
                }
            }
            current.copy(elements = updated)
        }
    }

    fun scaleSelected(deltaScale: Float) {
        updateSelectedPose { el ->
            el.copy(pose = el.pose.copy(scale = el.pose.scale + deltaScale).clamped())
        }
    }

    fun adjustSelectedDepth(deltaDepth: Float) {
        updateSelectedPose { el ->
            el.copy(pose = el.pose.copy(zDepth = el.pose.zDepth + deltaDepth).clamped())
        }
    }

    fun rotateSelected(deltaDeg: Float) {
        updateSelectedPose { el ->
            el.copy(pose = el.pose.copy(rotationDeg = el.pose.rotationDeg + deltaDeg).clamped())
        }
    }

    fun toggleSelectedLock() {
        _uiState.update { current ->
            val selId = current.selectedElementId ?: return@update current
            current.copy(
                elements = current.elements.map { el ->
                    if (el.id == selId) el.copy(isLocked = !el.isLocked) else el
                }
            )
        }
    }

    fun toggleSelectedVisibility() {
        _uiState.update { current ->
            val selId = current.selectedElementId ?: return@update current
            current.copy(
                elements = current.elements.map { el ->
                    if (el.id == selId) el.copy(isVisible = !el.isVisible) else el
                }
            )
        }
    }

    fun removeSelectedElement() {
        _uiState.update { current ->
            val selId = current.selectedElementId ?: return@update current
            val remaining = current.elements.filterNot { it.id == selId }
            current.copy(
                elements = remaining,
                selectedElementId = remaining.lastOrNull()?.id
            )
        }
    }

    fun resetScene() {
        nextSequence = 4
        val defaults = defaultSceneElements()
        _uiState.update { current ->
            current.copy(
                elements = defaults,
                selectedElementId = defaults.firstOrNull()?.id,
                showFloorGrid = true,
                showAxesGizmo = true,
                showReticle = true
            )
        }
    }

    fun findElementAt(
        elements: List<ArSceneElement>,
        normX: Float,
        normY: Float,
        hitRadiusNorm: Float = 0.09f
    ): ArSceneElement? {
        return elements
            .asReversed()
            .filter { it.isVisible }
            .firstOrNull { el ->
                hypot(el.pose.x - normX, el.pose.y - normY) <= hitRadiusNorm * el.pose.scale.coerceAtLeast(0.8f)
            }
    }

    private fun updateSelectedPose(transform: (ArSceneElement) -> ArSceneElement) {
        _uiState.update { current ->
            val selId = current.selectedElementId ?: return@update current
            current.copy(
                elements = current.elements.map { el ->
                    if (el.id == selId && !el.isLocked) transform(el) else el
                }
            )
        }
    }

    companion object {
        fun defaultSceneElements(): List<ArSceneElement> = listOf(
            ArSceneElement(
                id = "ar_cube_1",
                type = ArElementType.WIREFRAME_CUBE,
                label = "Subject Volume",
                pose = ArNormalizedPose(x = 0.50f, y = 0.50f, zDepth = 1.0f, scale = 1.05f, rotationDeg = 12f),
                accent = ArElementAccent.CYAN
            ),
            ArSceneElement(
                id = "ar_anchor_2",
                type = ArElementType.SURFACE_ANCHOR,
                label = "Floor Anchor",
                pose = ArNormalizedPose(x = 0.50f, y = 0.70f, zDepth = 0.9f, scale = 1.0f, rotationDeg = 0f),
                accent = ArElementAccent.GREEN
            ),
            ArSceneElement(
                id = "ar_light_3",
                type = ArElementType.STAGE_LIGHT,
                label = "Key Light",
                pose = ArNormalizedPose(x = 0.76f, y = 0.27f, zDepth = 1.1f, scale = 0.95f, rotationDeg = 0f),
                accent = ArElementAccent.AMBER
            )
        )

        private fun defaultLabelPrefix(type: ArElementType): String = when (type) {
            ArElementType.SURFACE_ANCHOR -> "Anchor"
            ArElementType.WIREFRAME_CUBE -> "Prop Cube"
            ArElementType.SPATIAL_ORB -> "Orb"
            ArElementType.GUIDE_CARD -> "Frame Card"
            ArElementType.STAGE_LIGHT -> "Key Light"
        }

        private fun accentForType(type: ArElementType): ArElementAccent = when (type) {
            ArElementType.SURFACE_ANCHOR -> ArElementAccent.GREEN
            ArElementType.WIREFRAME_CUBE -> ArElementAccent.CYAN
            ArElementType.SPATIAL_ORB -> ArElementAccent.VIOLET
            ArElementType.GUIDE_CARD -> ArElementAccent.BLUE
            ArElementType.STAGE_LIGHT -> ArElementAccent.AMBER
        }
    }
}
