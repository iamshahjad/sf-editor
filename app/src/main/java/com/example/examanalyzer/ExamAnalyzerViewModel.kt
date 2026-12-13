package com.example.examanalyzer

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.SfEditorContainer
import com.example.core.storage.ExportOutputFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

enum class QuestionFilter(val label: String) {
    ALL("All"),
    WRONG("Wrong"),
    CORRECT("Correct"),
    UNATTEMPTED("Unattempted"),
    BONUS("Bonus"),
    NO_KEY("No Key")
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
                val lowerName = displayName.lowercase(Locale.US)
                val mimeType = container.appContext.contentResolver.getType(uri)?.lowercase(Locale.US).orEmpty()

                val extracted = when {
                    lowerName.endsWith(".pdf") || mimeType == "application/pdf" -> {
                        val imported = container.fileManager.importUriToDocuments(uri, "pdf")
                        ExamDocumentExtractor.extractPdfWithHighlights(imported.file, detectGreenHighlights = true)
                    }
                    lowerName.endsWith(".jpg") || lowerName.endsWith(".jpeg") ||
                        lowerName.endsWith(".png") || lowerName.endsWith(".webp") ||
                        mimeType.startsWith("image/") -> {
                        val bmp = container.fileManager.decodeSampledBitmapFromUri(uri, 2000)
                            ?: throw IllegalStateException("Could not decode response sheet image.")
                        try {
                            ExamDocumentExtractor.extractImageWithHighlights(bmp, detectGreenHighlights = true)
                        } finally {
                            if (!bmp.isRecycled) bmp.recycle()
                        }
                    }
                    else -> {
                        val raw = withContext(Dispatchers.IO) {
                            container.appContext.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                                ?: throw IllegalStateException("Could not read selected file.")
                        }
                        ExtractedDocumentResult(text = raw)
                    }
                }
                applyParsedResponseText(
                    rawText = extracted.text,
                    sourceLabel = displayName,
                    greenCorrectAnswers = extracted.greenCorrectAnswers
                )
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
                val bmp = container.fileManager.decodeSampledBitmapFromUri(uri, 2000)
                    ?: throw IllegalStateException("Could not load selected photo.")
                val extracted = try {
                    ExamDocumentExtractor.extractImageWithHighlights(bmp, detectGreenHighlights = true)
                } finally {
                    if (!bmp.isRecycled) bmp.recycle()
                }
                applyParsedResponseText(
                    rawText = extracted.text,
                    sourceLabel = displayName,
                    greenCorrectAnswers = extracted.greenCorrectAnswers
                )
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
                val lowerName = displayName.lowercase(Locale.US)
                val mimeType = container.appContext.contentResolver.getType(uri)?.lowercase(Locale.US).orEmpty()

