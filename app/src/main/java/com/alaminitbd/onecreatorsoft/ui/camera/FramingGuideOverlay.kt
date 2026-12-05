package com.alaminitbd.onecreatorsoft.ui.camera

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun FramingGuideOverlay(
    guide: FramingGuide,
    showGrid: Boolean = true,
    showSensorNote: Boolean = true,
    modifier: Modifier = Modifier
) {
    if (guide == FramingGuide.NONE && !showGrid) return

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val totalWidth = constraints.maxWidth.toFloat()
        val totalHeight = constraints.maxHeight.toFloat()

        if (totalWidth <= 0 || totalHeight <= 0) return@BoxWithConstraints

        val guideRect: Rect = if (guide.aspectRatio > 0f) {
            val targetRatio = guide.aspectRatio
            val screenRatio = totalWidth / totalHeight

            val rectW: Float
            val rectH: Float
            if (screenRatio > targetRatio) {
                // Screen is wider than target: constrain height
                rectH = totalHeight * 0.88f
                rectW = rectH * targetRatio
            } else {
                // Screen is narrower than target: constrain width
                rectW = totalWidth * 0.94f
                rectH = rectW / targetRatio
            }

            val left = (totalWidth - rectW) / 2f
            val top = (totalHeight - rectH) / 2f
            Rect(left, top, left + rectW, top + rectH)
        } else {
            Rect(0f, 0f, totalWidth, totalHeight)
        }

        Canvas(modifier = Modifier.fillMaxSize()) {
            if (guide.aspectRatio > 0f) {
                // 1. Darkened mask outside the framing guide
                val maskColor = Color.Black.copy(alpha = 0.55f)
                val fullPath = Path().apply {
                    addRect(Rect(0f, 0f, size.width, size.height))
                }
                val guidePath = Path().apply {
                    addRect(guideRect)
                }
                val combinedMask = Path.combine(
                    operation = androidx.compose.ui.graphics.PathOperation.Difference,
                    path1 = fullPath,
                    path2 = guidePath
                )
                drawPath(path = combinedMask, color = maskColor)

                // 2. Framing border around guide rect
                drawRect(
                    color = Color(0xFF38BDF8).copy(alpha = 0.75f),
                    topLeft = guideRect.topLeft,
                    size = guideRect.size,
                    style = Stroke(width = 2.dp.toPx())
                )
            }

            // 3. Rule of Thirds Grid inside guideRect
            if (showGrid) {
                val gridColor = Color.White.copy(alpha = 0.25f)
                val colStep = guideRect.width / 3f
                val rowStep = guideRect.height / 3f

                // Vertical grid lines
                drawLine(
                    color = gridColor,
                    start = Offset(guideRect.left + colStep, guideRect.top),
                    end = Offset(guideRect.left + colStep, guideRect.bottom),
                    strokeWidth = 1.dp.toPx()
                )
                drawLine(
                    color = gridColor,
                    start = Offset(guideRect.left + colStep * 2, guideRect.top),
                    end = Offset(guideRect.left + colStep * 2, guideRect.bottom),
                    strokeWidth = 1.dp.toPx()
                )

                // Horizontal grid lines
                drawLine(
                    color = gridColor,
                    start = Offset(guideRect.left, guideRect.top + rowStep),
                    end = Offset(guideRect.right, guideRect.top + rowStep),
                    strokeWidth = 1.dp.toPx()
                )
                drawLine(
                    color = gridColor,
                    start = Offset(guideRect.left, guideRect.top + rowStep * 2),
                    end = Offset(guideRect.right, guideRect.top + rowStep * 2),
                    strokeWidth = 1.dp.toPx()
                )
            }
        }

        // Informational label
        if (guide != FramingGuide.NONE && showSensorNote) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color.Black.copy(alpha = 0.7f),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 120.dp)
            ) {
                Text(
                    text = "${guide.label} Guide (Recording sensor captures full frame)",
                    color = Color.White.copy(alpha = 0.8f),
                    fontSize = 10.sp,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}
