package com.alaminitbd.onecreatorsoft.ui.editor

import android.content.Context
import android.net.Uri
import com.alaminitbd.onecreatorsoft.data.AppDatabase
import com.alaminitbd.onecreatorsoft.data.ExportHistoryEntity
import com.alaminitbd.onecreatorsoft.data.ExportType
import com.alaminitbd.onecreatorsoft.data.ProjectExportEntity
import com.alaminitbd.onecreatorsoft.data.ProjectTimelineEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class ExtendedVideoTimelineData(
    val clips: List<TimelineClip> = emptyList(),
    val textOverlays: List<TextOverlay> = emptyList(),
    val imageOverlays: List<ImageOverlayItem> = emptyList(),
    val subtitles: List<SubtitleSegment> = emptyList(),
    val audioTracks: List<AudioTrackItem> = emptyList()
)

class VideoEditorRepository(
    private val context: Context,
    private val database: AppDatabase
) {
    private val projectDao = database.projectDao()
    private val masteringDao = database.masteringDao()

    suspend fun loadTimeline(projectId: String): List<TimelineClip> = withContext(Dispatchers.IO) {
        val entity = projectDao.getTimelineById("VIDEO_TL_$projectId")
            ?: projectDao.getLatestVideoTimelineForProject(projectId)
        val baseClips = parseLegacyClips(entity?.timelineData)
        val extEntity = projectDao.getTimelineById("VIDEO_EXT_$projectId")
        val clipExtras = parseClipExtrasMap(extEntity?.timelineData)
        if (clipExtras.isEmpty()) {
            baseClips
        } else {
            baseClips.map { clip ->
                val extra = clipExtras[clip.id] ?: return@map clip
                clip.copy(
                    brightness = extra.brightness,
                    contrast = extra.contrast,
                    saturation = extra.saturation,
                    colorFilter = extra.colorFilter,
                    transitionDurationMs = extra.transitionDurationMs
                )
            }
        }
    }

    suspend fun loadFullTimeline(projectId: String): ExtendedVideoTimelineData = withContext(Dispatchers.IO) {
        val clips = loadTimeline(projectId)
        val extEntity = projectDao.getTimelineById("VIDEO_EXT_$projectId")
        parseExtendedData(clips, extEntity?.timelineData)
    }

    suspend fun saveTimeline(
        projectId: String,
        clips: List<TimelineClip>,
        updatedAt: Long = System.currentTimeMillis()
    ) = withContext(Dispatchers.IO) {
        val json = clips.joinToString(";") { clip ->
            "${clip.id}|${clip.mediaAssetId}|${clip.mediaUri}|${clip.displayName}|${clip.mediaType}|${clip.startTimeMs}|${clip.endTimeMs}|${clip.timelineStartMs}|${clip.durationMs}|${clip.speed}|${clip.rotation}|${clip.cropRatio}|${clip.volume}|${clip.isMuted}|${clip.transition}"
        }
        val entity = ProjectTimelineEntity(
            id = "VIDEO_TL_$projectId",
            projectId = projectId,
            timelineData = json,
            version = 1,
            updatedAt = updatedAt
        )
        projectDao.insertTimeline(entity)
    }

    suspend fun saveFullTimeline(
        projectId: String,
        clips: List<TimelineClip>,
        textOverlays: List<TextOverlay>,
        imageOverlays: List<ImageOverlayItem>,
        subtitles: List<SubtitleSegment>,
        audioTracks: List<AudioTrackItem>
    ) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        saveTimeline(projectId, clips, updatedAt = now)
        val root = JSONObject().apply {
            val clipExtrasArr = JSONArray()
            clips.forEach { clip ->
                clipExtrasArr.put(
                    JSONObject().apply {
                        put("id", clip.id)
                        put("brightness", clip.brightness.toDouble())
                        put("contrast", clip.contrast.toDouble())
                        put("saturation", clip.saturation.toDouble())
                        put("colorFilter", clip.colorFilter)
                        put("transitionDurationMs", clip.transitionDurationMs)
                    }
                )
            }
            put("clipExtras", clipExtrasArr)

            val textArr = JSONArray()
            textOverlays.forEach { t ->
                textArr.put(
                    JSONObject().apply {
                        put("id", t.id)
                        put("text", t.text)
                        put("startMs", t.startMs)
                        put("endMs", t.endMs)
                        put("xPos", t.xPos.toDouble())
                        put("yPos", t.yPos.toDouble())
                        put("fontSize", t.fontSize.toDouble())
                        put("textColor", t.textColor)
                        put("backgroundColor", t.backgroundColor)
                        put("alignment", t.alignment)
                    }
                )
            }
            put("textOverlays", textArr)

            val imgArr = JSONArray()
            imageOverlays.forEach { img ->
                imgArr.put(
                    JSONObject().apply {
                        put("id", img.id)
                        put("imageUri", img.imageUri)
                        put("displayName", img.displayName)
                        put("startMs", img.startMs)
                        put("endMs", img.endMs)
                        put("xPos", img.xPos.toDouble())
                        put("yPos", img.yPos.toDouble())
                        put("scale", img.scale.toDouble())
                        put("alpha", img.alpha.toDouble())
                    }
                )
            }
            put("imageOverlays", imgArr)

            val subArr = JSONArray()
            subtitles.forEach { s ->
                subArr.put(
                    JSONObject().apply {
                        put("id", s.id)
                        put("text", s.text)
                        put("startMs", s.startMs)
                        put("endMs", s.endMs)
                    }
                )
            }
            put("subtitles", subArr)

            val bgmArr = JSONArray()
            audioTracks.forEach { a ->
                bgmArr.put(
                    JSONObject().apply {
                        put("id", a.id)
                        put("mediaUri", a.mediaUri)
                        put("displayName", a.displayName)
                        put("timelineStartMs", a.timelineStartMs)
                        put("durationMs", a.durationMs)
                        put("volume", a.volume.toDouble())
                        put("isMuted", a.isMuted)
                        put("trimStartMs", a.trimStartMs)
                        put("trimEndMs", a.trimEndMs)
                        put("loopToMatchTimeline", a.loopToMatchTimeline)
                    }
                )
            }
            put("audioTracks", bgmArr)
        }

        projectDao.insertTimeline(
            ProjectTimelineEntity(
                id = "VIDEO_EXT_$projectId",
                projectId = projectId,
                timelineData = root.toString(),
                version = 2,
                updatedAt = now - 1L
            )
        )
    }

    suspend fun registerExport(
        projectId: String,
        file: File,
        resolution: String,
        durationMs: Long,
        exportFormatTag: String = "VIDEO_MP4",
        pipelineLabel: String = "Media3 Transformer"
    ): ProjectExportEntity = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val fileUriStr = Uri.fromFile(file).toString()
        val exportId = UUID.randomUUID().toString()
        val exportEntity = ProjectExportEntity(
            id = exportId,
            projectId = projectId,
            fileUri = fileUriStr,
            fileName = file.name,
            exportType = ExportType.VIDEO_MP4,
            resolution = resolution,
            duration = durationMs,
            fileSize = file.length(),
            createdAt = now,
            status = "COMPLETED"
        )
        projectDao.insertExport(exportEntity)

        val project = projectDao.getProjectById(projectId)
        if (project != null) {
            val historyEntry = ExportHistoryEntity(
                id = UUID.randomUUID().toString(),
                projectId = projectId,
                projectName = project.name,
                sourceAssetId = null,
                originalAssetId = null,
                processedAssetId = null,
                masterAssetId = null,
                versionType = exportFormatTag,
                fileName = file.name,
                exportFormat = exportFormatTag,
                mimeType = "video/mp4",
                sampleRate = 48000,
                channelCount = 2,
                bitDepth = 16,
                bitrateKbps = 0,
                durationMs = durationMs,
                fileSize = file.length(),
                destinationType = "PROJECT",
                fileUri = fileUriStr,
                status = "COMPLETED",
                masteringConfigJson = JSONObject().apply {
                    put("resolution", resolution)
                    put("pipeline", pipelineLabel)
                }.toString(),
                createdAt = now
            )
            masteringDao.insertExportHistory(historyEntry)
        }
        exportEntity
    }

    private data class ClipExtraValues(
        val brightness: Float,
        val contrast: Float,
        val saturation: Float,
        val colorFilter: String,
        val transitionDurationMs: Long
    )

    private fun parseLegacyClips(raw: String?): List<TimelineClip> {
        if (raw.isNullOrBlank() || raw == "{}") return emptyList()
        return try {
            val clips = mutableListOf<TimelineClip>()
            val items = raw.split(";")
            for (item in items) {
                val parts = item.split("|")
                if (parts.size >= 15) {
                    clips.add(
                        TimelineClip(
                            id = parts[0],
                            mediaAssetId = parts[1],
                            mediaUri = parts[2],
                            displayName = parts[3],
                            mediaType = com.alaminitbd.onecreatorsoft.data.MediaType.valueOf(parts[4]),
                            startTimeMs = parts[5].toLongOrNull() ?: 0L,
                            endTimeMs = parts[6].toLongOrNull() ?: 5000L,
                            timelineStartMs = parts[7].toLongOrNull() ?: 0L,
                            durationMs = parts[8].toLongOrNull() ?: 5000L,
                            speed = parts[9].toFloatOrNull() ?: 1.0f,
                            rotation = parts[10].toIntOrNull() ?: 0,
                            cropRatio = parts[11],
                            volume = parts[12].toFloatOrNull() ?: 1.0f,
                            isMuted = parts[13].toBoolean(),
                            transition = parts[14]
                        )
                    )
                }
            }
            TimelinePlanValidator.recalculateTimelineOffsets(clips)
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun parseClipExtrasMap(rawJson: String?): Map<String, ClipExtraValues> {
        if (rawJson.isNullOrBlank() || rawJson == "{}") return emptyMap()
        return try {
            val obj = JSONObject(rawJson)
            val arr = obj.optJSONArray("clipExtras") ?: return emptyMap()
            val result = mutableMapOf<String, ClipExtraValues>()
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val id = item.optString("id")
                if (id.isNotBlank()) {
                    result[id] = ClipExtraValues(
                        brightness = item.optDouble("brightness", 0.0).toFloat(),
                        contrast = item.optDouble("contrast", 0.0).toFloat(),
                        saturation = item.optDouble("saturation", 0.0).toFloat(),
                        colorFilter = item.optString("colorFilter", "None"),
                        transitionDurationMs = item.optLong("transitionDurationMs", 500L)
                    )
                }
            }
            result
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private fun parseExtendedData(clips: List<TimelineClip>, rawJson: String?): ExtendedVideoTimelineData {
        if (rawJson.isNullOrBlank() || rawJson == "{}") {
            return ExtendedVideoTimelineData(clips = clips)
        }
        return try {
            val obj = JSONObject(rawJson)
            val texts = buildList {
                val arr = obj.optJSONArray("textOverlays") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val t = arr.optJSONObject(i) ?: continue
                    add(
                        TextOverlay(
                            id = t.optString("id", UUID.randomUUID().toString()),
                            text = t.optString("text", ""),
                            startMs = t.optLong("startMs", 0L),
                            endMs = t.optLong("endMs", 3000L),
                            xPos = t.optDouble("xPos", 0.5).toFloat(),
                            yPos = t.optDouble("yPos", 0.8).toFloat(),
                            fontSize = t.optDouble("fontSize", 24.0).toFloat(),
                            textColor = t.optLong("textColor", 0xFFFFFFFF),
                            backgroundColor = t.optLong("backgroundColor", 0x80000000),
                            alignment = t.optString("alignment", "center")
                        )
                    )
                }
            }
            val images = buildList {
                val arr = obj.optJSONArray("imageOverlays") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val img = arr.optJSONObject(i) ?: continue
                    add(
                        ImageOverlayItem(
                            id = img.optString("id", UUID.randomUUID().toString()),
                            imageUri = img.optString("imageUri", ""),
                            displayName = img.optString("displayName", "Overlay"),
                            startMs = img.optLong("startMs", 0L),
                            endMs = img.optLong("endMs", 3000L),
                            xPos = img.optDouble("xPos", 0.82).toFloat(),
                            yPos = img.optDouble("yPos", 0.16).toFloat(),
                            scale = img.optDouble("scale", 0.25).toFloat(),
                            alpha = img.optDouble("alpha", 1.0).toFloat()
                        )
                    )
                }
            }
            val subs = buildList {
                val arr = obj.optJSONArray("subtitles") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val s = arr.optJSONObject(i) ?: continue
                    add(
                        SubtitleSegment(
                            id = s.optString("id", UUID.randomUUID().toString()),
                            text = s.optString("text", ""),
                            startMs = s.optLong("startMs", 0L),
                            endMs = s.optLong("endMs", 3000L)
                        )
                    )
                }
            }
            val bgms = buildList {
                val arr = obj.optJSONArray("audioTracks") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val a = arr.optJSONObject(i) ?: continue
                    add(
                        AudioTrackItem(
                            id = a.optString("id", UUID.randomUUID().toString()),
                            mediaUri = a.optString("mediaUri", ""),
                            displayName = a.optString("displayName", "BGM"),
                            timelineStartMs = a.optLong("timelineStartMs", 0L),
                            durationMs = a.optLong("durationMs", 5000L),
                            volume = a.optDouble("volume", 0.8).toFloat(),
                            isMuted = a.optBoolean("isMuted", false),
                            trimStartMs = a.optLong("trimStartMs", 0L),
                            trimEndMs = a.optLong("trimEndMs", 0L),
                            loopToMatchTimeline = a.optBoolean("loopToMatchTimeline", true)
                        )
                    )
                }
            }
            ExtendedVideoTimelineData(
                clips = clips,
                textOverlays = texts,
                imageOverlays = images,
                subtitles = subs,
                audioTracks = bgms
            )
        } catch (_: Exception) {
            ExtendedVideoTimelineData(clips = clips)
        }
    }
}
