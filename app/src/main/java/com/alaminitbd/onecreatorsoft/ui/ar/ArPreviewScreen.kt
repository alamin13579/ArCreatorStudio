package com.alaminitbd.onecreatorsoft.ui.ar

import android.Manifest
import android.content.pm.PackageManager
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Circle
import androidx.compose.material.icons.filled.CropDin
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Flare
import androidx.compose.material.icons.filled.GridOff
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.PinDrop
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import com.alaminitbd.onecreatorsoft.ui.components.AppLogo
import com.alaminitbd.onecreatorsoft.ui.theme.NeonCyan
import com.alaminitbd.onecreatorsoft.ui.theme.NeonGreen
import com.alaminitbd.onecreatorsoft.ui.theme.NeonYellow

private const val AR_PREVIEW_TAG = "ArPreviewScreen"

@Composable
fun ArPreviewScreen(
    currentLang: AppLanguage,
    onBack: () -> Unit,
    controller: ArSceneController = remember { ArSceneController() }
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by controller.uiState.collectAsStateWithLifecycle()
    val layoutDirection = if (currentLang.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    BackHandler {
        onBack()
    }

    CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
        if (!hasCameraPermission) {
            ArPermissionRequiredScreen(
                currentLang = currentLang,
                onGrantClicked = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                onBack = onBack
            )
            return@CompositionLocalProvider
        }

        var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }

        DisposableEffect(lifecycleOwner, previewViewRef, uiState.isBackCamera, hasCameraPermission) {
            val previewView = previewViewRef
            if (!hasCameraPermission || previewView == null) {
                onDispose { }
            } else {
                var boundProvider: ProcessCameraProvider? = null
                var disposed = false
                val providerFuture = ProcessCameraProvider.getInstance(context)
                providerFuture.addListener(
                    {
                        if (disposed) return@addListener
                        try {
                            val cameraProvider = providerFuture.get()
                            boundProvider = cameraProvider

                            val preferredSelector = if (uiState.isBackCamera) {
                                CameraSelector.DEFAULT_BACK_CAMERA
                            } else {
                                CameraSelector.DEFAULT_FRONT_CAMERA
                            }

                            val selector = when {
                                cameraProvider.hasCamera(preferredSelector) -> preferredSelector
                                cameraProvider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) ->
                                    CameraSelector.DEFAULT_BACK_CAMERA
                                cameraProvider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) ->
                                    CameraSelector.DEFAULT_FRONT_CAMERA
                                else -> null
                            }

                            if (selector == null) {
                                controller.onPreviewStateChanged(
                                    ArPreviewBindState.UNAVAILABLE,
                                    Strings.get(currentLang, "ar_camera_unavailable_hint")
                                )
                                return@addListener
                            }

                            val preview = Preview.Builder().build().also {
                                it.surfaceProvider = previewView.surfaceProvider
                            }

                            cameraProvider.unbindAll()
                            cameraProvider.bindToLifecycle(lifecycleOwner, selector, preview)
                            controller.onPreviewStateChanged(ArPreviewBindState.LIVE_CAMERA, null)
                        } catch (t: Throwable) {
                            Log.w(AR_PREVIEW_TAG, "Unable to bind CameraX AR preview", t)
                            controller.onPreviewStateChanged(
                                ArPreviewBindState.UNAVAILABLE,
                                t.localizedMessage ?: Strings.get(currentLang, "ar_camera_unavailable_hint")
                            )
                        }
                    },
                    ContextCompat.getMainExecutor(context)
                )

                onDispose {
                    disposed = true
                    try {
                        boundProvider?.unbindAll()
                    } catch (_: Throwable) {
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF060B16))
                .testTag("ar_preview_root")
        ) {
            // 1. Live CameraX Preview Layer (TextureView COMPATIBLE mode blends cleanly with Compose Canvas)
            AndroidView(
                factory = { ctx ->
                    PreviewView(ctx).apply {
                        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                        previewViewRef = this
                    }
                },
                update = { view ->
                    previewViewRef = view
                },
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("ar_camerax_preview")
            )

            // Fallback spatial studio backdrop when hardware camera is unavailable (e.g., headless devices)
            if (uiState.previewBindState == ArPreviewBindState.UNAVAILABLE) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color(0xFF0A1224),
                                    Color(0xFF0E1A32),
                                    Color(0xFF070D19)
                                )
                            )
                        )
                )
            }

            // 2. Placeholder AR Overlay Layer (grid, coordinate triad, reticle, interactive spatial elements)
            ArOverlayCanvas(
                uiState = uiState,
                onTapNormalized = { x, y -> controller.selectOrPlaceAt(x, y) },
                onSelectElement = { id -> controller.selectElement(id) },
                onDragElementNormalized = { id, dx, dy -> controller.moveElementBy(id, dx, dy) },
                modifier = Modifier.fillMaxSize()
            )

            // 3. Edge-to-Edge Translucent Floating HUD
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .displayCutoutPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Top Bar + Quick Spatial Toggles
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f, fill = false)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color(0xB30F172A),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
                            ) {
                                IconButton(
                                    onClick = onBack,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("ar_back_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = Strings.get(currentLang, "back"),
                                        tint = Color.White
                                    )
                                }
                            }

                            AnimatedVisibility(visible = uiState.isHudVisible, enter = fadeIn(), exit = fadeOut()) {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = Color(0xB30F172A),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    when (uiState.previewBindState) {
                                                        ArPreviewBindState.LIVE_CAMERA -> NeonGreen
                                                        ArPreviewBindState.INITIALIZING -> NeonYellow
                                                        ArPreviewBindState.UNAVAILABLE -> NeonCyan
                                                    }
                                                )
                                        )
                                        Column {
                                            Text(
                                                text = Strings.get(currentLang, "ar_preview_title"),
                                                color = Color.White,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            val statusText = when (uiState.trackingStatus) {
                                                ArTrackingStatus.SCANNING_SURFACE ->
                                                    Strings.get(currentLang, "ar_status_scanning")
                                                ArTrackingStatus.ANCHOR_READY,
                                                ArTrackingStatus.COMPOSING ->
                                                    "${Strings.get(currentLang, "ar_status_ready")} (${uiState.elements.size})"
                                            }
                                            Text(
                                                text = statusText,
                                                color = Color(0xFF94A3B8),
                                                fontSize = 11.sp,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Compact Top-Right Toolbar
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = Color(0xB30F172A),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            ) {
                                if (uiState.isHudVisible) {
                                    IconButton(
                                        onClick = { controller.toggleFloorGrid() },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("ar_toggle_grid_button")
                                    ) {
                                        Icon(
                                            imageVector = if (uiState.showFloorGrid) Icons.Default.GridOn else Icons.Default.GridOff,
                                            contentDescription = Strings.get(currentLang, "ar_grid_toggle"),
                                            tint = if (uiState.showFloorGrid) NeonCyan else Color(0xFF94A3B8)
                                        )
                                    }
                                    IconButton(
                                        onClick = { controller.toggleAxesGizmo() },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("ar_toggle_axes_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Layers,
                                            contentDescription = Strings.get(currentLang, "ar_axes_toggle"),
                                            tint = if (uiState.showAxesGizmo) NeonGreen else Color(0xFF94A3B8)
                                        )
                                    }
                                    IconButton(
                                        onClick = { controller.toggleReticle() },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("ar_toggle_reticle_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.CenterFocusStrong,
                                            contentDescription = Strings.get(currentLang, "ar_reticle_toggle"),
                                            tint = if (uiState.showReticle) NeonYellow else Color(0xFF94A3B8)
                                        )
                                    }
                                    IconButton(
                                        onClick = { controller.toggleCameraLens() },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("ar_flip_camera_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Cameraswitch,
                                            contentDescription = Strings.get(currentLang, "ar_flip_camera"),
                                            tint = Color.White
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { controller.toggleHudVisibility() },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("ar_toggle_hud_button")
                                ) {
                                    Icon(
                                        imageVector = if (uiState.isHudVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                        contentDescription = Strings.get(currentLang, "ar_toggle_hud"),
                                        tint = Color.White
                                    )
                                }
                            }
                        }
                    }

                    if (uiState.previewBindState == ArPreviewBindState.UNAVAILABLE && uiState.isHudVisible) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xCC1E293B),
                            border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.45f)),
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        ) {
                            Text(
                                text = Strings.get(currentLang, "ar_camera_unavailable_hint"),
                                color = Color(0xFFE2E8F0),
                                fontSize = 12.sp,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                // Bottom Composition Controls
                AnimatedVisibility(
                    visible = uiState.isHudVisible,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 640.dp)
                            .align(Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Selected Element Inspector Bar
                        val selected = uiState.selectedElement
                        if (selected != null) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = Color(0xCC0F172A),
                                border = BorderStroke(1.dp, selected.accent.toComposeColor().copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ar_inspector_bar")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = selected.label,
                                            color = Color.White,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 13.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${"%.2f".format(selected.pose.scale)}x · ${Strings.get(currentLang, "ar_depth_label")} ${"%.1f".format(selected.pose.zDepth)}m",
                                            color = Color(0xFF94A3B8),
                                            fontSize = 11.sp
                                        )
                                    }

                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = { controller.scaleSelected(-0.15f) },
                                            enabled = !selected.isLocked,
                                            modifier = Modifier
                                                .size(48.dp)
                                                .testTag("ar_scale_down_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Remove,
                                                contentDescription = Strings.get(currentLang, "ar_scale_down"),
                                                tint = if (selected.isLocked) Color(0xFF475569) else Color.White
                                            )
                                        }
                                        IconButton(
                                            onClick = { controller.scaleSelected(0.15f) },
                                            enabled = !selected.isLocked,
                                            modifier = Modifier
                                                .size(48.dp)
                                                .testTag("ar_scale_up_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Add,
                                                contentDescription = Strings.get(currentLang, "ar_scale_up"),
                                                tint = if (selected.isLocked) Color(0xFF475569) else Color.White
                                            )
                                        }
                                        IconButton(
                                            onClick = { controller.rotateSelected(15f) },
                                            enabled = !selected.isLocked,
                                            modifier = Modifier
                                                .size(48.dp)
                                                .testTag("ar_rotate_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.RotateRight,
                                                contentDescription = Strings.get(currentLang, "ar_rotate_element"),
                                                tint = if (selected.isLocked) Color(0xFF475569) else NeonCyan
                                            )
                                        }
                                        IconButton(
                                            onClick = { controller.toggleSelectedLock() },
                                            modifier = Modifier
                                                .size(48.dp)
                                                .testTag("ar_lock_button")
                                        ) {
                                            Icon(
                                                imageVector = if (selected.isLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                                                contentDescription = Strings.get(currentLang, "ar_lock_element"),
                                                tint = if (selected.isLocked) NeonYellow else Color.White
                                            )
                                        }
                                        IconButton(
                                            onClick = { controller.removeSelectedElement() },
                                            modifier = Modifier
                                                .size(48.dp)
                                                .testTag("ar_delete_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.DeleteOutline,
                                                contentDescription = Strings.get(currentLang, "ar_delete_element"),
                                                tint = Color(0xFFF87171)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Element Placement Dock
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = Color(0xD90F172A),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    ArElementType.values().forEach { type ->
                                        val isActive = uiState.activePlacementType == type
                                        val label = Strings.get(currentLang, type.labelKey)
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = if (isActive) Color(0x3338BDF8) else Color(0xFF172136),
                                            border = BorderStroke(
                                                1.dp,
                                                if (isActive) NeonCyan else Color(0xFF263350)
                                            ),
                                            modifier = Modifier
                                                .height(48.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .clickable { controller.setActivePlacementType(type) }
                                                .testTag("ar_type_${type.name.lowercase()}")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Icon(
                                                    imageVector = iconForArType(type),
                                                    contentDescription = label,
                                                    tint = if (isActive) NeonCyan else Color(0xFFCBD5E1),
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Text(
                                                    text = label,
                                                    color = if (isActive) Color.White else Color(0xFFCBD5E1),
                                                    fontSize = 12.sp,
                                                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = Strings.get(currentLang, "ar_tap_to_place_hint"),
                                        color = Color(0xFF94A3B8),
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = Color(0xFF172136),
                                            border = BorderStroke(1.dp, Color(0xFF263350)),
                                            modifier = Modifier
                                                .height(48.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .clickable { controller.resetScene() }
                                                .testTag("ar_reset_scene_button")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Refresh,
                                                    contentDescription = Strings.get(currentLang, "ar_reset_scene"),
                                                    tint = Color(0xFFCBD5E1),
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Text(
                                                    text = Strings.get(currentLang, "ar_reset_scene"),
                                                    color = Color(0xFFCBD5E1),
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Medium
                                                )
                                            }
                                        }

                                        Button(
                                            onClick = {
                                                controller.placeElementAt(
                                                    normX = 0.5f,
                                                    normY = 0.52f,
                                                    type = uiState.activePlacementType
                                                )
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                                            shape = RoundedCornerShape(12.dp),
                                            contentPadding = PaddingValues(horizontal = 14.dp),
                                            modifier = Modifier
                                                .height(48.dp)
                                                .testTag("ar_add_element_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Add,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = Strings.get(currentLang, "ar_add_element"),
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun iconForArType(type: ArElementType): ImageVector = when (type) {
    ArElementType.SURFACE_ANCHOR -> Icons.Default.PinDrop
    ArElementType.WIREFRAME_CUBE -> Icons.Default.ViewInAr
    ArElementType.SPATIAL_ORB -> Icons.Default.Circle
    ArElementType.GUIDE_CARD -> Icons.Default.CropDin
    ArElementType.STAGE_LIGHT -> Icons.Default.Flare
}

@Composable
private fun ArPermissionRequiredScreen(
    currentLang: AppLanguage,
    onGrantClicked: () -> Unit,
    onBack: () -> Unit
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AppLogo(
                size = 44.dp,
                contentDescription = Strings.get(currentLang, "app_name")
            )
            Spacer(modifier = Modifier.height(16.dp))
            Icon(
                imageVector = Icons.Default.ViewInAr,
                contentDescription = Strings.get(currentLang, "ar_preview_title"),
                tint = NeonCyan,
                modifier = Modifier.size(64.dp)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = Strings.get(currentLang, "ar_camera_permission_title"),
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = Strings.get(currentLang, "ar_camera_permission_desc"),
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(24.dp))
            Button(
                onClick = onGrantClicked,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth(0.8f)
                    .height(48.dp)
                    .testTag("ar_permission_grant_button")
            ) {
                Text(
                    text = Strings.get(currentLang, "grant_permission"),
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            TextButton(
                onClick = onBack,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("ar_permission_back_button")
            ) {
                Text(
                    text = Strings.get(currentLang, "cancel"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
