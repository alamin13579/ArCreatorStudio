package com.alaminitbd.onecreatorsoft

import com.alaminitbd.onecreatorsoft.data.MediaType
import com.alaminitbd.onecreatorsoft.ui.editor.*
import org.junit.Assert.*
import org.junit.Test
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

class VideoEditorUnitTest {

    @Test
    fun testTimelineClipModelDefaults() {
        val clip = TimelineClip(
            id = "clip_1",
            mediaAssetId = "asset_1",
            mediaUri = "file:///test/video1.mp4",
            displayName = "video1.mp4",
            durationMs = 5000L
        )
        assertEquals("clip_1", clip.id)
        assertEquals(5000L, clip.durationMs)
        assertEquals(1.0f, clip.speed, 0.001f)
        assertEquals(0, clip.rotation)
        assertEquals("16:9", clip.cropRatio)
        assertFalse(clip.isMuted)
    }

    @Test
    fun testTrimValidationAndSpeedCalculation() {
        val clip = TimelineClip(
            id = "c1",
            mediaAssetId = "a1",
            mediaUri = "file:///v1.mp4",
            displayName = "v1.mp4",
            startTimeMs = 1000L,
            endTimeMs = 6000L,
            durationMs = 5000L,
            speed = 2.0f
        )
        val adjustedDuration = (clip.durationMs / clip.speed).toLong()
        assertEquals(2500L, adjustedDuration)
        assertTrue(clip.startTimeMs >= 0)
        assertTrue(clip.endTimeMs > clip.startTimeMs)
    }

    @Test
    fun testCropRatiosAndRotation() {
        val clip = TimelineClip(
            id = "c1",
            mediaAssetId = "a1",
            mediaUri = "file:///v1.mp4",
            displayName = "v1.mp4",
            cropRatio = "9:16",
            rotation = 90
        )
        assertEquals("9:16", clip.cropRatio)
        assertEquals(90, clip.rotation)
    }

    @Test
    fun testTextOverlayAndSubtitleModels() {
        val textOverlay = TextOverlay(
            id = "t1",
            text = "AR Creator Studio",
            startMs = 0L,
            endMs = 3000L,
            fontSize = 32f,
            textColor = 0xFFFFFFFF
        )
        assertEquals("AR Creator Studio", textOverlay.text)
        assertEquals(3000L, textOverlay.endMs)

        val subtitle = SubtitleSegment(
            id = "s1",
            text = "Welcome to video editor",
            startMs = 500L,
            endMs = 2500L
        )
        assertEquals("Welcome to video editor", subtitle.text)
    }

    @Test
    fun testAudioTrackItemModel() {
        val audioTrack = AudioTrackItem(
            id = "a1",
            mediaUri = "file:///audio/bgm.mp3",
            displayName = "bgm.mp3",
            volume = 0.8f,
            durationMs = 10000L
        )
        assertEquals(0.8f, audioTrack.volume, 0.01f)
        assertEquals(10000L, audioTrack.durationMs)
    }

    @Test
    fun testMultiClipConcatenationAndOrdering() {
        val clip1 = TimelineClip(id = "c1", mediaAssetId = "a1", mediaUri = "file:///v1.mp4", displayName = "clip1.mp4", durationMs = 3000L)
        val clip2 = TimelineClip(id = "c2", mediaAssetId = "a2", mediaUri = "file:///v2.mp4", displayName = "clip2.mp4", durationMs = 4000L)
        val clip3 = TimelineClip(id = "c3", mediaAssetId = "a3", mediaUri = "file:///v3.mp4", displayName = "clip3.mp4", durationMs = 2500L)

        val timeline = listOf(clip1, clip2, clip3)
        val totalDuration = timeline.sumOf { it.durationMs }
        assertEquals(9500L, totalDuration)

        // Verify sequential offsets
        var offsetMs = 0L
        val clipOffsets = timeline.map {
            val start = offsetMs
            offsetMs += it.durationMs
            start
        }
        assertEquals(listOf(0L, 3000L, 7000L), clipOffsets)
    }

    @Test
    fun testClipSplitLogic() {
        val originalClip = TimelineClip(
            id = "orig",
            mediaAssetId = "asset_split",
            mediaUri = "file:///source.mp4",
            displayName = "source.mp4",
            startTimeMs = 0L,
            endTimeMs = 10000L,
            timelineStartMs = 0L,
            durationMs = 10000L
        )

        val splitPosMs = 4000L
        val relPos = splitPosMs - originalClip.timelineStartMs
        assertEquals(4000L, relPos)

        val firstPart = originalClip.copy(
            id = "split_part1",
            endTimeMs = originalClip.startTimeMs + relPos,
            durationMs = relPos
        )
        val secondPart = originalClip.copy(
            id = "split_part2",
            startTimeMs = originalClip.startTimeMs + relPos,
            durationMs = originalClip.durationMs - relPos
        )

        assertEquals(0L, firstPart.startTimeMs)
        assertEquals(4000L, firstPart.endTimeMs)
        assertEquals(4000L, firstPart.durationMs)

        assertEquals(4000L, secondPart.startTimeMs)
        assertEquals(10000L, secondPart.endTimeMs)
        assertEquals(6000L, secondPart.durationMs)

        assertEquals(originalClip.durationMs, firstPart.durationMs + secondPart.durationMs)
    }

