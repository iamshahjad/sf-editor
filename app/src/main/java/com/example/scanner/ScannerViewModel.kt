package com.example.scanner

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.PointF
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.SfEditorContainer
import com.example.core.database.DocumentEntity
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
    val adjustments: ImageAdjustments = ImageAdjustments()
)

enum class ScannerStage {
    CAMERA_CAPTURE,
    CROP_ADJUST,
    REVIEW_AND_EDIT
}

data class ScannerUiState(
    val stage: ScannerStage = ScannerStage.CAMERA_CAPTURE,
    val mode: ScanMode = ScanMode.DOCUMENT,
    val pages: List<ScannedPageItem> = emptyList(),
    val selectedPageIndex: Int = 0,
    val retakeTargetIndex: Int? = null,
    val flashEnabled: Boolean = false,
    val isProcessing: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val lastSavedDocument: DocumentEntity? = null,
    val previewRevision: Int = 0
)

class ScannerViewModel(private val container: SfEditorContainer) : ViewModel() {

    private val _uiState = MutableStateFlow(ScannerUiState())
    val uiState: StateFlow<ScannerUiState> = _uiState.asStateFlow()

    fun setMode(mode: ScanMode) {
        val defaultFilter = when (mode) {
            ScanMode.RECEIPT -> ScanFilterType.BLACK_AND_WHITE
            else -> ScanFilterType.COLOR_ENHANCED
        }
        _uiState.update { state ->
            state.copy(mode = mode, statusMessage = "${mode.label} mode selected")
        }
        val currentIdx = _uiState.value.selectedPageIndex
        if (_uiState.value.pages.indices.contains(currentIdx)) {
            updateCurrentAdjustments { it.copy(filter = defaultFilter) }
        }
    }

    fun toggleFlash() {
        _uiState.update { it.copy(flashEnabled = !it.flashEnabled) }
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
        _uiState.update { it.copy(lastSavedDocument = null) }
    }

    fun onCapturedFile(rawFile: File) {
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, errorMessage = null) }
            try {
                val bitmap = container.fileManager.decodeSampledBitmapFromFile(rawFile, 1800)
                    ?: throw IllegalStateException("Could not decode captured photo.")
                ingestCapturedBitmap(bitmap)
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
                for (uri in uris) {
                    val bitmap = container.fileManager.decodeSampledBitmapFromUri(uri, 1800) ?: continue
                    ingestCapturedBitmap(bitmap, autoAdvanceToReview = true)
                }
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        stage = if (it.pages.isNotEmpty()) ScannerStage.REVIEW_AND_EDIT else it.stage,
                        statusMessage = "Imported ${uris.size} image(s) with auto-edge detection"
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isProcessing = false, errorMessage = e.localizedMessage ?: "Image import failed.")
                }
            }
        }
    }

    private suspend fun ingestCapturedBitmap(bitmap: Bitmap, autoAdvanceToReview: Boolean = false) {
        val mode = _uiState.value.mode
        val defaultFilter = if (mode == ScanMode.RECEIPT) ScanFilterType.BLACK_AND_WHITE else ScanFilterType.COLOR_ENHANCED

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
                autoAdvanceToReview -> ScannerStage.REVIEW_AND_EDIT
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
        val processed = ImageProcessingEngine.processDocumentBitmap(bitmap, quad, adjustments)
        ImageProcessingEngine.saveBitmapAsJpg(processed, procFile, 90)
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
            val raw = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(page.rawFilePath) }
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
                _uiState.update { it.copy(isProcessing = false) }
            }
        }
    }

    fun resetCurrentQuadFullFrame() {
        _uiState.update { s ->
            val list = s.pages.toMutableList()
            if (s.selectedPageIndex in list.indices) {
                list[s.selectedPageIndex] = list[s.selectedPageIndex].copy(
                    quad = DocumentQuad(
                        PointF(0.01f, 0.01f),
                        PointF(0.99f, 0.01f),
                        PointF(0.99f, 0.99f),
                        PointF(0.01f, 0.99f)
                    )
                )
            }
            s.copy(pages = list)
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

    private fun reprocessCurrentPage(moveToReview: Boolean) {
        val state = _uiState.value
        val idx = state.selectedPageIndex
        val page = state.pages.getOrNull(idx) ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true) }
            try {
                val raw = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(page.rawFilePath) }
                    ?: throw IllegalStateException("Scan source not found.")
                val processed = ImageProcessingEngine.processDocumentBitmap(raw, page.quad, page.adjustments)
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

    fun movePage(index: Int, delta: Int) {
        _uiState.update { state ->
            val target = index + delta
            if (index !in state.pages.indices || target !in state.pages.indices) return@update state
            val list = state.pages.toMutableList()
            val item = list.removeAt(index)
            list.add(target, item)
            state.copy(pages = list, selectedPageIndex = target)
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

    fun saveScanAsPdf(customName: String) {
        val pages = _uiState.value.pages
        if (pages.isEmpty()) return
        val mode = _uiState.value.mode
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, errorMessage = null) }
            try {
                val defaultStamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                val docBaseName = customName.ifBlank { "SF_Scan_$defaultStamp" }
                val destPdf = container.fileManager.createUniqueFile(container.fileManager.documentsDir, docBaseName, "pdf")

                val bitmaps = withContext(Dispatchers.IO) {
                    val loaded = pages.mapNotNull { BitmapFactory.decodeFile(it.processedFilePath) }
                    if (mode == ScanMode.ID_CARD && loaded.size >= 2) {
                        val combined = ImageProcessingEngine.composeIdCardSheet(loaded[0], loaded[1])
                        loaded.forEach { it.recycle() }
                        listOf(combined)
                    } else {
                        loaded
                    }
                }
                val pageCount = ImageProcessingEngine.exportBitmapsToPdf(bitmaps, destPdf)
                bitmaps.forEach { it.recycle() }

                val savedEntity = container.repository.registerLocalFile(
                    file = destPdf,
                    displayName = destPdf.name,
                    mimeType = "application/pdf",
                    pageCount = pageCount
                )
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        statusMessage = "Saved PDF (${savedEntity.name})",
                        lastSavedDocument = savedEntity
                    )
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isProcessing = false, errorMessage = e.localizedMessage ?: "PDF export failed.") }
            }
        }
    }

    fun saveScanAsJpg(customName: String) {
        val pages = _uiState.value.pages
        if (pages.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, errorMessage = null) }
            try {
                val defaultStamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                val baseName = customName.ifBlank { "SF_Scan_$defaultStamp" }
                var lastSaved: DocumentEntity? = null
                pages.forEachIndexed { idx, page ->
                    val name = if (pages.size == 1) baseName else "${baseName}_p${idx + 1}"
                    val dest = container.fileManager.createUniqueFile(container.fileManager.documentsDir, name, "jpg")
                    withContext(Dispatchers.IO) {
                        File(page.processedFilePath).copyTo(dest, overwrite = true)
                    }
                    lastSaved = container.repository.registerLocalFile(
                        file = dest,
                        displayName = dest.name,
                        mimeType = "image/jpeg",
                        pageCount = 1
                    )
                }
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        statusMessage = "Saved ${pages.size} JPG image(s) to Documents",
                        lastSavedDocument = lastSaved
                    )
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isProcessing = false, errorMessage = e.localizedMessage ?: "JPG export failed.") }
            }
        }
    }

    class Factory(private val container: SfEditorContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ScannerViewModel(container) as T
        }
    }
}
