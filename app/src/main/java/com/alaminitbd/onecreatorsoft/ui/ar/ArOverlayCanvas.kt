package com.alaminitbd.onecreatorsoft.ui.ar

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alaminitbd.onecreatorsoft.ui.theme.NeonBlue
import com.alaminitbd.onecreatorsoft.ui.theme.NeonCyan
import com.alaminitbd.onecreatorsoft.ui.theme.NeonGreen
import com.alaminitbd.onecreatorsoft.ui.theme.NeonPink
import com.alaminitbd.onecreatorsoft.ui.theme.NeonPurple
import com.alaminitbd.onecreatorsoft.ui.theme.NeonYellow
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

fun ArElementAccent.toComposeColor(): Color = when (this) {
    ArElementAccent.CYAN -> NeonCyan
    ArElementAccent.GREEN -> NeonGreen
    ArElementAccent.BLUE -> NeonBlue
    ArElementAccent.VIOLET -> NeonPurple
    ArElementAccent.AMBER -> NeonYellow
}

@Composable
fun ArOverlayCanvas(
    uiState: ArSceneUiState,
    onTapNormalized: (Float, Float) -> Unit,
    onSelectElement: (String) -> Unit,
    onDragElementNormalized: (id: String, deltaNormX: Float, deltaNormY: Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val latestState by rememberUpdatedState(uiState)
    val latestOnTap by rememberUpdatedState(onTapNormalized)
    val latestOnSelect by rememberUpdatedState(onSelectElement)
    val latestOnDrag by rememberUpdatedState(onDragElementNormalized)

    val pulseTransition = rememberInfiniteTransition(label = "ar_reticle_pulse")
    val reticlePulse by pulseTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "reticle_scale"
    )

    var activeDragElementId by remember { mutableStateOf<String?>(null) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .testTag("ar_overlay_canvas")
    ) {
        val density = LocalDensity.current
        val widthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val heightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val minDim = min(widthPx, heightPx)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(widthPx, heightPx) {
                    detectTapGestures { offset ->
                        val normX = (offset.x / widthPx).coerceIn(0f, 1f)
                        val normY = (offset.y / heightPx).coerceIn(0f, 1f)
                        latestOnTap(normX, normY)
                    }
                }
                .pointerInput(widthPx, heightPx) {
                    detectDragGestures(
                        onDragStart = { startOffset ->
                            val normX = startOffset.x / widthPx
                            val normY = startOffset.y / heightPx
                            val hit = latestState.elements
                                .asReversed()
                                .filter { it.isVisible }
                                .firstOrNull { el ->
                                    hypot(el.pose.x - normX, el.pose.y - normY) <=
                                        0.10f * el.pose.scale.coerceAtLeast(0.8f)
                                }
                            val target = hit ?: latestState.selectedElement
                            if (target != null) {
                                activeDragElementId = target.id
                                latestOnSelect(target.id)
                            }
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            val targetId = activeDragElementId ?: return@detectDragGestures
                            latestOnDrag(
                                targetId,
                                dragAmount.x / widthPx,
                                dragAmount.y / heightPx
                            )
                        },
                        onDragEnd = { activeDragElementId = null },
                        onDragCancel = { activeDragElementId = null }
                    )
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                if (latestState.showFloorGrid) {
                    drawPerspectiveSurfaceGrid()
                }
                if (latestState.showReticle) {
                    drawTrackingReticle(pulse = reticlePulse)
                }
                if (latestState.showAxesGizmo) {
                    drawCoordinateAxesGizmo()
                }
                latestState.elements
                    .filter { it.isVisible }
                    .forEach { element ->
                        drawArPlaceholderElement(
                            element = element,
                            isSelected = element.id == latestState.selectedElementId,
                            baseDimensionPx = minDim
                        )
                    }
            }

            // Crisp floating labels above visible AR elements (with HUD visible or selected)
            if (uiState.isHudVisible) {
                uiState.elements
                    .filter { it.isVisible }
                    .forEach { element ->
                        val isSelected = element.id == uiState.selectedElementId
                        val accentColor = element.accent.toComposeColor()
                        val centerX = (element.pose.x * widthPx).roundToInt()
                        val baseSizePx = minDim * 0.14f * (element.pose.scale / element.pose.zDepth)
                        val labelOffsetY = ((element.pose.y * heightPx) - baseSizePx * 0.92f - 42f)
                            .roundToInt()
                            .coerceIn(72, (heightPx - 140f).roundToInt().coerceAtLeast(72))
                        val labelOffsetX = (centerX - 88)
                            .coerceIn(16, (widthPx - 190f).roundToInt().coerceAtLeast(16))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .offset { IntOffset(labelOffsetX, labelOffsetY) }
                                .background(
                                    color = if (isSelected) {
                                        Color(0xD90F172A)
                                    } else {
                                        Color(0x990F172A)
                                    },
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .border(
                                    width = if (isSelected) 1.2.dp else 0.7.dp,
                                    color = if (isSelected) accentColor else accentColor.copy(alpha = 0.45f),
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = element.label,
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                ),
                                maxLines = 1
                            )
                            if (element.isLocked) {
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.Default.Lock,
                                    contentDescription = null,
                                    tint = accentColor,
                                    modifier = Modifier.size(11.dp)
                                )
                            }
                        }
                    }
            }
        }
    }
}

