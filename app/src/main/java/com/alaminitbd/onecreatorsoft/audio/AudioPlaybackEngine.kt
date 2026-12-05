package com.alaminitbd.onecreatorsoft.audio

import android.content.Context
import android.media.MediaPlayer
import android.net.Uri
import android.util.Log
import com.alaminitbd.onecreatorsoft.audio.model.AudioClip
import com.alaminitbd.onecreatorsoft.audio.model.AudioTrack
import kotlinx.coroutines.*
import java.io.File

class AudioPlaybackEngine(private val context: Context) {
    private val TAG = "AudioPlaybackEngine"

    private val trackPlayers = mutableMapOf<Int, MediaPlayer>()
    private val activePlayingClips = mutableMapOf<Int, String>() // trackIndex -> clipId
    private var playbackJob: Job? = null

    var isPlaying: Boolean = false
        private set

    fun playTimeline(
        tracks: List<AudioTrack>,
        startPositionMs: Long,
        totalDurationMs: Long,
        onPositionUpdate: (Long) -> Unit,
        onPlaybackCompleted: () -> Unit
    ) {
        stopPlayback()

        val hasSolo = tracks.any { it.isSolo }
        val activeTracks = tracks.filter { if (hasSolo) it.isSolo else !it.isMuted }
        if (activeTracks.all { it.clips.isEmpty() } || totalDurationMs <= 0L) {
            return
        }

        isPlaying = true
        var currentMs = startPositionMs

        playbackJob = CoroutineScope(Dispatchers.Main).launch {
            // Synchronize and start players for all active tracks simultaneously
            for (track in activeTracks) {
                syncTrackPlayer(track, currentMs)
            }

            while (isPlaying && currentMs < totalDurationMs) {
                delay(100L)
                currentMs += 100L
                onPositionUpdate(currentMs)

                // Check clip transitions on each track
                for (track in activeTracks) {
                    syncTrackPlayer(track, currentMs)
                }
            }

            stopPlayback()
            onPositionUpdate(0L)
            onPlaybackCompleted()
        }
    }

    private fun syncTrackPlayer(track: AudioTrack, currentTimelineMs: Long) {
        val clip = track.clips.find {
            currentTimelineMs >= it.timelineStartMs && currentTimelineMs < (it.timelineStartMs + it.durationMs)
        }

        if (clip != null) {
            val currentClipId = activePlayingClips[track.index]
            if (currentClipId != clip.id) {
                stopTrackPlayer(track.index)
                startClipOnTrack(track, clip, currentTimelineMs)
            }
        } else {
            if (trackPlayers.containsKey(track.index)) {
                stopTrackPlayer(track.index)
            }
        }
    }

    private fun startClipOnTrack(track: AudioTrack, clip: AudioClip, currentTimelineMs: Long) {
        try {
            val uri = Uri.parse(clip.localUri)
            val mp = MediaPlayer().apply {
                if (uri.scheme == "file") {
                    setDataSource(uri.path ?: return)
                } else {
                    context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                        setDataSource(pfd.fileDescriptor)
                    } ?: return
                }

                val offsetInClipMs = (currentTimelineMs - clip.timelineStartMs).coerceAtLeast(0L)
                val sourceSeekMs = clip.clipStartMs + (offsetInClipMs * clip.speed).toLong()

                val trackVol = (clip.volume * track.volume).coerceIn(0f, 1f)
                val leftVol = (if (clip.pan > 0) trackVol * (1f - clip.pan) else trackVol).coerceIn(0f, 1f)
                val rightVol = (if (clip.pan < 0) trackVol * (1f + clip.pan) else trackVol).coerceIn(0f, 1f)

                setOnPreparedListener { player ->
                    player.setVolume(leftVol, rightVol)
                    player.seekTo(sourceSeekMs.toInt())
                    if (isPlaying) player.start()
                }
                prepareAsync()
            }
            trackPlayers[track.index] = mp
            activePlayingClips[track.index] = clip.id
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start player for track ${track.name} (${clip.displayName})", e)
        }
    }

    fun pausePlayback() {
        isPlaying = false
        playbackJob?.cancel()
        playbackJob = null
        for ((_, mp) in trackPlayers) {
            try {
                if (mp.isPlaying) mp.pause()
            } catch (ignored: Exception) {}
        }
    }

    fun stopPlayback() {
        isPlaying = false
        playbackJob?.cancel()
        playbackJob = null
        for ((_, mp) in trackPlayers) {
            try {
                mp.stop()
                mp.release()
            } catch (ignored: Exception) {}
        }
        trackPlayers.clear()
        activePlayingClips.clear()
    }

    private fun stopTrackPlayer(trackIndex: Int) {
        try {
            val mp = trackPlayers.remove(trackIndex)
            mp?.stop()
            mp?.release()
        } catch (ignored: Exception) {}
        activePlayingClips.remove(trackIndex)
    }

    fun release() {
        stopPlayback()
    }
}
