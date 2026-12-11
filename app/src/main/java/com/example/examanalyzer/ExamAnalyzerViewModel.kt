package com.example.examanalyzer

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.SfEditorContainer
import com.example.ocr.OcrEngine
import com.example.ocr.OcrLanguage
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class QuestionFilter(val label: String) {
    ALL("All"),
    WRONG("Wrong"),
    CORRECT("Correct"),
    UNATTEMPTED("Unattempted"),
    BONUS("Bonus")
}

data class ExamAnalyzerUiState(
    val examTitle: String = "",
    val candidateDetails: CandidateExamDetails = CandidateExamDetails(),
    val sourceFileName: String? = null,
    val answerKeySourceName: String? = null,
    val questions: List<ExamQuestionItem> = emptyList(),
    val markingScheme: MarkingScheme = MarkingScheme(),
    val scorecard: ExamScorecard? = null,
    val activeFilter: QuestionFilter = QuestionFilter.ALL,
    val isProcessing: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val lastExportedPdfDocId: Long? = null
)

class ExamAnalyzerViewModel(private val container: SfEditorContainer) : ViewModel() {

    private val _uiState = MutableStateFlow(ExamAnalyzerUiState())
    val uiState: StateFlow<ExamAnalyzerUiState> = _uiState.asStateFlow()

