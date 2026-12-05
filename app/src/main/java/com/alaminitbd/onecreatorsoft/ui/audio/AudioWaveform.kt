package com.alaminitbd.onecreatorsoft.ui.audio

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color

@Composable
fun AudioWaveform(
    amplitudes: List<Float>,
    waveColor: Color = Color(0xFF00E5FF),
    modifier: Modifier = Modifier,
    barWidth: Float = 2.5f,
    gap: Float = 1.5f
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (amplitudes.isEmpty() || w <= 0 || h <= 0) return@Canvas

        val barCount = amplitudes.size
        val totalSlot = barWidth + gap
        val scale = w / (barCount * totalSlot).coerceAtLeast(1f)

        for (i in 0 until barCount) {
            val amp = amplitudes[i].coerceIn(0.08f, 1.0f)
            val barH = amp * h * 0.85f
            val x = i * totalSlot * scale + (barWidth / 2f)
            val yStart = (h - barH) / 2f
            val yEnd = (h + barH) / 2f

            drawLine(
                color = waveColor,
                start = Offset(x, yStart),
                end = Offset(x, yEnd),
                strokeWidth = barWidth
            )
        }
    }
}