private fun DrawScope.drawPerspectiveSurfaceGrid() {
    val horizonY = size.height * 0.56f
    val bottomY = size.height * 0.96f
    val vanishX = size.width * 0.5f
    val gridColor = NeonCyan.copy(alpha = 0.19f)
    val accentLineColor = NeonCyan.copy(alpha = 0.34f)

    // Subtle plane wash
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color.Transparent, NeonCyan.copy(alpha = 0.06f)),
            startY = horizonY,
            endY = bottomY
        ),
        topLeft = Offset(0f, horizonY),
        size = Size(size.width, bottomY - horizonY)
    )

    // Horizon plane boundary
    drawLine(
        color = accentLineColor,
        start = Offset(size.width * 0.12f, horizonY),
        end = Offset(size.width * 0.88f, horizonY),
        strokeWidth = 1.2.dp.toPx(),
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f))
    )

    // Horizontal perspective depth bands
    val bands = 6
    for (i in 1..bands) {
        val t = i.toFloat() / bands.toFloat()
        val curvedT = t * t
        val y = horizonY + (bottomY - horizonY) * curvedT
        val halfSpan = size.width * (0.28f + 0.44f * curvedT)
        drawLine(
            color = gridColor.copy(alpha = 0.12f + 0.16f * curvedT),
            start = Offset((vanishX - halfSpan).coerceAtLeast(0f), y),
            end = Offset((vanishX + halfSpan).coerceAtMost(size.width), y),
            strokeWidth = 1.dp.toPx()
        )
    }

    // Converging perspective rays
    val rays = 8
    for (i in -rays / 2..rays / 2) {
        val norm = i.toFloat() / (rays / 2f)
        val topX = vanishX + norm * (size.width * 0.24f)
        val botX = vanishX + norm * (size.width * 0.78f)
        drawLine(
            color = if (i == 0) accentLineColor else gridColor,
            start = Offset(topX, horizonY),
            end = Offset(botX, bottomY),
            strokeWidth = if (i == 0) 1.4.dp.toPx() else 1.dp.toPx()
        )
    }
}