    fun clearBanners() {
        _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    fun setFilter(filter: QuestionFilter) {
        _uiState.update { it.copy(activeFilter = filter) }
    }

    fun updateExamTitle(title: String) {
        _uiState.update { state ->
            val updatedDetails = state.candidateDetails.copy(examName = title)
            recalculate(state.copy(examTitle = title, candidateDetails = updatedDetails))
        }
    }

    fun updateCandidateDetails(details: CandidateExamDetails) {
        _uiState.update { state ->
            val resolvedTitle = details.examName.ifBlank { state.examTitle }
            recalculate(
                state.copy(
                    candidateDetails = details,
                    examTitle = resolvedTitle,
                    statusMessage = "Updated candidate & exam details"
                )
            )
        }
    }

    fun selectMarkingPreset(preset: MarkingPreset) {
        val scheme = if (preset == MarkingPreset.CUSTOM) {
            _uiState.value.markingScheme.copy(preset = MarkingPreset.CUSTOM)
        } else {
            MarkingScheme(preset, preset.positiveMarks, preset.negativeMarks)
        }
        _uiState.update { recalculate(it.copy(markingScheme = scheme)) }
    }

    fun updateCustomMarks(positive: Double, negative: Double) {
        val scheme = MarkingScheme(
            preset = MarkingPreset.CUSTOM,
            positiveMarks = positive.coerceIn(0.0, 100.0),
            negativeMarks = negative.coerceIn(0.0, 100.0)
        )
        _uiState.update { recalculate(it.copy(markingScheme = scheme)) }
    }

    fun importResponseSheetFromUri(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, errorMessage = null, statusMessage = null) }
            try {
                val displayName = container.fileManager.queryDisplayName(uri) ?: "ResponseSheet"
                val lowerName = displayName.lowercase()
                val rawText = when {
                    lowerName.endsWith(".pdf") -> {
                        val imported = container.fileManager.importUriToDocuments(uri, "pdf")
                        extractTextFromPdfWithOcrFallback(imported.file)
                    }
                    lowerName.endsWith(".jpg") || lowerName.endsWith(".jpeg") || lowerName.endsWith(".png") || lowerName.endsWith(".webp") -> {
                        val bmp = container.fileManager.decodeSampledBitmapFromUri(uri, 1800)
                            ?: throw IllegalStateException("Could not decode response sheet image.")
                        try {
                            OcrEngine.recognizeBitmap(bmp, OcrLanguage.ENGLISH_LATIN).fullText
                        } finally {
                            bmp.recycle()
                        }
                    }
                    else -> {
                        withContext(Dispatchers.IO) {
                            container.appContext.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                                ?: throw IllegalStateException("Could not read selected file.")
                        }
                    }
                }
                applyParsedResponseText(rawText, displayName)
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        errorMessage = e.localizedMessage ?: "Failed to read response sheet."
                    )
                }
            }
        }
    }

    fun importResponseSheetFromImageUri(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, errorMessage = null, statusMessage = null) }
            try {
                val displayName = container.fileManager.queryDisplayName(uri) ?: "Scanned_Sheet_Photo"
                val bmp = container.fileManager.decodeSampledBitmapFromUri(uri, 1800)
                    ?: throw IllegalStateException("Could not load selected photo.")
                val ocrText = try {
                    OcrEngine.recognizeBitmap(bmp, OcrLanguage.ENGLISH_LATIN).fullText
                } finally {
                    bmp.recycle()
                }
                applyParsedResponseText(ocrText, displayName)
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        errorMessage = e.localizedMessage ?: "Offline OCR image analysis failed."
                    )
                }
            }
        }
    }

    fun analyzePastedResponseText(rawText: String, title: String = "Pasted Response Sheet") {
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, errorMessage = null, statusMessage = null) }
            applyParsedResponseText(rawText, title)
        }
    }

    fun importAnswerKeyFromUri(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, errorMessage = null) }
            try {
                val displayName = container.fileManager.queryDisplayName(uri) ?: "AnswerKey"
                val rawText = if (displayName.endsWith(".pdf", ignoreCase = true)) {
                    val imported = container.fileManager.importUriToDocuments(uri, "pdf")
                    extractTextFromPdfWithOcrFallback(imported.file)
                } else {
                    withContext(Dispatchers.IO) {
                        container.appContext.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                            ?: throw IllegalStateException("Unable to read answer key file.")
                    }
                }
                applyAnswerKeyTextInternal(rawText, displayName)
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isProcessing = false, errorMessage = e.localizedMessage ?: "Failed to import answer key.")
                }
            }
        }
    }

    fun applyPastedAnswerKey(rawKeyText: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, errorMessage = null) }
            applyAnswerKeyTextInternal(rawKeyText, "Manual Answer Key")
        }
    }

    private suspend fun applyAnswerKeyTextInternal(rawKeyText: String, sourceLabel: String) {
        val (keyMap, keyMeta, keyPreset) = withContext(Dispatchers.Default) {
            val map = ExamResponseParser.parseAnswerKeyText(rawKeyText)
            val meta = ExamResponseParser.extractMetadata(rawKeyText)
            val preset = ExamResponseParser.detectRecommendedPreset(rawKeyText, meta)
            Triple(map, meta, preset)
        }
        if (keyMap.isEmpty()) {
            _uiState.update {
                it.copy(
                    isProcessing = false,
                    errorMessage = "No answer key pairs recognized. Use formats like \"1: Option 2\", \"Q2 - B\", or \"3: Option 1, Option 2\"."
                )
            }
            return
        }
        _uiState.update { state ->
            val mergedDetails = state.candidateDetails.mergeMissingFrom(keyMeta)
            val updatedScheme = if (state.questions.isEmpty() && keyPreset != null) {
                MarkingScheme(keyPreset, keyPreset.positiveMarks, keyPreset.negativeMarks)
            } else {
                state.markingScheme
            }
            val baseQuestions = if (state.questions.isEmpty()) {
                keyMap.entries.mapIndexed { idx, (k, v) ->
                    ExamQuestionItem(
                        number = k.toIntOrNull() ?: (idx + 1),
                        questionId = if (k.any(Char::isLetter) || k.length > 4) k else "",
                        correctOption = v
                    )
                }.sortedBy { it.number }
            } else {
                ExamResponseParser.applyAnswerKey(state.questions, keyMap)
            }
            recalculate(
                state.copy(
                    isProcessing = false,
                    candidateDetails = mergedDetails,
                    examTitle = mergedDetails.examName.ifBlank { state.examTitle },
                    markingScheme = updatedScheme,
                    answerKeySourceName = sourceLabel,
                    questions = baseQuestions,
                    statusMessage = "Applied ${keyMap.size} official answer key entries offline"
                )
            )
        }
    }

    private suspend fun applyParsedResponseText(rawText: String, sourceLabel: String) {
        val result = withContext(Dispatchers.Default) {
            ExamResponseParser.parseResponseSheetFull(rawText)
        }
        val parsed = result.questions
        if (parsed.isEmpty()) {
            _uiState.update {
                it.copy(
                    isProcessing = false,
                    sourceFileName = sourceLabel,
                    candidateDetails = result.candidateDetails.mergeMissingFrom(it.candidateDetails),
                    errorMessage = "Could not automatically detect question/option pairs in \"$sourceLabel\". You can paste formatted entries (e.g. \"Question No. 1 Selected Answer: Option 2 Correct Answer: Option 2\") or add questions manually."
                )
            }
            return
        }

        val missingKeyCount = parsed.count { it.outcome == QuestionOutcome.KEY_MISSING }
        val presetNote = result.recommendedPreset?.let { " • Auto-selected ${it.label}" }.orEmpty()
        val statusMsg = if (missingKeyCount > 0) {
            "Parsed ${parsed.size} questions ($missingKeyCount need official key)$presetNote"
        } else {
            "Analyzed ${parsed.size} questions offline from $sourceLabel$presetNote"
        }

        _uiState.update { state ->
            val mergedDetails = result.candidateDetails.mergeMissingFrom(state.candidateDetails)
            val resolvedTitle = mergedDetails.examName.ifBlank {
                state.examTitle.ifBlank { sourceLabel.substringBeforeLast('.') }
            }
            val nextScheme = result.recommendedPreset?.let { preset ->
                MarkingScheme(preset, preset.positiveMarks, preset.negativeMarks)
            } ?: state.markingScheme

            recalculate(
                state.copy(
                    isProcessing = false,
                    examTitle = resolvedTitle,
                    candidateDetails = mergedDetails,
                    markingScheme = nextScheme,
                    sourceFileName = sourceLabel,
                    questions = parsed,
                    statusMessage = statusMsg,
                    lastExportedPdfDocId = null
                )
            )
        }
    }

    private suspend fun extractTextFromPdfWithOcrFallback(pdfFile: File): String {
        val directText = withContext(Dispatchers.IO) {
            runCatching {
                PDDocument.load(pdfFile).use { doc ->
                    // sortByPosition = true preserves tabular columns & reading order in BSEB STET / L&T EduTech / TCS iON PDFs
                    val stripper = PDFTextStripper().apply {
                        sortByPosition = true
                    }
                    stripper.getText(doc).trim()
                }
            }.getOrDefault("")
        }
        return if (directText.length >= 25) {
            directText
        } else {
            val (ocrText, pages) = OcrEngine.recognizePdfPages(pdfFile, OcrLanguage.ENGLISH_LATIN, maxPages = 16)
            pages.forEach { (bmp, _) -> if (!bmp.isRecycled) bmp.recycle() }
            ocrText
        }
    }

    fun upsertQuestion(item: ExamQuestionItem) {
        _uiState.update { state ->
            val updated = state.questions
                .filterNot { it.number == item.number }
                .plus(item)
                .sortedBy { it.number }
            recalculate(state.copy(questions = updated, statusMessage = "Updated Question #${item.number}"))
        }
    }

    fun deleteQuestion(number: Int) {
        _uiState.update { state ->
            val updated = state.questions.filterNot { it.number == number }
            recalculate(state.copy(questions = updated))
        }
    }

    fun clearSession() {
        _uiState.value = ExamAnalyzerUiState()
    }

    fun exportScorecardToPdf() {
        val state = _uiState.value
        val scorecard = state.scorecard ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, errorMessage = null) }
            try {
                val baseName = buildExportBaseName(state)
                val dest = container.fileManager.createUniqueFile(container.fileManager.documentsDir, baseName, "pdf")
                val pages = ExamScorecardPdfExporter.exportScorecardPdf(scorecard, state.questions, dest)
                val savedDoc = container.repository.registerLocalFile(
                    file = dest,
                    displayName = dest.name,
                    mimeType = "application/pdf",
                    pageCount = pages
                )
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        statusMessage = "Saved scorecard PDF: ${savedDoc.name}",
                        lastExportedPdfDocId = savedDoc.id
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isProcessing = false, errorMessage = e.localizedMessage ?: "Failed to export scorecard PDF.")
                }
            }
        }
    }

    fun exportScorecardToPng() {
        val state = _uiState.value
        val scorecard = state.scorecard ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, errorMessage = null) }
            try {
                val baseName = buildExportBaseName(state)
                val dest = container.fileManager.createUniqueFile(container.fileManager.documentsDir, baseName, "png")
                ExamScorecardPdfExporter.exportScorecardPng(scorecard, state.questions, dest)
                val savedDoc = container.repository.registerLocalFile(
                    file = dest,
                    displayName = dest.name,
                    mimeType = "image/png",
                    pageCount = 1
                )
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        statusMessage = "Saved scorecard PNG: ${savedDoc.name}"
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isProcessing = false, errorMessage = e.localizedMessage ?: "Failed to export scorecard PNG.")
                }
            }
        }
    }

    fun exportScorecardForShare(asPng: Boolean, onReady: (File, String) -> Unit) {
        val state = _uiState.value
        val scorecard = state.scorecard ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, errorMessage = null) }
            try {
                val shareDir = File(container.fileManager.tempDir, "scorecard_share").apply { mkdirs() }
                val baseName = buildExportBaseName(state)
                val file: File
                val mime: String
                if (asPng) {
                    file = container.fileManager.createUniqueFile(shareDir, baseName, "png")
                    ExamScorecardPdfExporter.exportScorecardPng(scorecard, state.questions, file)
                    mime = "image/png"
                } else {
                    file = container.fileManager.createUniqueFile(shareDir, baseName, "pdf")
                    ExamScorecardPdfExporter.exportScorecardPdf(scorecard, state.questions, file)
                    mime = "application/pdf"
                }
                _uiState.update { it.copy(isProcessing = false) }
                onReady(file, mime)
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isProcessing = false, errorMessage = e.localizedMessage ?: "Failed to prepare scorecard for sharing.")
                }
            }
        }
    }

    private fun buildExportBaseName(state: ExamAnalyzerUiState): String {
        val cand = state.candidateDetails.candidateName.trim().take(24)
        val exam = (state.candidateDetails.examName.ifBlank { state.examTitle }).trim().take(28)
        return listOf(cand, exam, "Scorecard")
            .filter { it.isNotBlank() }
            .joinToString("_")
            .ifBlank { "Exam_Scorecard" }
    }

    private fun recalculate(state: ExamAnalyzerUiState): ExamAnalyzerUiState {
        val card = if (state.questions.isEmpty()) null else {
            ExamResponseParser.calculateScorecard(
                examTitle = state.candidateDetails.examName.ifBlank {
                    state.examTitle.ifBlank { state.sourceFileName ?: "Estimated Exam Scorecard" }
                },
                items = state.questions,
                scheme = state.markingScheme,
                candidateDetails = state.candidateDetails
            )
        }
        return state.copy(scorecard = card)
    }

    class Factory(private val container: SfEditorContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ExamAnalyzerViewModel(container) as T
        }
    }
}
