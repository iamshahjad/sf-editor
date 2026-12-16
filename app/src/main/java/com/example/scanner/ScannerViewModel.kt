package com.example.scanner

import android.graphics.Bitmap
import android.graphics.PointF
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.SfEditorContainer
import com.example.core.database.DocumentEntity
import com.example.core.repository.SmartDocumentCategorizer
import com.example.core.storage.ExportOutputFormat
import com.example.core.storage.ExportSource
import com.example.core.storage.ExportSourceKind
import com.example.ocr.OcrEngine
import com.example.ocr.OcrLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class ScannedPageItem(
    val id: String = UUID.randomUUID().toString(),
    val rawFilePath: String,
    val processedFilePath: String,
    val quad: DocumentQuad = DocumentQuad(),
    val adjustments: ImageAdjustments = ImageAdjustments(),
    val strokes: List<PageStroke> = emptyList()
)

enum class ScannerStage {
    CAMERA_CAPTURE,
    CROP_ADJUST,
    REVIEW_AND_EDIT
}

data class ScannerUiState(
    val stage: ScannerStage = ScannerStage.CAMERA_CAPTURE,
    val mode: ScanMode = ScanMode.DOCUMENT,
    val documentTitle: String = defaultScanTitle(),
    val pages: List<ScannedPageItem> = emptyList(),
    val selectedPageIndex: Int = 0,
    val retakeTargetIndex: Int? = null,
    val flashEnabled: Boolean = false,
    val autoCaptureEnabled: Boolean = true,
    val applyFilterToAllPages: Boolean = false,
    val isProcessing: Boolean = false,
    val isRunningOcr: Boolean = false,
    val ocrExtractedText: String? = null,
    val ocrLanguage: OcrLanguage = OcrLanguage.MULTILINGUAL,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val lastSavedDocument: DocumentEntity? = null,
    val lastExportSource: ExportSource? = null,
    val previewRevision: Int = 0,
    val idCardPreset: IdCardPreset = IdCardPreset.AADHAAR,
    val qualityReport: DocumentQualityReport? = null,
    val isAnalyzingQuality: Boolean = false,
    val qualityTargetKb: Int? = null,
    val isAutoNaming: Boolean = false
)

private fun defaultScanTitle(): String {
    val dateStr = SimpleDateFormat("MMM d, yyyy", Locale.US).format(Date())
    return "SF Scan $dateStr"
}

class ScannerViewModel(private val container: SfEditorContainer) : ViewModel() {

    private val _uiState = MutableStateFlow(ScannerUiState())
    val uiState: StateFlow<ScannerUiState> = _uiState.asStateFlow()

    fun updateDocumentTitle(newTitle: String) {
        _uiState.update { it.copy(documentTitle = newTitle) }
    }

    fun setMode(mode: ScanMode) {
        val defaultFilter = when (mode) {
            ScanMode.RECEIPT -> ScanFilterType.LIGHT_TEXT
            ScanMode.NOTES -> ScanFilterType.SMART_CLEAN
            ScanMode.CERTIFICATE -> ScanFilterType.COLOR_ENHANCED
            else -> ScanFilterType.COLOR_ENHANCED
        }
        val defaultContrast = when (mode) {
            ScanMode.NOTES -> 1.18f
            ScanMode.CERTIFICATE -> 1.05f
            else -> 1.0f
        }
        _uiState.update { state ->
            val updatedTitle = when (mode) {
                ScanMode.ID_CARD -> SmartDocumentCategorizer.suggestAutoDocumentName("", state.idCardPreset.filePrefix, state.idCardPreset.filePrefix)
                ScanMode.NOTES -> SmartDocumentCategorizer.suggestAutoDocumentName("", "Class_Notes", "Class_Notes")
                ScanMode.CERTIFICATE -> SmartDocumentCategorizer.suggestAutoDocumentName("", "Certificate", "Certificate")
                else -> state.documentTitle
            }
            state.copy(mode = mode, documentTitle = updatedTitle, statusMessage = "${mode.label} mode selected — ${mode.hint}")
        }
        val currentIdx = _uiState.value.selectedPageIndex
        if (_uiState.value.pages.indices.contains(currentIdx)) {
            updateCurrentAdjustments { it.copy(filter = defaultFilter, contrast = defaultContrast) }
        }
    }

