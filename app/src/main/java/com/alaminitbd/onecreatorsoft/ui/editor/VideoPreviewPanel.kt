package com.alaminitbd.onecreatorsoft.ui.editor

import android.media.MediaPlayer
import android.media.PlaybackParams
import android.net.Uri
import android.os.Build
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import kotlin.math.abs

@Composable
fun VideoPreviewPanel(
    state: VideoEditorState,
    onTogglePlayPause: () -> Unit,
    modifier: Modifier = Modifier
) {
    var accumulatedMs = 0L
    var activeClip: TimelineClip? = null
    var activeClipOffsetMs = 0L

    for (clip in state.clips) {
        val clipDuration = clip.durationMs.coerceAtLeast(100L)
        if (state.currentPositionMs >= accumulatedMs && state.currentPositionMs < accumulatedMs + clipDuration) {
            activeClip = clip
            activeClipOffsetMs = state.currentPositionMs - accumulatedMs
            break
        }
        accumulatedMs += clipDuration
    }

    if (activeClip == null && state.clips.isNotEmpty()) {
        activeClip = state.clips.last()
        activeClipOffsetMs = activeClip.durationMs
    }

    val cropRatioFloat = when (activeClip?.cropRatio) {
        "9:16" -> 9f / 16f
        "1:1" -> 1f
        "4:5" -> 4f / 5f
        else -> 16f / 9f
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(245.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xFF0F172A))
            .border(1.dp, Color(0xFF334155), RoundedCornerShape(20.dp)),
        contentAlignment = Alignment.Center
    ) {
        if (state.clips.isEmpty()) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Movie,
                    contentDescription = null,
                    tint = Color(0xFF38BDF8),
                    modifier = Modifier.size(52.dp)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "No clips on timeline",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
                Text(
                    text = "Add media assets to preview and edit",
                    color = Color(0xFF94A3B8),
                    fontSize = 12.sp
                )
            }
        } else {
            val clip = activeClip!!
            val sourceSeekMs = clip.startTimeMs + (activeClipOffsetMs * clip.speed).toLong()
            val fadeAlpha = computePreviewTransitionAlpha(clip, activeClipOffsetMs)
            var mediaPlayerRef by remember(clip.id) { mutableStateOf<MediaPlayer?>(null) }

            val activeBgm = state.audioTracks.firstOrNull { !it.isMuted && it.volume > 0.01f }
            var bgmPlayer by remember(activeBgm?.id, activeBgm?.mediaUri) { mutableStateOf<MediaPlayer?>(null) }

            DisposableEffect(activeBgm?.id, activeBgm?.mediaUri) {
                onDispose {
                    runCatching {
                        bgmPlayer?.let {
                            if (it.isPlaying) it.stop()
                            it.release()
                        }
                    }
                    bgmPlayer = null
                }
            }

            val previewContext = androidx.compose.ui.platform.LocalContext.current
            LaunchedEffect(activeBgm?.id, activeBgm?.mediaUri) {
                runCatching {
                    bgmPlayer?.let {
                        if (it.isPlaying) it.stop()
                        it.release()
                    }
                }
                bgmPlayer = null
                val track = activeBgm ?: return@LaunchedEffect
                if (track.mediaUri.isBlank()) return@LaunchedEffect
                runCatching {
                    val mp = MediaPlayer()
                    val uri = Uri.parse(track.mediaUri)
                    if (uri.scheme == "file" || uri.scheme.isNullOrBlank()) {
                        mp.setDataSource(uri.path ?: track.mediaUri)
                    } else {
                        mp.setDataSource(previewContext, uri)
                    }
                    mp.isLooping = track.loopToMatchTimeline
                    mp.prepareAsync()
                    mp.setOnPreparedListener { prepared ->
                        val v = track.volume.coerceIn(0f, 1f)
                        prepared.setVolume(v, v)
                        bgmPlayer = prepared
                    }
                    mp.setOnErrorListener { _, _, _ -> true }
                }
            }

            LaunchedEffect(state.isPlaying, state.currentPositionMs, activeBgm?.volume, activeBgm?.isMuted, bgmPlayer) {
                val mp = bgmPlayer ?: return@LaunchedEffect
                val track = activeBgm ?: return@LaunchedEffect
                runCatching {
                    val v = if (track.isMuted) 0f else track.volume.coerceIn(0f, 1f)
                    mp.setVolume(v, v)
                    val inBgmWindow = state.currentPositionMs >= track.timelineStartMs
                    if (state.isPlaying && inBgmWindow && !track.isMuted) {
                        val relMs = (state.currentPositionMs - track.timelineStartMs + track.trimStartMs).toInt()
                        if (!mp.isPlaying) {
                            if (mp.duration > 0) {
                                mp.seekTo(relMs % mp.duration.coerceAtLeast(1))
                            }
                            mp.start()
                        }
                    } else if (mp.isPlaying) {
                        mp.pause()
                    }
                }
            }

            LaunchedEffect(clip.volume, clip.isMuted, clip.speed, mediaPlayerRef) {
                val mp = mediaPlayerRef ?: return@LaunchedEffect
                try {
                    val v = if (clip.isMuted) 0f else clip.volume.coerceIn(0f, 1f)
                    mp.setVolume(v, v)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && abs(clip.speed - 1.0f) > 0.01f) {
                        mp.playbackParams = PlaybackParams().setSpeed(clip.speed.coerceIn(0.25f, 4f))
                    }
                } catch (_: Throwable) {}
            }

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxHeight(0.92f)
                    .aspectRatio(cropRatioFloat)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                val containerW = maxWidth
                val containerH = maxHeight

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(fadeAlpha)
                        .rotate(clip.rotation.toFloat()),
                    contentAlignment = Alignment.Center
                ) {
                    key(clip.id, clip.mediaUri) {
                        AndroidView(
                            factory = { ctx ->
                                VideoView(ctx).apply {
                                    val uri = Uri.parse(clip.mediaUri)
                                    setOnErrorListener { _, _, _ -> true }
                                    setVideoURI(uri)
                                    setOnPreparedListener { mp ->
                                        mediaPlayerRef = mp
                                        val v = if (clip.isMuted) 0f else clip.volume.coerceIn(0f, 1f)
                                        mp.setVolume(v, v)
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && abs(clip.speed - 1.0f) > 0.01f) {
                                            runCatching {
                                                mp.playbackParams = PlaybackParams().setSpeed(clip.speed.coerceIn(0.25f, 4f))
                                            }
                                        }
                                        mp.seekTo(sourceSeekMs.toInt())
                                        if (state.isPlaying) mp.start() else mp.pause()
                                    }
                                }
                            },
                            update = { view ->
                                if (state.isPlaying) {
                                    if (!view.isPlaying) view.start()
                                } else {
                                    if (view.isPlaying) view.pause()
                                    val currentPos = runCatching { view.currentPosition }.getOrDefault(0)
                                    if (abs(currentPos - sourceSeekMs.toInt()) > 400) {
                                        runCatching { view.seekTo(sourceSeekMs.toInt()) }
                                    }
                                }
                            },
                            onRelease = { view ->
                                mediaPlayerRef = null
                                runCatching { view.stopPlayback() }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    // Preview color filter tint / brightness approximation overlay
                    val tintOverlay = previewFilterTintColor(clip)
                    if (tintOverlay != Color.Transparent) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(tintOverlay)
                        )
                    }
                }

                // Active Image Overlays rendered at normalized (xPos, yPos)
                state.imageOverlays.filter { state.currentPositionMs in it.startMs..it.endMs }.forEach { img ->
                    val sizeDp = (minOf(containerW.value, containerH.value) * img.scale.coerceIn(0.1f, 0.7f)).dp
                    val offsetX = ((img.xPos - 0.5f) * containerW.value).dp
                    val offsetY = ((img.yPos - 0.5f) * containerH.value).dp
                    AsyncImage(
                        model = Uri.parse(img.imageUri),
                        contentDescription = img.displayName,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .offset(x = offsetX, y = offsetY)
                            .size(sizeDp)
                            .alpha(img.alpha.coerceIn(0.1f, 1f))
                    )
                }

                // Active Text Overlays rendered at normalized (xPos, yPos)
                state.textOverlays.filter { state.currentPositionMs in it.startMs..it.endMs }.forEach { overlay ->
                    val offsetX = ((overlay.xPos - 0.5f) * containerW.value).dp
                    val offsetY = ((overlay.yPos - 0.5f) * containerH.value).dp
                    Box(
                        modifier = Modifier
                            .offset(x = offsetX, y = offsetY)
                            .background(Color(overlay.backgroundColor), RoundedCornerShape(6.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = overlay.text,
                            color = Color(overlay.textColor),
                            fontSize = (overlay.fontSize * 0.65f).sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                // Active Subtitles
                val activeSubtitle = state.subtitles.find { state.currentPositionMs in it.startMs..it.endMs }
                if (activeSubtitle != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 10.dp, start = 8.dp, end = 8.dp)
                            .background(Color(0xCC000000), RoundedCornerShape(4.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = activeSubtitle.text,
                            color = Color(0xFFFFEB3B),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            // Top Status & Badge Info Overlay
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .background(Color(0xAA000000), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    val filterLabel = if (!clip.colorFilter.equals("None", true)) " • ${clip.colorFilter}" else ""
                    val fadeLabel = if (ClipTransitionType.fromValue(clip.transition) != ClipTransitionType.CUT) " • ${clip.transition}" else ""
                    Text(
                        text = "${clip.displayName} • ${clip.speed}x • ${clip.cropRatio} • ${clip.rotation}°$filterLabel$fadeLabel",
                        color = Color(0xFF38BDF8),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                Box(
                    modifier = Modifier
                        .background(Color(0xAA000000), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "${state.currentPositionMs / 1000}s / ${state.totalDurationMs / 1000}s",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Play / Pause Button Overlay
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(Color(0x99000000))
                    .clickable { onTogglePlayPause() }
                    .align(Alignment.Center),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = "Play/Pause",
                    tint = Color.White,
                    modifier = Modifier.size(28.dp)
                )
            }
        }
    }
}

private fun computePreviewTransitionAlpha(clip: TimelineClip, offsetMs: Long): Float {
    val type = ClipTransitionType.fromValue(clip.transition)
    if (type == ClipTransitionType.CUT) return 1f
    val fadeMs = clip.transitionDurationMs.coerceIn(150L, (clip.durationMs / 2L).coerceAtLeast(150L))
    return when (type) {
        ClipTransitionType.FADE_IN -> (offsetMs.toFloat() / fadeMs).coerceIn(0f, 1f)
        ClipTransitionType.FADE_OUT -> ((clip.durationMs - offsetMs).toFloat() / fadeMs).coerceIn(0f, 1f)
        ClipTransitionType.DIP_TO_BLACK -> {
            val aIn = (offsetMs.toFloat() / fadeMs).coerceIn(0f, 1f)
            val aOut = ((clip.durationMs - offsetMs).toFloat() / fadeMs).coerceIn(0f, 1f)
            minOf(aIn, aOut)
        }
        ClipTransitionType.CUT -> 1f
    }
}

private fun previewFilterTintColor(clip: TimelineClip): Color {
    return when (VideoFilterPreset.fromValue(clip.colorFilter)) {
        VideoFilterPreset.WARM -> Color(0x28FF8A00)
        VideoFilterPreset.COOL -> Color(0x280096FF)
        VideoFilterPreset.GRAYSCALE -> Color(0x4564748B)
        VideoFilterPreset.MUTED -> Color(0x30334155)
        else -> {
            when {
                clip.brightness > 0.05f -> Color.White.copy(alpha = (clip.brightness * 0.35f).coerceAtMost(0.25f))
                clip.brightness < -0.05f -> Color.Black.copy(alpha = (-clip.brightness * 0.55f).coerceAtMost(0.45f))
                else -> Color.Transparent
            }
        }
    }
}