                val rawText = when {
                    lowerName.endsWith(".pdf") || mimeType == "application/pdf" -> {
                        val imported = container.fileManager.importUriToDocuments(uri, "pdf")
                        ExamDocumentExtractor.extractPdfWithHighlights(imported.file, detectGreenHighlights = false).text
                    }
                    lowerName.endsWith(".jpg") || lowerName.endsWith(".jpeg") ||
                        lowerName.endsWith(".png") || lowerName.endsWith(".webp") ||
                        mimeType.startsWith("image/") -> {
                        val bmp = container.fileManager.decodeSampledBitmapFromUri(uri, 2000)
                            ?: throw IllegalStateException("Could not decode answer key image.")
                        try {
                            ExamDocumentExtractor.extractImageWithHighlights(bmp, detectGreenHighlights = false).text
                        } finally {
                            if (!bmp.isRecycled) bmp.recycle()
                        }
                    }
                    else -> {
                        withContext(Dispatchers.IO) {
                            container.appContext.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                                ?: throw IllegalStateException("Unable to read answer key file.")
                        }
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

    private suspend fun applyParsedResponseText(
        rawText: String,
        sourceLabel: String,
        greenCorrectAnswers: Map<Int, String> = emptyMap()
    ) {
        val result = withContext(Dispatchers.Default) {
            val base = ExamResponseParser.parseResponseSheetFull(rawText)
            val mergedQuestions = ExamResponseParser.applyGreenDetectedAnswers(base.questions, greenCorrectAnswers)
            base.copy(questions = mergedQuestions)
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
        val greenUsedCount = greenCorrectAnswers.count { (qNum, _) ->
            parsed.any { it.number == qNum && it.outcome != QuestionOutcome.KEY_MISSING }
        }
        val greenNote = if (greenUsedCount > 0) " • Auto-detected $greenUsedCount green-highlighted keys" else ""
        val presetNote = result.recommendedPreset?.let { " • Auto-selected ${it.label}" }.orEmpty()
        val statusMsg = if (missingKeyCount > 0) {
            "Parsed ${parsed.size} questions ($missingKeyCount No Key)$greenNote$presetNote"
        } else {
            "Analyzed ${parsed.size} questions offline from $sourceLabel$greenNote$presetNote"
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

    fun exportScorecardToDevice(format: ExportOutputFormat) {
        val state = _uiState.value
        val scorecard = state.scorecard ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, errorMessage = null) }
            try {
                val baseName = buildExportBaseName(state)
                val localDest = container.fileManager.createUniqueFile(
                    container.fileManager.documentsDir,
                    baseName,
                    format.extension
                )
                val pages = when (format) {
                    ExportOutputFormat.PDF -> ExamScorecardPdfExporter.exportScorecardPdf(scorecard, state.questions, localDest)
                    ExportOutputFormat.PNG -> {
                        ExamScorecardPdfExporter.exportScorecardPng(scorecard, state.questions, localDest)
                        1
                    }
                    ExportOutputFormat.JPEG -> {
                        ExamScorecardPdfExporter.exportScorecardJpeg(scorecard, state.questions, localDest)
                        1
                    }
                }
                val deviceSaved = container.fileManager.saveFileToDeviceDownloads(
                    sourceFile = localDest,
                    desiredDisplayName = localDest.name,
                    mimeType = format.mimeType
                )
                val savedDoc = container.repository.registerLocalFile(
                    file = localDest,
                    displayName = localDest.name,
                    mimeType = format.mimeType,
                    pageCount = pages
                )
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        statusMessage = "Saved ${deviceSaved.displayName} (${format.shortLabel}) to Downloads/SF PDF Tools",
                        lastExportedPdfDocId = if (format == ExportOutputFormat.PDF) savedDoc.id else it.lastExportedPdfDocId
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        errorMessage = e.localizedMessage ?: "Failed to save scorecard (${format.shortLabel})."
                    )
                }
            }
        }
    }