private fun DrawScope.drawTrackingReticle(pulse: Float) {
    val cx = size.width * 0.5f
    val cy = size.height * 0.5f
    val radius = min(size.width, size.height) * 0.065f * pulse
    val bracketLen = radius * 0.48f
    val reticleColor = Color.White.copy(alpha = 0.72f)
    val stroke = 1.6.dp.toPx()

    // Center crosshair dot
    drawCircle(
        color = NeonCyan.copy(alpha = 0.85f),
        radius = 2.5.dp.toPx(),
        center = Offset(cx, cy)
    )

    // Dashed outer ring
    drawCircle(
        color = NeonCyan.copy(alpha = 0.35f),
        radius = radius * 0.65f,
        center = Offset(cx, cy),
        style = Stroke(
            width = 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))
        )
    )

    // Four view-finder corners
    val left = cx - radius
    val right = cx + radius
    val top = cy - radius
    val bottom = cy + radius

    // Top-left
    drawLine(reticleColor, Offset(left, top), Offset(left + bracketLen, top), stroke, StrokeCap.Round)
    drawLine(reticleColor, Offset(left, top), Offset(left, top + bracketLen), stroke, StrokeCap.Round)
    // Top-right
    drawLine(reticleColor, Offset(right, top), Offset(right - bracketLen, top), stroke, StrokeCap.Round)
    drawLine(reticleColor, Offset(right, top), Offset(right, top + bracketLen), stroke, StrokeCap.Round)
    // Bottom-left
    drawLine(reticleColor, Offset(left, bottom), Offset(left + bracketLen, bottom), stroke, StrokeCap.Round)
    drawLine(reticleColor, Offset(left, bottom), Offset(left, bottom - bracketLen), stroke, StrokeCap.Round)
    // Bottom-right
    drawLine(reticleColor, Offset(right, bottom), Offset(right - bracketLen, bottom), stroke, StrokeCap.Round)
    drawLine(reticleColor, Offset(right, bottom), Offset(right, bottom - bracketLen), stroke, StrokeCap.Round)
}

