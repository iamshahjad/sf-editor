package com.example.examtools

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.SfEditorContainer
import com.example.core.database.DocumentEntity
import com.example.core.storage.ExportOutputFormat
import com.example.core.storage.ExportSource
import com.example.core.storage.ExportSourceKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ExamImageStudioUiState(
    val toolType: ExamImageToolType,
    val selectedPresetId: String,
    val config: ExamImageConfig,
    val widthInput: String,
    val heightInput: String,
    val maxKbInput: String,
    val sourceFileName: String? = null,
    val hasSourceImage: Boolean = false,
    val processedResult: ProcessedImageResult? = null,
    val selectedSheetLayout: PassportSheetLayout = PassportSheetLayout.SHEET_A4_12,
    val isProcessing: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val processedPreviewFile: File? = null,
    val savedImageFile: File? = null,
    val savedImageDoc: DocumentEntity? = null,
    val savedSheetPdfDoc: DocumentEntity? = null,
    val sheetExportSource: ExportSource? = null
)

class ExamImageStudioViewModel(
    private val container: SfEditorContainer,
    initialTool: ExamImageToolType
) : ViewModel() {

    private val firstPreset = ExamPortalPresets.presetsFor(initialTool).first()

    private val _uiState = MutableStateFlow(
        ExamImageStudioUiState(
            toolType = initialTool,
            selectedPresetId = firstPreset.id,
            config = ExamImageConfig(
                toolType = initialTool,
                targetWidthPx = firstPreset.widthPx,
                targetHeightPx = firstPreset.heightPx,
                minKb = firstPreset.minKb,
                maxKb = firstPreset.maxKb,
                enhanceInkAndWhitenBg = firstPreset.enableInkCleanup
            ),
            widthInput = firstPreset.widthPx.toString(),
            heightInput = firstPreset.heightPx.toString(),
            maxKbInput = firstPreset.maxKb.toString()
        )
    )
    val uiState: StateFlow<ExamImageStudioUiState> = _uiState.asStateFlow()

    private var sourceBitmap: Bitmap? = null

    fun selectImageFromUri(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, errorMessage = null, statusMessage = null) }
            runCatching {
                val decoded = container.fileManager.decodeSampledBitmapFromUri(uri, maxDimension = 2048)
                    ?: throw IllegalArgumentException("Could not decode the selected image.")
                val name = container.fileManager.queryDisplayName(uri) ?: "Selected Image"
                decoded to name
            }.onSuccess { (bmp, name) ->
                sourceBitmap?.takeIf { !it.isRecycled }?.recycle()
                sourceBitmap = bmp
                _uiState.update {
                    it.copy(
                        sourceFileName = name,
                        hasSourceImage = true,
                        savedImageFile = null,
                        savedImageDoc = null,
                        savedSheetPdfDoc = null
                    )
                }
                reprocessCurrentBitmap()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        errorMessage = err.localizedMessage ?: "Failed to load image."
                    )
                }
            }
        }
    }

    fun applyPreset(preset: PortalPreset) {
        _uiState.update { state ->
            state.copy(
                selectedPresetId = preset.id,
                widthInput = preset.widthPx.toString(),
                heightInput = preset.heightPx.toString(),
                maxKbInput = preset.maxKb.toString(),
                config = state.config.copy(
                    targetWidthPx = preset.widthPx,
                    targetHeightPx = preset.heightPx,
                    minKb = preset.minKb,
                    maxKb = preset.maxKb,
                    enhanceInkAndWhitenBg = preset.enableInkCleanup
                ),
                savedImageFile = null,
                savedImageDoc = null,
                savedSheetPdfDoc = null
            )
        }
        reprocessCurrentBitmap()
    }

    fun updateCustomDimensions(widthStr: String, heightStr: String, maxKbStr: String) {
        val w = widthStr.toIntOrNull()
        val h = heightStr.toIntOrNull()
        val kb = maxKbStr.toIntOrNull()
        _uiState.update { state ->
            state.copy(
                selectedPresetId = "custom",
                widthInput = widthStr,
                heightInput = heightStr,
                maxKbInput = maxKbStr,
                config = state.config.copy(
                    targetWidthPx = (w ?: state.config.targetWidthPx).coerceIn(48, 2400),
                    targetHeightPx = (h ?: state.config.targetHeightPx).coerceIn(48, 2400),
                    maxKb = (kb ?: state.config.maxKb).coerceIn(5, 2000),
                    minKb = 0
                ),
                savedImageFile = null
            )
        }
        if (w != null && h != null && kb != null && w >= 48 && h >= 48 && kb >= 5) {
            reprocessCurrentBitmap()
        }
    }

    fun rotate90() {
        _uiState.update { state ->
            val nextRot = (state.config.rotationDegrees + 90) % 360
            state.copy(config = state.config.copy(rotationDegrees = nextRot))
        }
        reprocessCurrentBitmap()
    }

    fun setCenterCrop(enabled: Boolean) {
        _uiState.update { state ->
            state.copy(config = state.config.copy(centerCropToAspect = enabled))
        }
        reprocessCurrentBitmap()
    }

    fun setEnhanceInk(enabled: Boolean) {
        _uiState.update { state ->
            state.copy(config = state.config.copy(enhanceInkAndWhitenBg = enabled))
        }
        reprocessCurrentBitmap()
    }

    fun setStudioBorder(enabled: Boolean) {
        _uiState.update { state ->
            state.copy(config = state.config.copy(addStudioBorder = enabled))
        }
        reprocessCurrentBitmap()
    }

    fun setBackgroundStyle(style: PassportBgStyle) {
        _uiState.update { state ->
            state.copy(config = state.config.copy(backgroundStyle = style))
        }
        reprocessCurrentBitmap()
    }

    fun setThumbSide(side: ThumbSide) {
        _uiState.update { state ->
            state.copy(config = state.config.copy(thumbSide = side))
        }
    }

    fun setCaption(name: String, date: String) {
        _uiState.update { state ->
            state.copy(
                config = state.config.copy(
                    captionName = name.take(36),
                    captionDate = date.take(24)
                )
            )
        }
        reprocessCurrentBitmap()
    }

    fun setSheetLayout(layout: PassportSheetLayout) {
        _uiState.update { it.copy(selectedSheetLayout = layout) }
    }

    fun saveProcessedJpgToDocuments() {
        val result = _uiState.value.processedResult ?: return
        val cfg = _uiState.value.config
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, errorMessage = null, statusMessage = null) }
            runCatching {
                val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                val baseName = when (cfg.toolType) {
                    ExamImageToolType.PHOTO_RESIZER -> "ExamPhoto_${result.widthPx}x${result.heightPx}_$stamp"
                    ExamImageToolType.SIGNATURE_RESIZER -> "Signature_${result.widthPx}x${result.heightPx}_$stamp"
                    ExamImageToolType.THUMB_RESIZER -> "${cfg.thumbSide.fileTag}_${result.widthPx}x${result.heightPx}_$stamp"
                    ExamImageToolType.PASSPORT_PHOTO_MAKER -> "PassportPhoto_${result.widthPx}x${result.heightPx}_$stamp"
                }
                val outFile = withContext(Dispatchers.IO) {
                    val file = container.fileManager.createUniqueFile(container.fileManager.documentsDir, baseName, "jpg")
                    FileOutputStream(file).use { it.write(result.jpegBytes) }
                    file
                }
                val doc = container.repository.registerLocalFile(
                    file = outFile,
                    displayName = outFile.name,
                    mimeType = "image/jpeg",
                    pageCount = 1
                )
                outFile to doc
            }.onSuccess { (file, doc) ->
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        savedImageFile = file,
                        savedImageDoc = doc,
                        statusMessage = "Saved ${doc.name} (${String.format(Locale.US, "%.1f KB", result.sizeKb)}) locally."
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        errorMessage = err.localizedMessage ?: "Failed to save image."
                    )
                }
            }
        }
    }

    fun exportProcessedJpgToSaf(targetUri: Uri) {
        val result = _uiState.value.processedResult ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, errorMessage = null) }
            runCatching {
                withContext(Dispatchers.IO) {
                    val tempFile = container.fileManager.createUniqueFile(container.fileManager.tempDir, "export_exam_img", "jpg")
                    FileOutputStream(tempFile).use { it.write(result.jpegBytes) }
                    container.fileManager.exportFileToUri(tempFile, targetUri)
                    tempFile.delete()
                }
            }.onSuccess {
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        statusMessage = "Exported JPG (${String.format(Locale.US, "%.1f KB", result.sizeKb)}) to chosen location."
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        errorMessage = err.localizedMessage ?: "Export failed."
                    )
                }
            }
        }
    }

    fun generatePrintablePassportSheetPdf() {
        val result = _uiState.value.processedResult ?: return
        val layout = _uiState.value.selectedSheetLayout
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, errorMessage = null, statusMessage = null) }
            runCatching {
                val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                val pdfFile = withContext(Dispatchers.IO) {
                    val file = container.fileManager.createUniqueFile(
                        container.fileManager.documentsDir,
                        "Passport_Sheet_${layout.columns * layout.rows}up_$stamp",
                        "pdf"
                    )
                    ExamImageProcessor.generatePassportSheetPdf(result.jpegBytes, layout, file)
                }
                container.repository.registerLocalFile(
                    file = pdfFile,
                    displayName = pdfFile.name,
                    mimeType = "application/pdf",
                    pageCount = 1
                ) to pdfFile
            }.onSuccess { (doc, pdfFile) ->
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        savedSheetPdfDoc = doc,
                        sheetExportSource = ExportSource(
                            title = "Printable Passport Sheet Ready",
                            summary = "${doc.name} • ${layout.label}",
                            baseName = pdfFile.nameWithoutExtension,
                            files = listOf(pdfFile),
                            sourceKind = ExportSourceKind.PDF,
                            defaultFormat = ExportOutputFormat.PDF,
                            savedDocumentId = doc.id,
                            pageCount = 1
                        ),
                        statusMessage = "Printable PDF sheet saved: ${doc.name}"
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        errorMessage = err.localizedMessage ?: "Could not generate printable PDF sheet."
                    )
                }
            }
        }
    }

    fun dismissSheetExport() {
        _uiState.update { it.copy(sheetExportSource = null) }
    }

    fun dismissBanner() {
        _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    fun suggestedBaseName(): String {
        val cfg = _uiState.value.config
        val res = _uiState.value.processedResult
        val dim = if (res != null) "${res.widthPx}x${res.heightPx}" else "${cfg.targetWidthPx}x${cfg.targetHeightPx}"
        return when (cfg.toolType) {
            ExamImageToolType.PHOTO_RESIZER -> "ExamPhoto_$dim"
            ExamImageToolType.SIGNATURE_RESIZER -> "Signature_$dim"
            ExamImageToolType.THUMB_RESIZER -> "${cfg.thumbSide.fileTag}_$dim"
            ExamImageToolType.PASSPORT_PHOTO_MAKER -> "PassportPhoto_$dim"
        }
    }

    private fun reprocessCurrentBitmap() {
        val src = sourceBitmap ?: return
        if (src.isRecycled) return
        val cfg = _uiState.value.config
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, errorMessage = null) }
            runCatching {
                val processed = withContext(Dispatchers.Default) {
                    ExamImageProcessor.processImage(src, cfg)
                }
                val previewFile = withContext(Dispatchers.IO) {
                    val f = File(
                        container.fileManager.tempDir,
                        "exam_live_${cfg.toolType.name.lowercase()}_${System.currentTimeMillis()}.jpg"
                    )
                    FileOutputStream(f).use { it.write(processed.jpegBytes) }
                    f
                }
                processed to previewFile
            }.onSuccess { (processed, previewFile) ->
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        processedResult = processed,
                        processedPreviewFile = previewFile
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        errorMessage = err.localizedMessage ?: "Processing failed."
                    )
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        sourceBitmap?.takeIf { !it.isRecycled }?.recycle()
        sourceBitmap = null
    }

    class Factory(
        private val container: SfEditorContainer,
        private val initialTool: ExamImageToolType
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ExamImageStudioViewModel(container, initialTool) as T
        }
    }
}