    fun exportScorecardForShare(format: ExportOutputFormat, onReady: (File, String) -> Unit) {
        val state = _uiState.value
        val scorecard = state.scorecard ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, errorMessage = null) }
            try {
                val shareDir = File(container.fileManager.tempDir, "scorecard_share").apply { mkdirs() }
                val baseName = buildExportBaseName(state)
                val file = container.fileManager.createUniqueFile(shareDir, baseName, format.extension)
                when (format) {
                    ExportOutputFormat.PDF -> ExamScorecardPdfExporter.exportScorecardPdf(scorecard, state.questions, file)
                    ExportOutputFormat.PNG -> ExamScorecardPdfExporter.exportScorecardPng(scorecard, state.questions, file)
                    ExportOutputFormat.JPEG -> ExamScorecardPdfExporter.exportScorecardJpeg(scorecard, state.questions, file)
                }
                _uiState.update { it.copy(isProcessing = false) }
                onReady(file, format.mimeType)
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isProcessing = false, errorMessage = e.localizedMessage ?: "Failed to prepare scorecard for sharing.")
                }
            }
        }
    }

    fun exportScorecardPdfToSaf(destUri: Uri) {
        val state = _uiState.value
        val scorecard = state.scorecard ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, errorMessage = null) }
            try {
                val baseName = buildExportBaseName(state)
                val localDest = container.fileManager.createUniqueFile(container.fileManager.documentsDir, baseName, "pdf")
                val pages = ExamScorecardPdfExporter.exportScorecardPdf(scorecard, state.questions, localDest)
                withContext(Dispatchers.IO) {
                    container.appContext.contentResolver.openOutputStream(destUri)?.use { out ->
                        localDest.inputStream().use { input -> input.copyTo(out) }
                    } ?: throw IllegalStateException("Could not write PDF to chosen location.")
                }
                val savedDoc = container.repository.registerLocalFile(
                    file = localDest,
                    displayName = localDest.name,
                    mimeType = "application/pdf",
                    pageCount = pages
                )
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        statusMessage = "Downloaded Scorecard PDF to device & saved in SF PDF Tools",
                        lastExportedPdfDocId = savedDoc.id
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isProcessing = false, errorMessage = e.localizedMessage ?: "Failed to download scorecard PDF.")
                }
            }
        }
    }

    fun exportScorecardPngToSaf(destUri: Uri) {
        val state = _uiState.value
        val scorecard = state.scorecard ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, errorMessage = null) }
            try {
                val baseName = buildExportBaseName(state)
                val localDest = container.fileManager.createUniqueFile(container.fileManager.documentsDir, baseName, "png")
                ExamScorecardPdfExporter.exportScorecardPng(scorecard, state.questions, localDest)
                withContext(Dispatchers.IO) {
                    container.appContext.contentResolver.openOutputStream(destUri)?.use { out ->
                        localDest.inputStream().use { input -> input.copyTo(out) }
                    } ?: throw IllegalStateException("Could not write PNG image to chosen location.")
                }
                container.repository.registerLocalFile(
                    file = localDest,
                    displayName = localDest.name,
                    mimeType = "image/png",
                    pageCount = 1
                )
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        statusMessage = "Saved Scorecard PNG image to device & SF PDF Tools"
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isProcessing = false, errorMessage = e.localizedMessage ?: "Failed to save scorecard PNG.")
                }
            }
        }
    }

    fun suggestedExportFileName(extension: String): String {
        val cleanBase = buildExportBaseName(_uiState.value)
            .replace(Regex("[^A-Za-z0-9_\\-]"), "_")
            .replace(Regex("_+"), "_")
            .trim('_')
            .ifBlank { "Exam_Scorecard" }
        return "$cleanBase.$extension"
    }

    fun buildScorecardShareSummary(): String {
        val card = _uiState.value.scorecard ?: return ""
        val details = card.candidateDetails
        return buildString {
            appendLine("📊 ${card.examTitle}")
            if (details.conductingBoard.isNotBlank()) appendLine("Board: ${details.conductingBoard}")
            if (details.candidateName.isNotBlank()) appendLine("Candidate: ${details.candidateName}")
            if (details.rollNumber.isNotBlank()) appendLine("Roll No.: ${details.rollNumber}")
            if (details.subjectPaperBatch.isNotBlank()) appendLine("Subject/Shift: ${details.subjectPaperBatch}")
            appendLine()
            appendLine("🏆 Net Score: ${formatMarksCompact(card.netScore)} / ${formatMarksCompact(card.maxPossibleScore)} (${String.format(Locale.US, "%.1f%%", card.percentage)})")
            appendLine("🎯 Accuracy: ${String.format(Locale.US, "%.1f%%", card.accuracyPercent)}")
            appendLine("✅ Correct: ${card.correct} | ❌ Wrong: ${card.wrong} | ⚪ Unattempted: ${card.unattempted}")
            if (card.bonus > 0 || card.keyMissing > 0) {
                appendLine("⭐ Bonus/Drop: ${card.bonus} | ❓ No Key: ${card.keyMissing}")
            }
            appendLine("Marking: ${card.markingScheme.preset.label} (+${formatMarksCompact(card.positiveTotal)} / -${formatMarksCompact(card.negativeDeduction)})")
            if (card.sections.size > 1) {
                appendLine()
                appendLine("Section-Wise Summary:")
                card.sections.forEach { sec ->
                    appendLine("• ${sec.sectionName}: ${formatMarksCompact(sec.netScore)}/${formatMarksCompact(sec.maxScore)} (C:${sec.correct}, W:${sec.wrong}, U:${sec.unattempted})")
                }
            }
            appendLine()
            append("Generated 100% offline with SF PDF Tools")
        }
    }

    fun showStatusMessage(message: String) {
        _uiState.update { it.copy(statusMessage = message, errorMessage = null) }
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