private fun DrawScope.drawCoordinateAxesGizmo() {
    val origin = Offset(size.width * 0.11f, size.height * 0.24f)
    val axisLen = min(size.width, size.height) * 0.055f
    val strokeW = 2.2.dp.toPx()

    // Origin hub
    drawCircle(
        color = Color.White.copy(alpha = 0.85f),
        radius = 3.2.dp.toPx(),
        center = origin
    )

    // +X axis (right-down perspective)
    drawLine(
        color = NeonPink,
        start = origin,
        end = Offset(origin.x + axisLen, origin.y + axisLen * 0.22f),
        strokeWidth = strokeW,
        cap = StrokeCap.Round
    )
    // +Y axis (up)
    drawLine(
        color = NeonGreen,
        start = origin,
        end = Offset(origin.x, origin.y - axisLen),
        strokeWidth = strokeW,
        cap = StrokeCap.Round
    )
    // +Z axis (depth diagonal)
    drawLine(
        color = NeonCyan,
        start = origin,
        end = Offset(origin.x - axisLen * 0.65f, origin.y + axisLen * 0.45f),
        strokeWidth = strokeW,
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawArPlaceholderElement(
    element: ArSceneElement,
    isSelected: Boolean,
    baseDimensionPx: Float
) {
    val cx = element.pose.x * size.width
    val cy = element.pose.y * size.height
    val depthFactor = (1f / element.pose.zDepth.coerceAtLeast(0.5f))
    val elementSize = baseDimensionPx * 0.15f * element.pose.scale * depthFactor
    val color = element.accent.toComposeColor()
    val angleRad = element.pose.rotationDeg * (PI / 180.0).toFloat()

    when (element.type) {
        ArElementType.SURFACE_ANCHOR -> drawSurfaceAnchor(cx, cy, elementSize, color)
        ArElementType.WIREFRAME_CUBE -> drawWireframeCube(cx, cy, elementSize, angleRad, color)
        ArElementType.SPATIAL_ORB -> drawSpatialOrb(cx, cy, elementSize, angleRad, color)
        ArElementType.GUIDE_CARD -> drawGuideCard(cx, cy, elementSize, angleRad, color)
        ArElementType.STAGE_LIGHT -> drawStageLight(cx, cy, elementSize, color)
    }

    if (isSelected) {
        val boxHalf = elementSize * 0.92f
        val left = cx - boxHalf
        val top = cy - boxHalf
        val right = cx + boxHalf
        val bottom = cy + boxHalf
        val corner = boxHalf * 0.34f
        val stroke = 2.dp.toPx()

        drawRect(
            color = color.copy(alpha = 0.08f),
            topLeft = Offset(left, top),
            size = Size(boxHalf * 2f, boxHalf * 2f)
        )
        drawLine(color, Offset(left, top), Offset(left + corner, top), stroke, StrokeCap.Round)
        drawLine(color, Offset(left, top), Offset(left, top + corner), stroke, StrokeCap.Round)
        drawLine(color, Offset(right, top), Offset(right - corner, top), stroke, StrokeCap.Round)
        drawLine(color, Offset(right, top), Offset(right, top + corner), stroke, StrokeCap.Round)
        drawLine(color, Offset(left, bottom), Offset(left + corner, bottom), stroke, StrokeCap.Round)
        drawLine(color, Offset(left, bottom), Offset(left, bottom - corner), stroke, StrokeCap.Round)
        drawLine(color, Offset(right, bottom), Offset(right - corner, bottom), stroke, StrokeCap.Round)
        drawLine(color, Offset(right, bottom), Offset(right, bottom - corner), stroke, StrokeCap.Round)
    }
}

private fun DrawScope.drawSurfaceAnchor(cx: Float, cy: Float, r: Float, color: Color) {
    val rx = r * 0.95f
    val ry = r * 0.42f
    drawOval(
        color = color.copy(alpha = 0.22f),
        topLeft = Offset(cx - rx, cy - ry),
        size = Size(rx * 2f, ry * 2f)
    )
    drawOval(
        color = color,
        topLeft = Offset(cx - rx, cy - ry),
        size = Size(rx * 2f, ry * 2f),
        style = Stroke(width = 2.dp.toPx())
    )
    drawOval(
        color = color.copy(alpha = 0.7f),
        topLeft = Offset(cx - rx * 0.55f, cy - ry * 0.55f),
        size = Size(rx * 1.1f, ry * 1.1f),
        style = Stroke(width = 1.4.dp.toPx())
    )
    // Vertical anchor pin
    drawLine(
        color = color,
        start = Offset(cx, cy),
        end = Offset(cx, cy - r * 0.85f),
        strokeWidth = 2.2.dp.toPx(),
        cap = StrokeCap.Round
    )
    drawCircle(
        color = color,
        radius = 5.dp.toPx(),
        center = Offset(cx, cy - r * 0.85f)
    )
}

private fun DrawScope.drawWireframeCube(
    cx: Float,
    cy: Float,
    r: Float,
    angleRad: Float,
    color: Color
) {
    val half = r * 0.52f
    val depthX = cos(angleRad + 0.55f) * half * 0.52f
    val depthY = -sin(angleRad + 0.55f).coerceIn(0.25f, 0.85f) * half * 0.48f

    val fTL = Offset(cx - half, cy - half)
    val fTR = Offset(cx + half, cy - half)
    val fBR = Offset(cx + half, cy + half)
    val fBL = Offset(cx - half, cy + half)

    val bTL = Offset(fTL.x + depthX, fTL.y + depthY)
    val bTR = Offset(fTR.x + depthX, fTR.y + depthY)
    val bBR = Offset(fBR.x + depthX, fBR.y + depthY)
    val bBL = Offset(fBL.x + depthX, fBL.y + depthY)

    // Translucent top & front faces
    val topFace = Path().apply {
        moveTo(fTL.x, fTL.y)
        lineTo(bTL.x, bTL.y)
        lineTo(bTR.x, bTR.y)
        lineTo(fTR.x, fTR.y)
        close()
    }
    drawPath(topFace, color = color.copy(alpha = 0.18f))

    val frontFace = Path().apply {
        moveTo(fTL.x, fTL.y)
        lineTo(fTR.x, fTR.y)
        lineTo(fBR.x, fBR.y)
        lineTo(fBL.x, fBL.y)
        close()
    }
    drawPath(frontFace, color = color.copy(alpha = 0.12f))

    val backStroke = 1.4.dp.toPx()
    val frontStroke = 2.2.dp.toPx()

    // Back edges
    drawLine(color.copy(alpha = 0.5f), bTL, bTR, backStroke)
    drawLine(color.copy(alpha = 0.5f), bTR, bBR, backStroke)
    drawLine(color.copy(alpha = 0.5f), bBR, bBL, backStroke)
    drawLine(color.copy(alpha = 0.5f), bBL, bTL, backStroke)

    // Depth connectors
    drawLine(color.copy(alpha = 0.8f), fTL, bTL, backStroke)
    drawLine(color.copy(alpha = 0.8f), fTR, bTR, backStroke)
    drawLine(color.copy(alpha = 0.8f), fBR, bBR, backStroke)
    drawLine(color.copy(alpha = 0.8f), fBL, bBL, backStroke)

    // Front edges
    drawLine(color, fTL, fTR, frontStroke, StrokeCap.Round)
    drawLine(color, fTR, fBR, frontStroke, StrokeCap.Round)
    drawLine(color, fBR, fBL, frontStroke, StrokeCap.Round)
    drawLine(color, fBL, fTL, frontStroke, StrokeCap.Round)
}

private fun DrawScope.drawSpatialOrb(
    cx: Float,
    cy: Float,
    r: Float,
    angleRad: Float,
    color: Color
) {
    val rad = r * 0.62f
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color.White.copy(alpha = 0.45f), color.copy(alpha = 0.25f), color.copy(alpha = 0.05f)),
            center = Offset(cx - rad * 0.28f, cy - rad * 0.28f),
            radius = rad * 1.15f
        ),
        radius = rad,
        center = Offset(cx, cy)
    )
    drawCircle(
        color = color,
        radius = rad,
        center = Offset(cx, cy),
        style = Stroke(width = 2.dp.toPx())
    )
    // Equator ellipse
    drawOval(
        color = color.copy(alpha = 0.75f),
        topLeft = Offset(cx - rad, cy - rad * 0.34f),
        size = Size(rad * 2f, rad * 0.68f),
        style = Stroke(width = 1.4.dp.toPx())
    )
    // Meridian ellipse
    val merWidth = (rad * 0.5f + cos(angleRad) * rad * 0.2f).coerceAtLeast(rad * 0.25f)
    drawOval(
        color = color.copy(alpha = 0.65f),
        topLeft = Offset(cx - merWidth, cy - rad),
        size = Size(merWidth * 2f, rad * 2f),
        style = Stroke(width = 1.3.dp.toPx())
    )
}

