package com.alaminitbd.onecreatorsoft.ui.design

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.alaminitbd.onecreatorsoft.data.AppDatabase
import com.alaminitbd.onecreatorsoft.data.MediaAssetEntity
import com.alaminitbd.onecreatorsoft.data.MediaType
import com.alaminitbd.onecreatorsoft.data.ProjectEntity
import com.alaminitbd.onecreatorsoft.data.ProjectStatus
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.ui.toolbox.BarcodeEngine
import com.alaminitbd.onecreatorsoft.ui.toolbox.StudioBarcodeFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class ActiveInspectorTab {
    INSPECTOR,
    LAYERS,
    BACKGROUND,
    GUIDES
}

data class DesignStudioUiState(
    val mode: DesignStudioMode = DesignStudioMode.THUMBNAIL,
    val showTemplateHub: Boolean = true,
    val document: DesignDocumentState = DesignTemplatesCatalog.createBlankDocument(DesignTemplatesCatalog.thumbnailPresets.first()),
    val selectedLayerId: String? = null,
    val guides: DesignGuideOptions = DesignGuideOptions(),
    val isPreviewOnlyMode: Boolean = false,
    val activeInspectorTab: ActiveInspectorTab? = null,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val isRendering: Boolean = false,
    val isExporting: Boolean = false,
    val exportError: String? = null,
    val lastExportOutcome: DesignExportOutcome? = null,
    val projects: List<ProjectEntity> = emptyList(),
    val projectVideos: List<MediaAssetEntity> = emptyList(),
    val isExtractingFrame: Boolean = false,
    val frameExtractError: String? = null,
    val extractedFrame: ExtractedVideoFrame? = null,
    val isAiLoading: Boolean = false,
    val aiSuggestion: ThumbnailAiSuggestion? = null,
    val aiError: String? = null,
    val snappedCenterX: Boolean = false,
    val snappedCenterY: Boolean = false,
    val statusMessage: String? = null
)

class DesignStudioViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val database = AppDatabase.getDatabase(appContext)

    private val _uiState = MutableStateFlow(DesignStudioUiState())
    val uiState: StateFlow<DesignStudioUiState> = _uiState.asStateFlow()

    private val _previewBitmap = MutableStateFlow<Bitmap?>(null)
    val previewBitmap: StateFlow<Bitmap?> = _previewBitmap.asStateFlow()

    private val undoStack = ArrayDeque<String>()
    private val redoStack = ArrayDeque<String>()
    private var dragSnapshotTaken = false
    private var renderJob: Job? = null
    private var initializedKey: String? = null

    companion object {
        private const val MAX_HISTORY = 30
        private const val MAX_PREVIEW_EDGE = 1080
        private const val SNAP_THRESHOLD = 0.018f
    }

    init {
        observeDatabase()
    }

    private fun observeDatabase() {
        viewModelScope.launch {
            database.projectDao().getProjectsByStatus(ProjectStatus.ACTIVE).collect { list ->
                val videos = mutableListOf<MediaAssetEntity>()
                for (project in list) {
                    val projectVids = runCatching {
                        database.projectDao().getMediaAssetsByType(project.id, MediaType.VIDEO).first()
                    }.getOrDefault(emptyList())
                    videos += projectVids.filter { !it.isDeleted }
                }
                _uiState.update { it.copy(projects = list, projectVideos = videos) }
            }
        }
    }

    fun initialize(
        mode: DesignStudioMode,
        initialHeadline: String? = null,
        initialQuote: String? = null
    ) {
        val key = "${mode.name}|${initialHeadline.orEmpty()}|${initialQuote.orEmpty()}"
        if (initializedKey == key) return
        initializedKey = key

        undoStack.clear()
        redoStack.clear()

        val defaultPreset = DesignTemplatesCatalog.presetsFor(mode).first()
        var initialDoc = DesignTemplatesCatalog.createBlankDocument(defaultPreset)
        var openCanvasDirectly = false

        if (!initialHeadline.isNullOrBlank()) {
            val tpl = DesignTemplatesCatalog.thumbnailTemplates.firstOrNull()?.buildDocument?.invoke()
                ?: initialDoc
            val existingText = tpl.layers.filterIsInstance<DesignLayer.TextLayer>()
                .firstOrNull { it.name.contains("Headline", ignoreCase = true) }
            initialDoc = if (existingText != null) {
                tpl.copy(
                    layers = tpl.layers.map { l ->
                        if (l.id == existingText.id && l is DesignLayer.TextLayer) {
                            l.copy(text = initialHeadline.trim().uppercase())
                        } else l
                    }
                )
            } else {
                tpl.copy(
                    layers = tpl.layers + DesignLayer.TextLayer(
                        name = "SEO Headline",
                        text = initialHeadline.trim()
                    )
                )
            }
            openCanvasDirectly = true
        } else if (!initialQuote.isNullOrBlank()) {
            val quoteTpl = DesignTemplatesCatalog.graphicsTemplates
                .firstOrNull { it.id == "tpl_gfx_nasheed_quote" }?.buildDocument?.invoke() ?: initialDoc
            val verseLayer = quoteTpl.layers.filterIsInstance<DesignLayer.TextLayer>()
                .firstOrNull { it.name.contains("Quote", ignoreCase = true) }
            initialDoc = if (verseLayer != null) {
                quoteTpl.copy(
                    layers = quoteTpl.layers.map { l ->
                        if (l.id == verseLayer.id && l is DesignLayer.TextLayer) {
                            l.copy(text = initialQuote.trim())
                        } else l
                    }
                )
            } else {
                quoteTpl.copy(
                    layers = quoteTpl.layers + DesignLayer.TextLayer(
                        name = "Quote Verse",
                        text = initialQuote.trim()
                    )
                )
            }
            openCanvasDirectly = true
        }

        val defaultGuides = when (mode) {
            DesignStudioMode.THUMBNAIL -> DesignGuideOptions(
                showRuleOfThirds = false,
                showSafeArea = true,
                showCenterGuides = true,
                showPrintGuides = false,
                snapToCenter = true
            )
            DesignStudioMode.GRAPHICS -> DesignGuideOptions(
                showRuleOfThirds = false,
                showSafeArea = true,
                showCenterGuides = true,
                showPrintGuides = false,
                snapToCenter = true
            )
            DesignStudioMode.PRINT -> DesignGuideOptions(
                showRuleOfThirds = false,
                showSafeArea = true,
                showCenterGuides = true,
                showPrintGuides = true,
                snapToCenter = true
            )
        }

        _uiState.update {
            it.copy(
                mode = mode,
                showTemplateHub = !openCanvasDirectly,
                document = initialDoc,
                selectedLayerId = initialDoc.layers.lastOrNull()?.id,
                guides = defaultGuides,
                isPreviewOnlyMode = false,
                activeInspectorTab = null,
                canUndo = false,
                canRedo = false,
                lastExportOutcome = null,
                exportError = null
            )
        }
        schedulePreviewRender()
    }

    fun openTemplate(template: DesignTemplateSpec) {
        undoStack.clear()
        redoStack.clear()
        val doc = template.buildDocument()
        _uiState.update {
            it.copy(
                showTemplateHub = false,
                document = doc,
                selectedLayerId = doc.layers.lastOrNull()?.id,
                canUndo = false,
                canRedo = false,
                lastExportOutcome = null,
                exportError = null
            )
        }
        schedulePreviewRender()
    }

    fun openBlankPreset(preset: DesignPreset) {
        undoStack.clear()
        redoStack.clear()
        val doc = DesignTemplatesCatalog.createBlankDocument(preset)
        _uiState.update {
            it.copy(
                showTemplateHub = false,
                document = doc,
                selectedLayerId = null,
                canUndo = false,
                canRedo = false,
                lastExportOutcome = null,
                exportError = null
            )
        }
        schedulePreviewRender()
    }

    fun openCustomPrintDocument(
        title: String,
        physWidth: Float,
        physHeight: Float,
        unit: PhysicalUnit,
        dpi: Int
    ) {
        val safeDpi = dpi.coerceIn(72, 600)
        val wPx = DesignMeasurementMath.physicalToPixels(physWidth.coerceAtLeast(1f), unit, safeDpi)
        val hPx = DesignMeasurementMath.physicalToPixels(physHeight.coerceAtLeast(1f), unit, safeDpi)
        val doc = DesignDocumentState(
            id = UUID.randomUUID().toString(),
            title = title.trim().ifBlank { "Custom Print" },
            mode = DesignStudioMode.PRINT,
            presetId = "print_custom",
            widthPx = wPx,
            heightPx = hPx,
            physicalWidth = physWidth.coerceAtLeast(1f),
            physicalHeight = physHeight.coerceAtLeast(1f),
            physicalUnit = unit,
            dpi = safeDpi,
            bleedRatio = 0.03f,
            safeMarginRatio = 0.07f,
            background = DesignBackgroundSpec(DesignBackgroundType.SOLID, 0xFFFFFFFF, 0xFFFFFFFF, 0f)
        )
        undoStack.clear()
        redoStack.clear()
        _uiState.update {
            it.copy(
                showTemplateHub = false,
                document = doc,
                selectedLayerId = null,
                canUndo = false,
                canRedo = false,
                lastExportOutcome = null,
                exportError = null
            )
        }
        schedulePreviewRender()
    }

    fun backToTemplateHub() {
        _uiState.update { it.copy(showTemplateHub = true, activeInspectorTab = null) }
    }

    fun selectLayer(layerId: String?) {
        _uiState.update { it.copy(selectedLayerId = layerId) }
        schedulePreviewRender()
    }

    fun selectLayerAtNormalizedPoint(xNorm: Float, yNorm: Float): Boolean {
        val layers = _uiState.value.document.layers
        val hit = layers.asReversed().firstOrNull { layer ->
            layer.isVisible &&
                xNorm in (layer.xNorm - layer.widthNorm * 0.5f)..(layer.xNorm + layer.widthNorm * 0.5f) &&
                yNorm in (layer.yNorm - layer.heightNorm * 0.5f)..(layer.yNorm + layer.heightNorm * 0.5f)
        }
        _uiState.update { it.copy(selectedLayerId = hit?.id) }
        schedulePreviewRender()
        return hit != null
    }

    fun setInspectorTab(tab: ActiveInspectorTab?) {
        _uiState.update { it.copy(activeInspectorTab = tab) }
    }

    fun togglePreviewMode() {
        _uiState.update {
            it.copy(
                isPreviewOnlyMode = !it.isPreviewOnlyMode,
                activeInspectorTab = null
            )
        }
        schedulePreviewRender()
    }

    fun updateGuideOptions(transform: (DesignGuideOptions) -> DesignGuideOptions) {
        _uiState.update { it.copy(guides = transform(it.guides)) }
        schedulePreviewRender()
    }

    fun updateDocumentTitle(title: String) {
        commitDocumentChange { it.copy(title = title) }
    }

    fun updateBackground(bg: DesignBackgroundSpec) {
        commitDocumentChange { it.copy(background = bg) }
    }

    fun addTextLayer(initialText: String = "CREATOR TITLE", fontSizeNormalized: Float = 0.088f) {
        val layer = DesignLayer.TextLayer(
            name = "Text ${_uiState.value.document.layers.size + 1}",
            text = initialText,
            fontSizeNormalized = fontSizeNormalized,
            textColorArgb = if (_uiState.value.mode == DesignStudioMode.PRINT) 0xFF0F172A else 0xFFFFFFFF,
            strokeWidthNorm = if (_uiState.value.mode == DesignStudioMode.PRINT) 0f else 0.004f
        )
        commitDocumentChange(selectNewId = layer.id) { doc ->
            doc.copy(layers = doc.layers + layer)
        }
    }

    fun addShapeLayer(shape: DesignVectorShape) {
        val layer = DesignLayer.ShapeLayer(
            name = shape.name.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() },
            shape = shape,
            widthNorm = if (shape == DesignVectorShape.BADGE) 0.34f else 0.28f,
            heightNorm = if (shape == DesignVectorShape.BADGE) 0.14f else 0.24f
        )
        commitDocumentChange(selectNewId = layer.id) { doc ->
            doc.copy(layers = doc.layers + layer)
        }
    }

    fun addImageLayer(uriString: String, isVideoFrame: Boolean = false, isTransparentAsset: Boolean = false) {
        val layer = DesignLayer.ImageLayer(
            name = if (isVideoFrame) "Video Frame" else "Image Layer",
            imageUri = uriString,
            isVideoFrame = isVideoFrame,
            isTransparentAsset = isTransparentAsset,
            widthNorm = if (isVideoFrame) 0.90f else 0.56f,
            heightNorm = if (isVideoFrame) 0.90f else 0.56f
        )
        commitDocumentChange(selectNewId = layer.id) { doc ->
            doc.copy(layers = doc.layers + layer)
        }
    }

    fun addBarcodeLayer(
        format: StudioBarcodeFormat,
        payload: String,
        foregroundArgb: Long = 0xFF000000,
        backgroundArgb: Long = 0xFFFFFFFF,
        includeHumanReadableText: Boolean = true
    ): Result<Unit> {
        val validation = BarcodeEngine.validateInput(format, payload)
        if (!validation.isValid) {
            return Result.failure(IllegalArgumentException(validation.message ?: "Invalid barcode payload"))
        }
        val layer = DesignLayer.BarcodeLayer(
            name = "${format.displayName} Code",
            formatName = format.name,
            payload = payload.trim(),
            widthNorm = if (format.isOneDimensional) 0.48f else 0.26f,
            heightNorm = if (format.isOneDimensional) 0.22f else 0.26f,
            foregroundArgb = foregroundArgb,
            backgroundArgb = backgroundArgb,
            includeHumanReadableText = includeHumanReadableText
        )
        commitDocumentChange(selectNewId = layer.id) { doc ->
            doc.copy(layers = doc.layers + layer)
        }
        return Result.success(Unit)
    }

    fun selectedLayer(): DesignLayer? {
        val state = _uiState.value
        return state.document.layers.firstOrNull { it.id == state.selectedLayerId }
    }

    fun updateSelectedTextLayer(transform: (DesignLayer.TextLayer) -> DesignLayer.TextLayer) {
        val id = _uiState.value.selectedLayerId ?: return
        val current = _uiState.value.document.layers.firstOrNull { it.id == id } as? DesignLayer.TextLayer ?: return
        if (current.isLocked) return
        commitDocumentChange { doc ->
            doc.copy(layers = doc.layers.map { if (it.id == id && it is DesignLayer.TextLayer) transform(it) else it })
        }
    }

    fun updateSelectedShapeLayer(transform: (DesignLayer.ShapeLayer) -> DesignLayer.ShapeLayer) {
        val id = _uiState.value.selectedLayerId ?: return
        val current = _uiState.value.document.layers.firstOrNull { it.id == id } as? DesignLayer.ShapeLayer ?: return
        if (current.isLocked) return
        commitDocumentChange { doc ->
            doc.copy(layers = doc.layers.map { if (it.id == id && it is DesignLayer.ShapeLayer) transform(it) else it })
        }
    }

    fun updateSelectedImageAdjustments(transform: (DesignImageAdjustments) -> DesignImageAdjustments) {
        val id = _uiState.value.selectedLayerId ?: return
        val current = _uiState.value.document.layers.firstOrNull { it.id == id } as? DesignLayer.ImageLayer ?: return
        if (current.isLocked) return
        commitDocumentChange { doc ->
            doc.copy(layers = doc.layers.map {
                if (it.id == id && it is DesignLayer.ImageLayer) it.copy(adjustments = transform(it.adjustments)) else it
            })
        }
    }

    fun updateSelectedBarcodeLayer(transform: (DesignLayer.BarcodeLayer) -> DesignLayer.BarcodeLayer) {
        val id = _uiState.value.selectedLayerId ?: return
        val current = _uiState.value.document.layers.firstOrNull { it.id == id } as? DesignLayer.BarcodeLayer ?: return
        if (current.isLocked) return
        commitDocumentChange { doc ->
            doc.copy(layers = doc.layers.map { if (it.id == id && it is DesignLayer.BarcodeLayer) transform(it) else it })
        }
    }

    fun setSelectedLayerGeometry(
        widthNorm: Float? = null,
        heightNorm: Float? = null,
        rotationDeg: Float? = null,
        opacity: Float? = null
    ) {
        val id = _uiState.value.selectedLayerId ?: return
        val current = _uiState.value.document.layers.firstOrNull { it.id == id } ?: return
        if (current.isLocked) return
        commitDocumentChange { doc ->
            doc.copy(
                layers = doc.layers.map { l ->
                    if (l.id == id) {
                        l.copyWithGeometry(
                            widthNorm = widthNorm ?: l.widthNorm,
                            heightNorm = heightNorm ?: l.heightNorm,
                            rotationDeg = rotationDeg ?: l.rotationDeg,
                            opacity = opacity ?: l.opacity
                        )
                    } else l
                }
            )
        }
    }

    fun beginDragGesture() {
        dragSnapshotTaken = false
    }

    fun dragSelectedLayer(dxNorm: Float, dyNorm: Float) {
        val state = _uiState.value
        val id = state.selectedLayerId ?: return
        val current = state.document.layers.firstOrNull { it.id == id } ?: return
        if (current.isLocked) return

        if (!dragSnapshotTaken) {
            pushUndoSnapshot(state.document)
            dragSnapshotTaken = true
        }

        var nextX = (current.xNorm + dxNorm).coerceIn(0.02f, 0.98f)
        var nextY = (current.yNorm + dyNorm).coerceIn(0.02f, 0.98f)
        var snapX = false
        var snapY = false

        if (state.guides.snapToCenter) {
            if (abs(nextX - 0.5f) < SNAP_THRESHOLD) {
                nextX = 0.5f
                snapX = true
            }
            if (abs(nextY - 0.5f) < SNAP_THRESHOLD) {
                nextY = 0.5f
                snapY = true
            }
        }

        val updatedDoc = state.document.copy(
            layers = state.document.layers.map { l ->
                if (l.id == id) l.copyWithGeometry(xNorm = nextX, yNorm = nextY) else l
            },
            updatedAt = System.currentTimeMillis()
        )
        _uiState.update {
            it.copy(
                document = updatedDoc,
                snappedCenterX = snapX,
                snappedCenterY = snapY,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        schedulePreviewRender(immediate = true)
    }

    fun endDragGesture() {
        dragSnapshotTaken = false
        _uiState.update { it.copy(snappedCenterX = false, snappedCenterY = false) }
    }

    fun centerSelectedLayer() {
        val id = _uiState.value.selectedLayerId ?: return
        val current = _uiState.value.document.layers.firstOrNull { it.id == id } ?: return
        if (current.isLocked) return
        commitDocumentChange { doc ->
            doc.copy(layers = doc.layers.map { if (it.id == id) it.copyWithGeometry(xNorm = 0.5f, yNorm = 0.5f) else it })
        }
    }

    fun resizeSelectedLayerBy(dwNorm: Float, dhNorm: Float) {
        val state = _uiState.value
        val id = state.selectedLayerId ?: return
        val current = state.document.layers.firstOrNull { it.id == id } ?: return
        if (current.isLocked) return
        if (!dragSnapshotTaken) {
            pushUndoSnapshot(state.document)
            dragSnapshotTaken = true
        }
        val updatedDoc = state.document.copy(
            layers = state.document.layers.map { l ->
                if (l.id == id) {
                    l.copyWithGeometry(
                        widthNorm = (l.widthNorm + dwNorm).coerceIn(0.08f, 1.4f),
                        heightNorm = (l.heightNorm + dhNorm).coerceIn(0.06f, 1.4f)
                    )
                } else l
            }
        )
        _uiState.update {
            it.copy(
                document = updatedDoc,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        schedulePreviewRender(immediate = true)
    }

    fun toggleLayerLock(layerId: String) {
        commitDocumentChange { doc ->
            doc.copy(layers = doc.layers.map { l -> if (l.id == layerId) l.copyWithGeometry(isLocked = !l.isLocked) else l })
        }
    }

    fun toggleLayerVisibility(layerId: String) {
        commitDocumentChange { doc ->
            doc.copy(layers = doc.layers.map { l -> if (l.id == layerId) l.copyWithGeometry(isVisible = !l.isVisible) else l })
        }
    }

    fun moveLayerUp(layerId: String) {
        val list = _uiState.value.document.layers
        val idx = list.indexOfFirst { it.id == layerId }
        if (idx < 0 || idx >= list.lastIndex) return
        commitDocumentChange { doc ->
            val mutable = doc.layers.toMutableList()
            val item = mutable.removeAt(idx)
            mutable.add(idx + 1, item)
            doc.copy(layers = mutable)
        }
    }

    fun moveLayerDown(layerId: String) {
        val list = _uiState.value.document.layers
        val idx = list.indexOfFirst { it.id == layerId }
        if (idx <= 0) return
        commitDocumentChange { doc ->
            val mutable = doc.layers.toMutableList()
            val item = mutable.removeAt(idx)
            mutable.add(idx - 1, item)
            doc.copy(layers = mutable)
        }
    }

    fun duplicateLayer(layerId: String) {
        val source = _uiState.value.document.layers.firstOrNull { it.id == layerId } ?: return
        val copy = source.duplicateWithFreshId()
        commitDocumentChange(selectNewId = copy.id) { doc ->
            doc.copy(layers = doc.layers + copy)
        }
    }

    fun deleteLayer(layerId: String) {
        val current = _uiState.value.document.layers.firstOrNull { it.id == layerId } ?: return
        if (current.isLocked) return
        commitDocumentChange { doc ->
            val next = doc.layers.filterNot { it.id == layerId }
            doc.copy(layers = next)
        }
        if (_uiState.value.selectedLayerId == layerId) {
            _uiState.update { it.copy(selectedLayerId = it.document.layers.lastOrNull()?.id) }
        }
    }

    fun undo() {
        if (undoStack.isEmpty()) return
        val prevJson = undoStack.removeLast()
        val decoded = DesignDocumentCodec.decode(prevJson).getOrNull() ?: return
        redoStack.addLast(DesignDocumentCodec.encode(_uiState.value.document))
        if (redoStack.size > MAX_HISTORY) redoStack.removeFirst()
        _uiState.update {
            it.copy(
                document = decoded,
                selectedLayerId = decoded.layers.firstOrNull { l -> l.id == it.selectedLayerId }?.id
                    ?: decoded.layers.lastOrNull()?.id,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        schedulePreviewRender()
    }

    fun redo() {
        if (redoStack.isEmpty()) return
        val nextJson = redoStack.removeLast()
        val decoded = DesignDocumentCodec.decode(nextJson).getOrNull() ?: return
        undoStack.addLast(DesignDocumentCodec.encode(_uiState.value.document))
        if (undoStack.size > MAX_HISTORY) undoStack.removeFirst()
        _uiState.update {
            it.copy(
                document = decoded,
                selectedLayerId = decoded.layers.firstOrNull { l -> l.id == it.selectedLayerId }?.id
                    ?: decoded.layers.lastOrNull()?.id,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        schedulePreviewRender()
    }

    fun selectedTextContrastRatio(): Double? {
        val doc = _uiState.value.document
        val txt = doc.layers.firstOrNull { it.id == _uiState.value.selectedLayerId } as? DesignLayer.TextLayer
            ?: return null
        val refBg = if (android.graphics.Color.alpha(txt.bgHighlightArgb.toAndroidColorInt()) >= 140) {
            txt.bgHighlightArgb
        } else if (doc.background.type == DesignBackgroundType.TRANSPARENT) {
            0xFF0F172A
        } else {
            doc.background.primaryColorArgb
        }
        return DesignCanvasRenderer.calculateContrastScore(txt.textColorArgb, refBg)
    }

    fun probeVideoDurationMs(uriString: String): Long {
        return VideoFrameExtractor.probeVideoDurationMs(appContext, uriString)
    }

    fun extractVideoFrame(videoUriString: String, timestampMs: Long) {
        viewModelScope.launch {
            _uiState.update { it.copy(isExtractingFrame = true, frameExtractError = null) }
            val result = withContext(Dispatchers.IO) {
                VideoFrameExtractor.extractFrame(appContext, videoUriString, timestampMs)
            }
            result.onSuccess { frame ->
                _uiState.update {
                    it.copy(isExtractingFrame = false, extractedFrame = frame, frameExtractError = null)
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isExtractingFrame = false, frameExtractError = err.localizedMessage ?: "Frame extraction failed")
                }
            }
        }
    }

    fun clearExtractedFrame() {
        _uiState.update { it.copy(extractedFrame = null, frameExtractError = null) }
    }

    fun generateAiThumbnailSuggestions(topic: String, language: AppLanguage) {
        if (!com.alaminitbd.onecreatorsoft.auth.AuthGateManager.isAuthenticated()) {
            _uiState.update { it.copy(isAiLoading = false, aiError = "Authentication required") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isAiLoading = true, aiError = null) }
            val result = withContext(Dispatchers.IO) {
                DesignAiAssistant.generateThumbnailSuggestions(appContext, topic, language)
            }
            result.onSuccess { s ->
                _uiState.update { it.copy(isAiLoading = false, aiSuggestion = s, aiError = null) }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isAiLoading = false,
                        aiError = err.localizedMessage ?: "AI suggestion unavailable"
                    )
                }
            }
        }
    }

    fun applyAiHeadline(headline: String) {
        val currentTextLayer = _uiState.value.document.layers
            .filterIsInstance<DesignLayer.TextLayer>()
            .firstOrNull { !it.isLocked }
        if (currentTextLayer != null) {
            commitDocumentChange(selectNewId = currentTextLayer.id) { doc ->
                doc.copy(layers = doc.layers.map { l ->
                    if (l.id == currentTextLayer.id && l is DesignLayer.TextLayer) l.copy(text = headline) else l
                })
            }
        } else {
            addTextLayer(initialText = headline, fontSizeNormalized = 0.115f)
        }
    }

    fun applyAiPalette(primaryArgb: Long, secondaryArgb: Long) {
        updateBackground(
            DesignBackgroundSpec(
                type = DesignBackgroundType.LINEAR_GRADIENT,
                primaryColorArgb = primaryArgb,
                secondaryColorArgb = secondaryArgb,
                gradientAngleDeg = 135f
            )
        )
    }

    fun exportDocument(
        format: DesignExportFormat,
        targetProjectId: String?,
        setAsProjectCover: Boolean,
        saveToGallery: Boolean
    ) {
        if (!com.alaminitbd.onecreatorsoft.auth.AuthGateManager.isAuthenticated()) {
            _uiState.update { it.copy(isExporting = false, exportError = "Authentication required") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isExporting = true, exportError = null, lastExportOutcome = null) }
            val result = withContext(Dispatchers.IO) {
                DesignExportManager.exportDesign(
                    context = appContext,
                    document = _uiState.value.document,
                    format = format,
                    database = database,
                    targetProjectId = targetProjectId,
                    setAsProjectCover = setAsProjectCover,
                    saveToGallery = saveToGallery
                )
            }
            result.onSuccess { outcome ->
                _uiState.update {
                    it.copy(isExporting = false, lastExportOutcome = outcome, exportError = null)
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isExporting = false, exportError = err.localizedMessage ?: "Export failed")
                }
            }
        }
    }

    fun copyExportToSaf(targetUri: Uri, onComplete: (Boolean, String?) -> Unit) {
        val file = _uiState.value.lastExportOutcome?.file ?: return
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                DesignExportManager.copyFileToUri(appContext, file, targetUri)
            }
            onComplete(res.isSuccess, res.exceptionOrNull()?.localizedMessage)
        }
    }

    fun clearExportOutcome() {
        _uiState.update { it.copy(lastExportOutcome = null, exportError = null) }
    }

    private fun pushUndoSnapshot(doc: DesignDocumentState) {
        undoStack.addLast(DesignDocumentCodec.encode(doc))
        if (undoStack.size > MAX_HISTORY) {
            undoStack.removeFirst()
        }
        redoStack.clear()
    }

    private fun commitDocumentChange(
        selectNewId: String? = null,
        transform: (DesignDocumentState) -> DesignDocumentState
    ) {
        val current = _uiState.value.document
        pushUndoSnapshot(current)
        val updated = transform(current).copy(updatedAt = System.currentTimeMillis())
        _uiState.update {
            it.copy(
                document = updated,
                selectedLayerId = selectNewId ?: it.selectedLayerId,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        schedulePreviewRender()
    }

    private fun schedulePreviewRender(immediate: Boolean = false) {
        renderJob?.cancel()
        renderJob = viewModelScope.launch {
            if (!immediate) delay(35L)
            val state = _uiState.value
            val doc = state.document
            val maxDim = max(doc.widthPx, doc.heightPx).coerceAtLeast(1)
            val scale = min(1f, MAX_PREVIEW_EDGE.toFloat() / maxDim.toFloat())
            val previewW = (doc.widthPx * scale).roundToInt().coerceAtLeast(DesignMeasurementMath.MIN_CANVAS_PX)
            val previewH = (doc.heightPx * scale).roundToInt().coerceAtLeast(DesignMeasurementMath.MIN_CANVAS_PX)

            val rendered = withContext(Dispatchers.Default) {
                DesignCanvasRenderer.renderToBitmap(
                    context = appContext,
                    document = doc,
                    targetWidth = previewW,
                    targetHeight = previewH,
                    guides = if (state.isPreviewOnlyMode) null else state.guides,
                    selectedLayerId = if (state.isPreviewOnlyMode) null else state.selectedLayerId
                )
            }
            val old = _previewBitmap.value
            _previewBitmap.value = rendered
            if (old != null && old !== rendered && !old.isRecycled) {
                old.recycle()
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        renderJob?.cancel()
        _previewBitmap.value?.let { if (!it.isRecycled) it.recycle() }
        _previewBitmap.value = null
    }
}
