package com.alaminitbd.onecreatorsoft.ui.editor

data class VideoEditorState(
    val projectId: String = "",
    val projectName: String = "Project",
    val clips: List<TimelineClip> = emptyList(),
    val textOverlays: List<TextOverlay> = emptyList(),
    val imageOverlays: List<ImageOverlayItem> = emptyList(),
    val subtitles: List<SubtitleSegment> = emptyList(),
    val audioTracks: List<AudioTrackItem> = emptyList(),
    val selectedClipId: String? = null,
    val selectedTextOverlayId: String? = null,
    val selectedImageOverlayId: String? = null,
    val selectedAudioTrackId: String? = null,
    val currentPositionMs: Long = 0L,
    val totalDurationMs: Long = 0L,
    val isPlaying: Boolean = false,
    val selectedTool: String = "trim",
    val zoomLevel: Float = 1.0f,
    val undoStack: List<List<TimelineClip>> = emptyList(),
    val redoStack: List<List<TimelineClip>> = emptyList(),
    val isExporting: Boolean = false,
    val exportProgress: Float = 0f,
    val exportStatusMessage: String = "",
    val lastExportedFilePath: String? = null,
    val lastExportPipelineUsed: String = "",
    val lastExportParityWarnings: List<String> = emptyList(),
    val errorMessage: String = ""
)