private fun DrawScope.drawGuideCard(
    cx: Float,
    cy: Float,
    r: Float,
    angleRad: Float,
    color: Color
) {
    val w = r * 0.92f
    val h = r * 0.56f
    val skew = sin(angleRad) * r * 0.14f
    val tl = Offset(cx - w, cy - h + skew)
    val tr = Offset(cx + w, cy - h - skew)
    val br = Offset(cx + w, cy + h - skew)
    val bl = Offset(cx - w, cy + h + skew)

    val cardPath = Path().apply {
        moveTo(tl.x, tl.y)
        lineTo(tr.x, tr.y)
        lineTo(br.x, br.y)
        lineTo(bl.x, bl.y)
        close()
    }
    drawPath(cardPath, color = color.copy(alpha = 0.16f))
    drawPath(cardPath, color = color, style = Stroke(width = 2.dp.toPx()))

    // Placeholder media bars inside guide card
    drawLine(
        color = color.copy(alpha = 0.65f),
        start = Offset(cx - w * 0.55f, cy - h * 0.2f),
        end = Offset(cx + w * 0.55f, cy - h * 0.2f),
        strokeWidth = 2.dp.toPx(),
        cap = StrokeCap.Round
    )
    drawLine(
        color = color.copy(alpha = 0.45f),
        start = Offset(cx - w * 0.55f, cy + h * 0.25f),
        end = Offset(cx + w * 0.15f, cy + h * 0.25f),
        strokeWidth = 1.6.dp.toPx(),
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawStageLight(cx: Float, cy: Float, r: Float, color: Color) {
    val emitterR = r * 0.28f
    val beamBottomY = cy + r * 1.1f
    val beamHalfW = r * 0.72f

    // Beam cone
    val beamPath = Path().apply {
        moveTo(cx, cy)
        lineTo(cx - beamHalfW, beamBottomY)
        lineTo(cx + beamHalfW, beamBottomY)
        close()
    }
    drawPath(
        path = beamPath,
        brush = Brush.verticalGradient(
            colors = listOf(color.copy(alpha = 0.36f), Color.Transparent),
            startY = cy,
            endY = beamBottomY
        )
    )

    // Light emitter diamond
    val diamond = Path().apply {
        moveTo(cx, cy - emitterR)
        lineTo(cx + emitterR, cy)
        lineTo(cx, cy + emitterR)
        lineTo(cx - emitterR, cy)
        close()
    }
    drawPath(diamond, color = color.copy(alpha = 0.35f))
    drawPath(diamond, color = color, style = Stroke(width = 2.dp.toPx()))
}