    fun setIdCardPreset(preset: IdCardPreset) {
        val suggested = SmartDocumentCategorizer.suggestAutoDocumentName("", preset.filePrefix, preset.filePrefix)
        _uiState.update {
            it.copy(
                idCardPreset = preset,
                documentTitle = suggested,
                statusMessage = "${preset.label} selected — front & back align onto 1 printable A4 page"
            )
        }
    }

    fun runQualityCheck(targetMaxKb: Int? = _uiState.value.qualityTargetKb) {
        val state = _uiState.value
        val page = state.pages.getOrNull(state.selectedPageIndex) ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isAnalyzingQuality = true, qualityTargetKb = targetMaxKb) }
            try {
                val bmp = container.fileManager.decodeSampledBitmapFromFile(File(page.processedFilePath), 1600)
                    ?: throw IllegalStateException("Could not load page for quality analysis.")
                val report = try {
                    SmartDocumentQualityAnalyzer.analyzeBitmap(bmp, targetMaxKb)
                } finally {
                    bmp.recycle()
                }
                _uiState.update {
                    it.copy(isAnalyzingQuality = false, qualityReport = report)
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isAnalyzingQuality = false, errorMessage = e.localizedMessage ?: "Quality check failed.")
                }
            }
        }
    }

    fun runSmartCleanCurrentPage(refreshQualityAfter: Boolean = false) {
        selectFilter(ScanFilterType.SMART_CLEAN)
        _uiState.update { it.copy(statusMessage = "Smart Cleaner removed shadows & stains") }
        if (refreshQualityAfter) {
            viewModelScope.launch {
                kotlinx.coroutines.delay(450L)
                runQualityCheck(_uiState.value.qualityTargetKb)
            }
        }
    }

    fun runAutoDocumentNaming() {
        val state = _uiState.value
        val page = state.pages.getOrNull(state.selectedPageIndex) ?: state.pages.firstOrNull() ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isAutoNaming = true, errorMessage = null) }
            try {
                val explicitType = when (state.mode) {
                    ScanMode.ID_CARD -> state.idCardPreset.filePrefix
                    ScanMode.NOTES -> "Class_Notes"
                    ScanMode.CERTIFICATE -> "Certificate"
                    else -> null
                }
                val bmp = container.fileManager.decodeSampledBitmapFromFile(File(page.processedFilePath), 1400)
                val ocrText = if (bmp != null) {
                    try {
                        OcrEngine.recognizeBitmap(bmp, OcrLanguage.ENGLISH_LATIN).fullText
                    } finally {
                        bmp.recycle()
                    }
                } else ""
                val suggested = SmartDocumentCategorizer.suggestAutoDocumentName(
                    ocrText = ocrText,
                    fallbackPrefix = "SF_Scan",
                    explicitDocType = explicitType
                )
                _uiState.update {
                    it.copy(
                        isAutoNaming = false,
                        documentTitle = suggested,
                        statusMessage = "Auto-named: $suggested"
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isAutoNaming = false, errorMessage = e.localizedMessage ?: "Auto-naming failed.")
                }
            }
        }
    }

    fun toggleFlash() {
        _uiState.update { it.copy(flashEnabled = !it.flashEnabled) }
    }

    fun toggleAutoCapture() {
        _uiState.update { state ->
            val next = !state.autoCaptureEnabled
            state.copy(
                autoCaptureEnabled = next,
                statusMessage = if (next) "Auto-Capture enabled" else "Auto-Capture paused (tap shutter manually)"
            )
        }
    }

    fun setApplyFilterToAllPages(enabled: Boolean) {
        _uiState.update { it.copy(applyFilterToAllPages = enabled) }
        if (enabled) {
            val state = _uiState.value
            val current = state.pages.getOrNull(state.selectedPageIndex) ?: return
            applyFilterAcrossAllPages(current.adjustments.filter, current.adjustments.filterIntensity)
        }
    }

    fun selectFilter(filter: ScanFilterType) {
        val state = _uiState.value
        if (state.applyFilterToAllPages && state.pages.size > 1) {
            val intensity = state.pages.getOrNull(state.selectedPageIndex)?.adjustments?.filterIntensity ?: 1.0f
            applyFilterAcrossAllPages(filter, intensity)
        } else {
            updateCurrentAdjustments { it.copy(filter = filter) }
        }
    }

    fun setFilterIntensity(intensity: Float) {
        val clamped = intensity.coerceIn(0.3f, 1.5f)
        val state = _uiState.value
        if (state.applyFilterToAllPages && state.pages.size > 1) {
            val filter = state.pages.getOrNull(state.selectedPageIndex)?.adjustments?.filter ?: ScanFilterType.COLOR_ENHANCED
            applyFilterAcrossAllPages(filter, clamped)
        } else {
            updateCurrentAdjustments { it.copy(filterIntensity = clamped) }
        }
    }

    fun setPageSizePreset(preset: PageSizePreset) {
        _uiState.update { state ->
            val idx = state.selectedPageIndex
            if (idx !in state.pages.indices) return@update state
            val list = state.pages.toMutableList()
            list[idx] = list[idx].copy(adjustments = list[idx].adjustments.copy(pageSize = preset))
            state.copy(pages = list, statusMessage = "Page size set to ${preset.label}")
        }
    }

    fun applyStrokesToCurrentPage(addedStrokes: List<PageStroke>) {
        if (addedStrokes.isEmpty()) return
        _uiState.update { state ->
            val idx = state.selectedPageIndex
            if (idx !in state.pages.indices) return@update state
            val list = state.pages.toMutableList()
            list[idx] = list[idx].copy(strokes = list[idx].strokes + addedStrokes)
            state.copy(pages = list)
        }
        reprocessCurrentPage(moveToReview = false)
    }

    fun runOcrOnCurrentPage(language: OcrLanguage = _uiState.value.ocrLanguage) {
        val state = _uiState.value
        val page = state.pages.getOrNull(state.selectedPageIndex) ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isRunningOcr = true, ocrLanguage = language, errorMessage = null) }
            try {
                val bmp = container.fileManager.decodeSampledBitmapFromFile(File(page.processedFilePath), 1600)
                    ?: throw IllegalStateException("Could not load page for OCR.")
                val res = try {
                    OcrEngine.recognizeBitmap(bmp, language)
                } finally {
                    bmp.recycle()
                }
                _uiState.update {
                    it.copy(
                        isRunningOcr = false,
                        ocrExtractedText = res.fullText.ifBlank { "No readable text was detected on this page." }
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isRunningOcr = false,
                        errorMessage = e.localizedMessage ?: "OCR extraction failed."
                    )
                }
            }
        }
    }

    fun clearOcrResult() {
        _uiState.update { it.copy(ocrExtractedText = null, isRunningOcr = false) }
    }

    fun openCameraForMorePages() {
        _uiState.update { it.copy(stage = ScannerStage.CAMERA_CAPTURE, retakeTargetIndex = null) }
    }

    fun startRetakePage(index: Int) {
        _uiState.update { it.copy(stage = ScannerStage.CAMERA_CAPTURE, retakeTargetIndex = index) }
    }

    fun openCropEditor(index: Int) {
        _uiState.update { it.copy(selectedPageIndex = index, stage = ScannerStage.CROP_ADJUST) }
    }

    fun openReviewStudio() {
        if (_uiState.value.pages.isNotEmpty()) {
            _uiState.update { it.copy(stage = ScannerStage.REVIEW_AND_EDIT) }
        }
    }

    fun selectPage(index: Int) {
        _uiState.update { it.copy(selectedPageIndex = index.coerceIn(0, (it.pages.size - 1).coerceAtLeast(0))) }
    }

    fun clearBanner() {
        _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    fun clearSavedDocumentEvent() {
        _uiState.update { it.copy(lastSavedDocument = null, lastExportSource = null) }
    }

    fun onCapturedFile(rawFile: File) {
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, errorMessage = null) }
            try {
                val bitmap = container.fileManager.decodeSampledBitmapFromFile(rawFile, HIGH_RES_SCAN_MAX_DIM)
                    ?: throw IllegalStateException("Could not decode captured photo.")
                ingestCapturedBitmap(bitmap, openCropForSingle = true)
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isProcessing = false, errorMessage = e.localizedMessage ?: "Capture failed.")
                }
            }
        }
    }

    fun onImportImages(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, errorMessage = null) }
            try {
                val isSingleImport = uris.size == 1
                var importedCount = 0
                for (uri in uris) {
                    val bitmap = container.fileManager.decodeSampledBitmapFromUri(uri, HIGH_RES_SCAN_MAX_DIM) ?: continue
                    ingestCapturedBitmap(
                        bitmap = bitmap,
                        openCropForSingle = isSingleImport
                    )
                    importedCount++
                }
                if (importedCount == 0) {
                    _uiState.update {
                        it.copy(isProcessing = false, errorMessage = "Unable to decode selected image(s).")
                    }
                } else if (!isSingleImport) {
                    _uiState.update {
                        it.copy(
                            isProcessing = false,
                            stage = ScannerStage.REVIEW_AND_EDIT,
                            selectedPageIndex = (it.pages.size - 1).coerceAtLeast(0),
                            statusMessage = "Imported $importedCount page(s) with auto-edge detection"
                        )
                    }
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isProcessing = false, errorMessage = e.localizedMessage ?: "Image import failed.")
                }
            }
        }
    }

    /**
     * Ingests pages returned from Google ML Kit Document Scanner (already corner-detected,
     * manually adjustable, and perspective-deskewed) directly into the Review & Edit studio
     * at up to 300 DPI resolution.
     */
    fun onImportMlKitPages(pageUris: List<Uri>) {
        if (pageUris.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, errorMessage = null) }
            try {
                var importedCount = 0
                for (uri in pageUris) {
                    val bitmap = container.fileManager.decodeSampledBitmapFromUri(uri, HIGH_RES_SCAN_MAX_DIM) ?: continue
                    val rawFile = container.fileManager.createUniqueFile(
                        container.fileManager.tempDir,
                        "scan_raw_${System.nanoTime()}",
                        "jpg"
                    )
                    val procFile = container.fileManager.createUniqueFile(
                        container.fileManager.tempDir,
                        "scan_proc_${System.nanoTime()}",
                        "jpg"
                    )
                    ImageProcessingEngine.saveBitmapAsJpg(bitmap, rawFile, 95)

                    val fullQuad = DocumentQuad.fullFrame()
                    val adjustments = ImageAdjustments(
                        filter = ScanFilterType.ORIGINAL,
                        sharpness = 0.22f,
                        pageSize = PageSizePreset.A4
                    )
                    val processed = ImageProcessingEngine.processDocumentBitmap(
                        source = bitmap,
                        quad = fullQuad,
                        adjustments = adjustments,
                        maxDim = HIGH_RES_SCAN_MAX_DIM
                    )
                    ImageProcessingEngine.saveBitmapAsJpg(processed, procFile, 92)
                    processed.recycle()
                    bitmap.recycle()

                    val item = ScannedPageItem(
                        rawFilePath = rawFile.absolutePath,
                        processedFilePath = procFile.absolutePath,
                        quad = fullQuad,
                        adjustments = adjustments
                    )
                    _uiState.update { state ->
                        val list = state.pages.toMutableList()
                        val retake = state.retakeTargetIndex
                        if (retake != null && retake in list.indices) {
                            list[retake] = item
                        } else {
                            list.add(item)
                        }
                        state.copy(
                            pages = list,
                            retakeTargetIndex = null,
                            previewRevision = state.previewRevision + 1
                        )
                    }
                    importedCount++
                }
                if (importedCount == 0) {
                    _uiState.update {
                        it.copy(
                            isProcessing = false,
                            errorMessage = "Unable to decode scanned document pages."
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            isProcessing = false,
                            stage = ScannerStage.REVIEW_AND_EDIT,
                            selectedPageIndex = (it.pages.size - 1).coerceAtLeast(0),
                            statusMessage = "Scanned $importedCount page(s) in crisp 300 DPI"
                        )
                    }
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isProcessing = false, errorMessage = e.localizedMessage ?: "Scanner import failed.")
                }
            }
        }
    }

    private suspend fun ingestCapturedBitmap(bitmap: Bitmap, openCropForSingle: Boolean) {
        val mode = _uiState.value.mode
        val defaultFilter = when (mode) {
            ScanMode.RECEIPT -> ScanFilterType.LIGHT_TEXT
            ScanMode.NOTES -> ScanFilterType.SMART_CLEAN
            ScanMode.CERTIFICATE -> ScanFilterType.COLOR_ENHANCED
            else -> ScanFilterType.COLOR_ENHANCED
        }

        if (mode == ScanMode.BOOK && _uiState.value.retakeTargetIndex == null) {
            val (leftBmp, rightBmp) = withContext(Dispatchers.Default) {
                ImageProcessingEngine.splitBookSpread(bitmap)
            }
            bitmap.recycle()
            addBitmapPage(leftBmp, defaultFilter)
            addBitmapPage(rightBmp, defaultFilter)
            _uiState.update {
                it.copy(
                    isProcessing = false,
                    stage = ScannerStage.REVIEW_AND_EDIT,
                    selectedPageIndex = (it.pages.size - 1).coerceAtLeast(0),
                    statusMessage = "Book spread split into 2 pages"
                )
            }
            return
        }

        addBitmapPage(bitmap, defaultFilter)
        val retakeIdx = _uiState.value.retakeTargetIndex
        _uiState.update { state ->
            val nextStage = when {
                !openCropForSingle -> ScannerStage.REVIEW_AND_EDIT
                mode == ScanMode.BATCH && retakeIdx == null -> ScannerStage.CAMERA_CAPTURE
                mode == ScanMode.ID_CARD && state.pages.size == 1 && retakeIdx == null -> ScannerStage.CAMERA_CAPTURE
                else -> ScannerStage.CROP_ADJUST
            }
            val msg = when {
                mode == ScanMode.BATCH && retakeIdx == null -> "Page ${state.pages.size} added — ready for next"
                mode == ScanMode.ID_CARD && state.pages.size == 1 -> "Front captured — now scan ID card back"
                else -> null
            }
            state.copy(
                isProcessing = false,
                retakeTargetIndex = null,
                stage = nextStage,
                selectedPageIndex = (state.pages.size - 1).coerceAtLeast(0),
                statusMessage = msg
            )
        }
    }

    private suspend fun addBitmapPage(bitmap: Bitmap, filter: ScanFilterType) {
        val rawFile = container.fileManager.createUniqueFile(container.fileManager.tempDir, "scan_raw_${System.nanoTime()}", "jpg")
        val procFile = container.fileManager.createUniqueFile(container.fileManager.tempDir, "scan_proc_${System.nanoTime()}", "jpg")
        ImageProcessingEngine.saveBitmapAsJpg(bitmap, rawFile, 95)

        val quad = ImageProcessingEngine.detectDocumentQuad(bitmap)
        val adjustments = ImageAdjustments(filter = filter)
        val processed = ImageProcessingEngine.processDocumentBitmap(
            source = bitmap,
            quad = quad,
            adjustments = adjustments,
            maxDim = HIGH_RES_SCAN_MAX_DIM
        )
        ImageProcessingEngine.saveBitmapAsJpg(processed, procFile, 92)
        processed.recycle()
        bitmap.recycle()

        val item = ScannedPageItem(
            rawFilePath = rawFile.absolutePath,
            processedFilePath = procFile.absolutePath,
            quad = quad,
            adjustments = adjustments
        )
        _uiState.update { state ->
            val list = state.pages.toMutableList()
            val retake = state.retakeTargetIndex
            if (retake != null && retake in list.indices) {
                list[retake] = item
            } else {
                list.add(item)
            }
            state.copy(pages = list, previewRevision = state.previewRevision + 1)
        }
    }

    fun updateQuadCorner(cornerIndex: Int, newPoint: PointF) {
        val clamped = PointF(newPoint.x.coerceIn(0.01f, 0.99f), newPoint.y.coerceIn(0.01f, 0.99f))
        _uiState.update { state ->
            val idx = state.selectedPageIndex
            if (idx !in state.pages.indices) return@update state
            val page = state.pages[idx]
            val q = page.quad
            val updatedQuad = when (cornerIndex) {
                0 -> q.copy(topLeft = clamped)
                1 -> q.copy(topRight = clamped)
                2 -> q.copy(bottomRight = clamped)
                else -> q.copy(bottomLeft = clamped)
            }
            val list = state.pages.toMutableList()
            list[idx] = page.copy(quad = updatedQuad)
            state.copy(pages = list)
        }
    }

    fun autoDetectCurrentQuad() {
        val state = _uiState.value
        val page = state.pages.getOrNull(state.selectedPageIndex) ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true) }
            val raw = container.fileManager.decodeSampledBitmapFromFile(File(page.rawFilePath), 1800)
            if (raw != null) {
                val detected = ImageProcessingEngine.detectDocumentQuad(raw)
                raw.recycle()
                _uiState.update { s ->
                    val list = s.pages.toMutableList()
                    if (s.selectedPageIndex in list.indices) {
                        list[s.selectedPageIndex] = list[s.selectedPageIndex].copy(quad = detected)
                    }
                    s.copy(pages = list, isProcessing = false, statusMessage = "Edges detected automatically")
                }
            } else {
                _uiState.update { it.copy(isProcessing = false, errorMessage = "Unable to load source image for auto-detection.") }
            }
        }
    }

    fun applyCropAndProceedToReview() {
        reprocessCurrentPage(moveToReview = true)
    }

    fun updateCurrentAdjustments(transform: (ImageAdjustments) -> ImageAdjustments) {
        _uiState.update { state ->
            val idx = state.selectedPageIndex
            if (idx !in state.pages.indices) return@update state
            val list = state.pages.toMutableList()
            val updated = list[idx].copy(adjustments = transform(list[idx].adjustments))
            list[idx] = updated
            state.copy(pages = list)
        }
        reprocessCurrentPage(moveToReview = false)
    }

    fun rotateCurrentPage() {
        updateCurrentAdjustments { it.copy(rotationDegrees = (it.rotationDegrees + 90) % 360) }
    }

    private fun applyFilterAcrossAllPages(filter: ScanFilterType, intensity: Float) {
        val updatedPages = _uiState.value.pages.map { page ->
            page.copy(adjustments = page.adjustments.copy(filter = filter, filterIntensity = intensity))
        }
        _uiState.update { it.copy(pages = updatedPages, isProcessing = true) }
        viewModelScope.launch {
            try {
                for (page in updatedPages) {
                    val raw = container.fileManager.decodeSampledBitmapFromFile(File(page.rawFilePath), HIGH_RES_SCAN_MAX_DIM) ?: continue
                    val processed = ImageProcessingEngine.processDocumentBitmap(
                        source = raw,
                        quad = page.quad,
                        adjustments = page.adjustments,
                        strokes = page.strokes,
                        maxDim = HIGH_RES_SCAN_MAX_DIM
                    )
                    raw.recycle()
                    ImageProcessingEngine.saveBitmapAsJpg(processed, File(page.processedFilePath), 92)
                    processed.recycle()
                }
                _uiState.update { s ->
                    s.copy(
                        isProcessing = false,
                        previewRevision = s.previewRevision + 1,
                        statusMessage = "Applied ${filter.label} to all ${updatedPages.size} page(s)"
                    )
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isProcessing = false, errorMessage = e.localizedMessage) }
            }
        }
    }

    private fun reprocessCurrentPage(moveToReview: Boolean) {
        val state = _uiState.value
        val idx = state.selectedPageIndex
        val page = state.pages.getOrNull(idx) ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true) }
            try {
                val raw = container.fileManager.decodeSampledBitmapFromFile(File(page.rawFilePath), HIGH_RES_SCAN_MAX_DIM)
                    ?: throw IllegalStateException("Scan source image not found.")
                val processed = ImageProcessingEngine.processDocumentBitmap(
                    source = raw,
                    quad = page.quad,
                    adjustments = page.adjustments,
                    strokes = page.strokes,
                    maxDim = HIGH_RES_SCAN_MAX_DIM
                )
                raw.recycle()
                ImageProcessingEngine.saveBitmapAsJpg(processed, File(page.processedFilePath), 92)
                processed.recycle()
                _uiState.update { s ->
                    s.copy(
                        isProcessing = false,
                        stage = if (moveToReview) ScannerStage.REVIEW_AND_EDIT else s.stage,
                        previewRevision = s.previewRevision + 1
                    )
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isProcessing = false, errorMessage = e.localizedMessage) }
            }
        }
    }

    fun reorderPage(fromIndex: Int, toIndex: Int) {
        _uiState.update { state ->
            if (fromIndex !in state.pages.indices || toIndex !in state.pages.indices || fromIndex == toIndex) {
                return@update state
            }
            val list = state.pages.toMutableList()
            val item = list.removeAt(fromIndex)
            list.add(toIndex, item)
            val newSelected = when (state.selectedPageIndex) {
                fromIndex -> toIndex
                in (fromIndex + 1)..toIndex -> state.selectedPageIndex - 1
                in toIndex until fromIndex -> state.selectedPageIndex + 1
                else -> state.selectedPageIndex
            }
            state.copy(
                pages = list,
                selectedPageIndex = newSelected.coerceIn(0, list.lastIndex)
            )
        }
    }

    fun deletePage(index: Int) {
        _uiState.update { state ->
            if (index !in state.pages.indices) return@update state
            val list = state.pages.toMutableList()
            list.removeAt(index)
            val newStage = if (list.isEmpty()) ScannerStage.CAMERA_CAPTURE else state.stage
            state.copy(
                pages = list,
                selectedPageIndex = index.coerceAtMost((list.size - 1).coerceAtLeast(0)),
                stage = newStage
            )
        }
    }

    fun exportForShare(
        format: ExportFormat,
        quality: ExportQuality,
        customName: String = _uiState.value.documentTitle,
        onReady: (files: List<File>, mimeType: String) -> Unit
    ) {
        val pages = _uiState.value.pages
        if (pages.isEmpty()) return
        val mode = _uiState.value.mode
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, errorMessage = null) }
            try {
                val shareDir = File(container.fileManager.tempDir, "share_exports").apply { mkdirs() }
                val baseName = customName.ifBlank { defaultScanTitle() }
                val pageSizes = pages.map { it.adjustments.pageSize }
                val exportedFiles = ArrayList<File>()

                if (format == ExportFormat.PDF && !(mode == ScanMode.ID_CARD && pages.size >= 2)) {
                    val outPdf = container.fileManager.createUniqueFile(shareDir, baseName, format.extension)
                    ImageProcessingEngine.exportScannedPagesToPdf(
                        pageCount = pages.size,
                        outputPdfFile = outPdf,
                        jpegQuality = quality.pdfQuality,
                        maxDimension = quality.maxDimension,
                        pageSizes = pageSizes,
                        loadPageBitmap = { idx, maxDim ->
                            container.fileManager.decodeSampledBitmapFromFile(File(pages[idx].processedFilePath), maxDim)
                        }
                    )
                    exportedFiles.add(outPdf)
                } else {
                    val bitmaps = loadPreparedPageBitmaps(pages, mode, quality.maxDimension)
                    try {
                        if (format == ExportFormat.PDF) {
                            val outPdf = container.fileManager.createUniqueFile(shareDir, baseName, format.extension)
                            ImageProcessingEngine.exportBitmapsToPdf(
                                bitmaps = bitmaps,
                                outputPdfFile = outPdf,
                                jpegQuality = quality.pdfQuality,
                                maxDimension = quality.maxDimension,
                                pageSizes = pageSizes
                            )
                            exportedFiles.add(outPdf)
                        } else {
                            bitmaps.forEachIndexed { idx, bmp ->
                                val pageName = if (bitmaps.size == 1) baseName else "${baseName}_p${idx + 1}"
                                val outImg = container.fileManager.createUniqueFile(shareDir, pageName, format.extension)
                                ImageProcessingEngine.exportBitmapToFormat(bmp, outImg, format, quality)
                                exportedFiles.add(outImg)
                            }
                        }
                    } finally {
                        bitmaps.forEach { if (!it.isRecycled) it.recycle() }
                    }
                }

                _uiState.update { it.copy(isProcessing = false) }
                onReady(exportedFiles, format.mimeType)
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isProcessing = false, errorMessage = e.localizedMessage ?: "Export failed.")
                }
            }
        }
    }

    fun saveScan(
        customName: String = _uiState.value.documentTitle,
        format: ExportFormat = ExportFormat.PDF,
        quality: ExportQuality = ExportQuality.HIGH
    ) {
        val pages = _uiState.value.pages
        if (pages.isEmpty()) return
        val mode = _uiState.value.mode
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, errorMessage = null) }
            try {
                val docBaseName = customName.ifBlank { defaultScanTitle() }
                val pageSizes = pages.map { it.adjustments.pageSize }

                var savedEntity: DocumentEntity? = null
                var exportSource: ExportSource? = null
                var statusMsg = ""

                if (format == ExportFormat.PDF && !(mode == ScanMode.ID_CARD && pages.size >= 2)) {
                    val destPdf = container.fileManager.createUniqueFile(
                        container.fileManager.documentsDir,
                        docBaseName,
                        format.extension
                    )
                    val pageCount = ImageProcessingEngine.exportScannedPagesToPdf(
                        pageCount = pages.size,
                        outputPdfFile = destPdf,
                        jpegQuality = quality.pdfQuality,
                        maxDimension = quality.maxDimension,
                        pageSizes = pageSizes,
                        loadPageBitmap = { idx, maxDim ->
                            container.fileManager.decodeSampledBitmapFromFile(File(pages[idx].processedFilePath), maxDim)
                        }
                    )
                    savedEntity = container.repository.registerLocalFile(
                        file = destPdf,
                        displayName = destPdf.name,
                        mimeType = format.mimeType,
                        pageCount = pageCount
                    )
                    statusMsg = "Saved PDF (${savedEntity.name})"
                    exportSource = ExportSource(
                        title = "Scan Ready to Save & Share",
                        summary = "${savedEntity.name} • $pageCount page(s)",
                        baseName = destPdf.nameWithoutExtension,
                        files = listOf(destPdf),
                        sourceKind = ExportSourceKind.PDF,
                        defaultFormat = ExportOutputFormat.PDF,
                        savedDocumentId = savedEntity.id,
                        pageCount = pageCount
                    )
                } else {
                    val bitmaps = loadPreparedPageBitmaps(pages, mode, quality.maxDimension)
                    try {
                        if (format == ExportFormat.PDF) {
                            val destPdf = container.fileManager.createUniqueFile(
                                container.fileManager.documentsDir,
                                docBaseName,
                                format.extension
                            )
                            val pageCount = ImageProcessingEngine.exportBitmapsToPdf(
                                bitmaps = bitmaps,
                                outputPdfFile = destPdf,
                                jpegQuality = quality.pdfQuality,
                                maxDimension = quality.maxDimension,
                                pageSizes = pageSizes
                            )
                            savedEntity = container.repository.registerLocalFile(
                                file = destPdf,
                                displayName = destPdf.name,
                                mimeType = format.mimeType,
                                pageCount = pageCount
                            )
                            statusMsg = "Saved PDF (${savedEntity.name})"
                            exportSource = ExportSource(
                                title = "Scan Ready to Save & Share",
                                summary = "${savedEntity.name} • $pageCount page(s)",
                                baseName = destPdf.nameWithoutExtension,
                                files = listOf(destPdf),
                                sourceKind = ExportSourceKind.PDF,
                                defaultFormat = ExportOutputFormat.PDF,
                                savedDocumentId = savedEntity.id,
                                pageCount = pageCount
                            )
                        } else {
                            val savedFiles = mutableListOf<File>()
                            bitmaps.forEachIndexed { idx, bmp ->
                                val name = if (bitmaps.size == 1) docBaseName else "${docBaseName}_p${idx + 1}"
                                val dest = container.fileManager.createUniqueFile(
                                    container.fileManager.documentsDir,
                                    name,
                                    format.extension
                                )
                                ImageProcessingEngine.exportBitmapToFormat(bmp, dest, format, quality)
                                savedFiles.add(dest)
                                savedEntity = container.repository.registerLocalFile(
                                    file = dest,
                                    displayName = dest.name,
                                    mimeType = format.mimeType,
                                    pageCount = 1
                                )
                            }
                            statusMsg = "Saved ${bitmaps.size} ${format.label} file(s) to Documents"
                            val defaultFmt = when (format) {
                                ExportFormat.PNG -> ExportOutputFormat.PNG
                                else -> ExportOutputFormat.JPEG
                            }
                            exportSource = ExportSource(
                                title = "Scan Ready to Save & Share",
                                summary = "${savedFiles.size} scanned page(s) • ${format.label}",
                                baseName = docBaseName,
                                files = savedFiles,
                                sourceKind = ExportSourceKind.IMAGES,
                                defaultFormat = defaultFmt,
                                savedDocumentId = null,
                                pageCount = savedFiles.size
                            )
                        }
                    } finally {
                        bitmaps.forEach { if (!it.isRecycled) it.recycle() }
                    }
                }

                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        statusMessage = statusMsg,
                        lastSavedDocument = savedEntity,
                        lastExportSource = exportSource
                    )
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isProcessing = false, errorMessage = e.localizedMessage ?: "Save failed.") }
            }
        }
    }

    private suspend fun loadPreparedPageBitmaps(
        pages: List<ScannedPageItem>,
        mode: ScanMode,
        maxDimension: Int = HIGH_RES_SCAN_MAX_DIM
    ): List<Bitmap> =
        withContext(Dispatchers.IO) {
            val loaded = pages.mapNotNull {
                container.fileManager.decodeSampledBitmapFromFile(File(it.processedFilePath), maxDimension)
            }
            if (mode == ScanMode.ID_CARD && loaded.size >= 2) {
                val cardTitle = _uiState.value.idCardPreset.label
                val combined = ImageProcessingEngine.composeIdCardSheet(loaded[0], loaded[1], cardTitle)
                loaded.forEach { it.recycle() }
                listOf(combined)
            } else {
                loaded
            }
        }

    companion object {
        private const val HIGH_RES_SCAN_MAX_DIM = 3508
    }

    class Factory(private val container: SfEditorContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ScannerViewModel(container) as T
        }
    }
}
