package com.alaminitbd.onecreatorsoft.audio

import android.content.Context
import android.net.Uri
import com.alaminitbd.onecreatorsoft.audio.model.AudioClip
import com.alaminitbd.onecreatorsoft.audio.model.AudioTrack
import com.alaminitbd.onecreatorsoft.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class AudioStudioRepository(
    private val context: Context,
    private val database: AppDatabase
) {
    private val projectDao = database.projectDao()

    fun getProjectAudioAssets(projectId: String): Flow<List<MediaAssetEntity>> {
        return projectDao.getMediaAssetsByType(projectId, MediaType.AUDIO)
    }

    suspend fun saveTimeline(projectId: String, tracks: List<AudioTrack>) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        // Structured serialization of multi-track and clips
        // Track format: trackIdx|name|trackType|vol|pan|isMuted|isSolo#clip1;clip2;clip3
        // Clip format: id^mediaAssetId^localUri^displayName^trackIdx^timelineStartMs^clipStartMs^clipEndMs^durationMs^vol^pan^fadeInMs^fadeOutMs^speed^isMuted
        val serializedTracks = tracks.joinToString("::") { track ->
            val trackHeader = "${track.index}|${track.name}|${track.trackType}|${track.volume}|${track.pan}|${track.isMuted}|${track.isSolo}"
            val serializedClips = track.clips.joinToString(";") { clip ->
                "${clip.id}^${clip.mediaAssetId}^${clip.localUri}^${clip.displayName}^${clip.trackIndex}^${clip.timelineStartMs}^${clip.clipStartMs}^${clip.clipEndMs}^${clip.durationMs}^${clip.volume}^${clip.pan}^${clip.fadeInMs}^${clip.fadeOutMs}^${clip.speed}^${clip.isMuted}"
            }
            "$trackHeader#$serializedClips"
        }

        val entity = ProjectTimelineEntity(
            id = "AUDIO_TL_$projectId",
            projectId = projectId,
            timelineData = serializedTracks,
            version = 1,
            updatedAt = now
        )
        projectDao.insertTimeline(entity)
    }

    suspend fun loadTimeline(projectId: String): List<AudioTrack> = withContext(Dispatchers.IO) {
        val entity = projectDao.getTimelineById("AUDIO_TL_$projectId")
            ?: projectDao.getTimelineForProject(projectId)
        if (entity != null && entity.timelineData.startsWith("0|") || (entity != null && entity.timelineData.contains("::"))) {
            try {
                val trackStrings = entity.timelineData.split("::")
                val loadedTracks = mutableListOf<AudioTrack>()
                for (tStr in trackStrings) {
                    val trackParts = tStr.split("#")
                    val headerParts = trackParts[0].split("|")
                    if (headerParts.size >= 7) {
                        val trackIdx = headerParts[0].toIntOrNull() ?: 0
                        val name = headerParts[1]
                        val trackType = headerParts[2]
                        val vol = headerParts[3].toFloatOrNull() ?: 1.0f
                        val pan = headerParts[4].toFloatOrNull() ?: 0.0f
                        val isMuted = headerParts[5].toBoolean()
                        val isSolo = headerParts[6].toBoolean()

                        val clips = mutableListOf<AudioClip>()
                        if (trackParts.size > 1 && trackParts[1].isNotBlank()) {
                            val clipStrings = trackParts[1].split(";")
                            for (cStr in clipStrings) {
                                val cParts = cStr.split("^")
                                if (cParts.size >= 15) {
                                    clips.add(
                                        AudioClip(
                                            id = cParts[0],
                                            mediaAssetId = cParts[1],
                                            localUri = cParts[2],
                                            displayName = cParts[3],
                                            trackIndex = cParts[4].toIntOrNull() ?: trackIdx,
                                            timelineStartMs = cParts[5].toLongOrNull() ?: 0L,
                                            clipStartMs = cParts[6].toLongOrNull() ?: 0L,
                                            clipEndMs = cParts[7].toLongOrNull() ?: 5000L,
                                            durationMs = cParts[8].toLongOrNull() ?: 5000L,
                                            volume = cParts[9].toFloatOrNull() ?: 1.0f,
                                            pan = cParts[10].toFloatOrNull() ?: 0.0f,
                                            fadeInMs = cParts[11].toLongOrNull() ?: 0L,
                                            fadeOutMs = cParts[12].toLongOrNull() ?: 0L,
                                            speed = cParts[13].toFloatOrNull() ?: 1.0f,
                                            isMuted = cParts[14].toBoolean()
                                        )
                                    )
                                }
                            }
                        }

                        loadedTracks.add(
                            AudioTrack(
                                index = trackIdx,
                                name = name,
                                trackType = trackType,
                                volume = vol,
                                pan = pan,
                                isMuted = isMuted,
                                isSolo = isSolo,
                                clips = clips
                            )
                        )
                    }
                }
                if (loadedTracks.isNotEmpty()) loadedTracks else defaultTracks()
            } catch (e: Exception) {
                defaultTracks()
            }
        } else {
            defaultTracks()
        }
    }

    suspend fun registerRecording(
        projectId: String,
        file: File,
        durationMs: Long
    ): MediaAssetEntity = withContext(Dispatchers.IO) {
        val assetId = UUID.randomUUID().toString()
        val mediaAsset = MediaAssetEntity(
            id = assetId,
            projectId = projectId,
            folderId = null,
            displayName = file.name,
            originalFileName = file.name,
            mediaType = MediaType.AUDIO,
            mimeType = if (file.name.endsWith(".wav")) "audio/wav" else "audio/mp4",
            localUri = Uri.fromFile(file).toString(),
            thumbnailUri = null,
            fileSize = file.length(),
            duration = durationMs,
            createdAt = System.currentTimeMillis()
        )
        projectDao.insertMediaAsset(mediaAsset)
        mediaAsset
    }

    suspend fun importAudio(
        projectId: String,
        sourceUri: Uri,
        displayName: String
    ): MediaAssetEntity = withContext(Dispatchers.IO) {
        val (localUri, _) = ProjectStorageManager.importMediaFile(
            context = context,
            projectId = projectId,
            sourceUri = sourceUri,
            originalFileName = displayName,
            mediaType = MediaType.AUDIO
        )

        val localFile = if (localUri.scheme == "file") File(localUri.path ?: "") else null
        var durationMs = 5000L
        if (localFile != null && localFile.exists()) {
            val retriever = android.media.MediaMetadataRetriever()
            try {
                retriever.setDataSource(localFile.absolutePath)
                val parsedDur = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                if (parsedDur != null && parsedDur > 0L) {
                    durationMs = parsedDur
                }
            } catch (_: Exception) {
            } finally {
                try { retriever.release() } catch (_: Exception) {}
            }
        }

        val lowerName = displayName.lowercase()
        val inferredMime = when {
            lowerName.endsWith(".wav") -> "audio/wav"
            lowerName.endsWith(".m4a") || lowerName.endsWith(".aac") -> "audio/mp4"
            lowerName.endsWith(".ogg") -> "audio/ogg"
            else -> "audio/mpeg"
        }

        val asset = MediaAssetEntity(
            id = UUID.randomUUID().toString(),
            projectId = projectId,
            folderId = null,
            displayName = displayName,
            originalFileName = displayName,
            mediaType = MediaType.AUDIO,
            mimeType = inferredMime,
            localUri = localUri.toString(),
            thumbnailUri = null,
            fileSize = localFile?.length() ?: 0L,
            duration = durationMs,
            createdAt = System.currentTimeMillis()
        )
        projectDao.insertMediaAsset(asset)
        asset
    }

    suspend fun registerExport(
        projectId: String,
        file: File,
        durationMs: Long,
        isWav: Boolean
    ): ProjectExportEntity = withContext(Dispatchers.IO) {
        val exportEntity = ProjectExportEntity(
            id = UUID.randomUUID().toString(),
            projectId = projectId,
            fileUri = Uri.fromFile(file).toString(),
            fileName = file.name,
            exportType = if (isWav) ExportType.AUDIO_WAV else ExportType.AUDIO_M4A,
            resolution = "44.1kHz / 16-bit",
            duration = durationMs,
            fileSize = file.length(),
            createdAt = System.currentTimeMillis(),
            status = "COMPLETED"
        )
        projectDao.insertExport(exportEntity)

        // Also register as audio media asset in project so Video Editor can immediately import it!
        val mediaAsset = MediaAssetEntity(
            id = UUID.randomUUID().toString(),
            projectId = projectId,
            folderId = null,
            displayName = "Mix: ${file.name}",
            originalFileName = file.name,
            mediaType = MediaType.AUDIO,
            mimeType = if (isWav) "audio/wav" else "audio/mp4",
            localUri = Uri.fromFile(file).toString(),
            thumbnailUri = null,
            fileSize = file.length(),
            duration = durationMs,
            createdAt = System.currentTimeMillis()
        )
        projectDao.insertMediaAsset(mediaAsset)

        exportEntity
    }

    private fun defaultTracks(): List<AudioTrack> = listOf(
        AudioTrack(index = 0, name = "Vocal Track 1", trackType = "vocal"),
        AudioTrack(index = 1, name = "Instrument / BGM", trackType = "bgm"),
        AudioTrack(index = 2, name = "SFX & Overdubs", trackType = "sfx")
    )
}