    @Test
    fun testUndoRedoStackOperations() {
        val initialClips = listOf(
            TimelineClip(id = "c1", mediaAssetId = "a1", mediaUri = "file:///v1.mp4", displayName = "clip1.mp4", durationMs = 3000L)
        )
        var undoStack = listOf<List<TimelineClip>>()
        var redoStack = listOf<List<TimelineClip>>()
        var current = initialClips

        // Action 1: Add clip 2
        val stateAfterAdd = current + TimelineClip(id = "c2", mediaAssetId = "a2", mediaUri = "file:///v2.mp4", displayName = "clip2.mp4", durationMs = 4000L)
        undoStack = undoStack + listOf(current)
        redoStack = emptyList()
        current = stateAfterAdd

        assertEquals(2, current.size)
        assertEquals(1, undoStack.size)
        assertTrue(redoStack.isEmpty())

        // Action 2: Undo
        val previous = undoStack.last()
        undoStack = undoStack.dropLast(1)
        redoStack = listOf(current) + redoStack
        current = previous

        assertEquals(1, current.size)
        assertEquals("c1", current[0].id)
        assertEquals(1, redoStack.size)

        // Action 3: Redo
        val next = redoStack.first()
        redoStack = redoStack.drop(1)
        undoStack = undoStack + listOf(current)
        current = next

        assertEquals(2, current.size)
        assertEquals("c2", current[1].id)
        assertTrue(redoStack.isEmpty())
    }

    @Test
    fun testTimelineClipReordering() {
        val clipA = TimelineClip(id = "A", mediaAssetId = "a1", mediaUri = "file:///a.mp4", displayName = "a.mp4", durationMs = 2000L)
        val clipB = TimelineClip(id = "B", mediaAssetId = "a2", mediaUri = "file:///b.mp4", displayName = "b.mp4", durationMs = 3000L)
        val clipC = TimelineClip(id = "C", mediaAssetId = "a3", mediaUri = "file:///c.mp4", displayName = "c.mp4", durationMs = 4000L)

        val list = mutableListOf(clipA, clipB, clipC)
        // Move C to position 0
        val moved = list.removeAt(2)
        list.add(0, moved)

        assertEquals("C", list[0].id)
        assertEquals("A", list[1].id)
        assertEquals("B", list[2].id)
        assertEquals(9000L, list.sumOf { it.durationMs })
    }

    @Test
    fun testStorageThresholdCheck() {
        val safetyMargin = 25L * 1024 * 1024 // 25 MB
        val lowStorage = 10L * 1024 * 1024 // 10 MB
        val sufficientStorage = 500L * 1024 * 1024 // 500 MB

        assertTrue(sufficientStorage >= safetyMargin)
        assertFalse(lowStorage >= safetyMargin)
    }

    @Test
    fun testCancellationFlag() {
        val isCancelled = AtomicBoolean(false)
        assertFalse(isCancelled.get())

        isCancelled.set(true)
        assertTrue(isCancelled.get())
    }

    @Test
    fun testTimelineSerializationRoundTrip() {
        val clip = TimelineClip(
            id = "clip_serial",
            mediaAssetId = "asset_serial",
            mediaUri = "file:///data/projects/p1/rec.mp4",
            displayName = "rec.mp4",
            mediaType = MediaType.VIDEO,
            startTimeMs = 500L,
            endTimeMs = 4500L,
            timelineStartMs = 0L,
            durationMs = 4000L,
            speed = 1.25f,
            rotation = 180,
            cropRatio = "1:1",
            volume = 0.9f,
            isMuted = true,
            transition = "Fade"
        )

        // Serialize string format
        val serialized = "${clip.id}|${clip.mediaAssetId}|${clip.mediaUri}|${clip.displayName}|${clip.mediaType}|${clip.startTimeMs}|${clip.endTimeMs}|${clip.timelineStartMs}|${clip.durationMs}|${clip.speed}|${clip.rotation}|${clip.cropRatio}|${clip.volume}|${clip.isMuted}|${clip.transition}"

        // Deserialize
        val parts = serialized.split("|")
        assertEquals(15, parts.size)
        assertEquals("clip_serial", parts[0])
        assertEquals("asset_serial", parts[1])
        assertEquals(500L, parts[5].toLong())
        assertEquals(4500L, parts[6].toLong())
        assertEquals(1.25f, parts[9].toFloat(), 0.001f)
        assertEquals(180, parts[10].toInt())
        assertEquals("1:1", parts[11])
        assertEquals(0.9f, parts[12].toFloat(), 0.001f)
        assertTrue(parts[13].toBoolean())
        assertEquals("Fade", parts[14])
    }
}
