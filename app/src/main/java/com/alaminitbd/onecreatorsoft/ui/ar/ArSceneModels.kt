package com.alaminitbd.onecreatorsoft.ui.ar

enum class ArElementType(val labelKey: String) {
    SURFACE_ANCHOR("ar_element_anchor"),
    WIREFRAME_CUBE("ar_element_cube"),
    SPATIAL_ORB("ar_element_orb"),
    GUIDE_CARD("ar_element_card"),
    STAGE_LIGHT("ar_element_light")
}

enum class ArElementAccent {
    CYAN,
    GREEN,
    BLUE,
    VIOLET,
    AMBER
}

enum class ArPreviewBindState {
    INITIALIZING,
    LIVE_CAMERA,
    UNAVAILABLE
}

enum class ArTrackingStatus {
    SCANNING_SURFACE,
    ANCHOR_READY,
    COMPOSING
}

data class ArNormalizedPose(
    val x: Float = 0.5f,
    val y: Float = 0.5f,
    val zDepth: Float = 1.0f,
    val scale: Float = 1.0f,
    val rotationDeg: Float = 0f
) {
    fun clamped(): ArNormalizedPose {
        val wrappedRotation = ((rotationDeg % 360f) + 360f) % 360f
        return copy(
            x = x.coerceIn(MIN_NORM_X, MAX_NORM_X),
            y = y.coerceIn(MIN_NORM_Y, MAX_NORM_Y),
            zDepth = zDepth.coerceIn(MIN_DEPTH, MAX_DEPTH),
            scale = scale.coerceIn(MIN_SCALE, MAX_SCALE),
            rotationDeg = wrappedRotation
        )
    }

    companion object {
        const val MIN_NORM_X = 0.08f
        const val MAX_NORM_X = 0.92f
        const val MIN_NORM_Y = 0.14f
        const val MAX_NORM_Y = 0.84f
        const val MIN_DEPTH = 0.5f
        const val MAX_DEPTH = 2.0f
        const val MIN_SCALE = 0.55f
        const val MAX_SCALE = 2.2f
    }
}

data class ArSceneElement(
    val id: String,
    val type: ArElementType,
    val label: String,
    val pose: ArNormalizedPose,
    val accent: ArElementAccent,
    val isLocked: Boolean = false,
    val isVisible: Boolean = true
)

data class ArSceneUiState(
    val previewBindState: ArPreviewBindState = ArPreviewBindState.INITIALIZING,
    val cameraErrorMessage: String? = null,
    val isBackCamera: Boolean = true,
    val showFloorGrid: Boolean = true,
    val showAxesGizmo: Boolean = true,
    val showReticle: Boolean = true,
    val isHudVisible: Boolean = true,
    val tapToPlaceEnabled: Boolean = true,
    val activePlacementType: ArElementType = ArElementType.WIREFRAME_CUBE,
    val elements: List<ArSceneElement> = emptyList(),
    val selectedElementId: String? = null
) {
    val selectedElement: ArSceneElement?
        get() = elements.firstOrNull { it.id == selectedElementId }

    val trackingStatus: ArTrackingStatus
        get() = when {
            previewBindState == ArPreviewBindState.INITIALIZING -> ArTrackingStatus.SCANNING_SURFACE
            elements.isEmpty() -> ArTrackingStatus.ANCHOR_READY
            else -> ArTrackingStatus.COMPOSING
        }
}
