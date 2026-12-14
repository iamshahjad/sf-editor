package com.example.ai

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.SfEditorContainer
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File

private const val TAG = "AiDocumentViewModel"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val MAX_EXTRACT_PAGES = 60
private const val MAX_EXTRACT_CHARS = 22_000

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

enum class DocumentIntelligenceTool(
    val title: String,
    val shortTitle: String,
    val subtitle: String,
    val requiresOnlineAi: Boolean = true
) {
    ASK_PDF("Ask Your PDF", "Ask PDF", "Interactive Q&A chat over your PDF"),
    SUMMARIZE_PDF("Summarize PDF", "Summarize", "Short, medium or detailed summaries"),
    IMPORTANT_POINTS("Extract Important Points", "Key Points", "Exam-ready takeaways & bullets"),
    PDF_TO_MCQ("PDF to MCQ", "PDF to MCQ", "MCQs with answers & explanations"),
    PDF_TO_NOTES("PDF to Notes", "Study Notes", "Structured revision study notes"),
    PDF_TRANSLATION("PDF Translation", "Translate", "Context-aware English ↔ Hindi"),
    EXTRACT_TABLES("Extract Tables", "Tables/CSV", "Detect tables & export clean CSV"),
    EXTRACT_IMAGES("Extract Images", "Extract Imgs", "Save embedded PDF images to Gallery", requiresOnlineAi = false),
    AI_COMPARE_DOCS("Compare Docs with AI", "AI Compare", "Semantic diff of Document A vs B"),
    EXPLAIN_TEXT("Explain Difficult Text", "Explain", "Simple English or Hindi explanations")
}

enum class SummaryDepth(val label: String, val instruction: String) {
    SHORT("Short", "Provide a concise 5-bullet executive summary covering the core thesis and main facts."),
    MEDIUM("Medium", "Provide a clear, balanced section-wise summary with key takeaways and important figures."),
    DETAILED("Detailed", "Provide a comprehensive, in-depth section-by-section summary preserving all key arguments, definitions, dates, and conclusions.")
}

enum class AiTranslateDirection(val label: String, val instruction: String) {
    EN_TO_HI("English → हिंदी", "Translate the following document text naturally and accurately into clear Hindi (Devanagari script), preserving paragraph structure and technical meaning."),
    HI_TO_EN("हिंदी → English", "Translate the following Hindi document text naturally and accurately into clear, fluent English, preserving paragraph structure and meaning.")
}

enum class ExplainLanguage(val label: String, val instruction: String) {
    ENGLISH("Simple English", "Explain this difficult passage in very simple, beginner-friendly English with an everyday example and a short glossary of tough terms."),
    HINDI("सरल हिंदी", "Explain this difficult passage in simple, easy-to-understand Hindi (Devanagari script) with a relatable example and plain meanings of tough terms.")
}

data class AiChatMessage(
    val isUser: Boolean,
    val text: String
)

sealed interface AiUiState {
    data object Idle : AiUiState
    data object Loading : AiUiState
    data class Streaming(val text: String) : AiUiState
    data class Success(val text: String) : AiUiState
    data class Error(val message: String) : AiUiState
}

data class AiAssistantScreenState(
    val activeTool: DocumentIntelligenceTool = DocumentIntelligenceTool.ASK_PDF,
    val documentTitle: String = "",
    val selectedPdfFile: File? = null,
    val extractedSourceText: String = "",
    val secondDocTitle: String = "",
    val secondSourceText: String = "",
    val summaryDepth: SummaryDepth = SummaryDepth.MEDIUM,
    val mcqCount: Int = 10,
    val translateDirection: AiTranslateDirection = AiTranslateDirection.EN_TO_HI,
    val explainLanguage: ExplainLanguage = ExplainLanguage.ENGLISH,
    val aiState: AiUiState = AiUiState.Idle,
    val chatMessages: List<AiChatMessage> = emptyList(),
    val isExtractingText: Boolean = false,
    val extractedImages: List<ExtractedPdfImage> = emptyList(),
    val isExtractingImages: Boolean = false,
    val imageExtractionNotice: String? = null
)

class AiDocumentViewModel(private val container: SfEditorContainer) : ViewModel() {

    private val _state = MutableStateFlow(AiAssistantScreenState())
    val state: StateFlow<AiAssistantScreenState> = _state.asStateFlow()

    private val chatHistory = mutableListOf<Content>()

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content {
                text(
                    "You are an accurate, student- and professional-friendly Document Intelligence assistant inside SF PDF Tools. " +
                        "Base your answers strictly on the document text explicitly shared by the user. " +
                        "Format cleanly with clear headings and bullet points. Never fabricate facts missing from the text."
                )
            }
        )

    private val primaryModel by lazy {
        createModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        createModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    fun selectTool(tool: DocumentIntelligenceTool) {
        _state.update {
            it.copy(
                activeTool = tool,
                aiState = if (it.aiState is AiUiState.Error) AiUiState.Idle else it.aiState
            )
        }
    }

    fun setSummaryDepth(depth: SummaryDepth) {
        _state.update { it.copy(summaryDepth = depth) }
    }

    fun setMcqCount(count: Int) {
        _state.update { it.copy(mcqCount = count.coerceIn(5, 30)) }
    }

    fun setTranslateDirection(direction: AiTranslateDirection) {
        _state.update { it.copy(translateDirection = direction) }
    }

    fun setExplainLanguage(language: ExplainLanguage) {
        _state.update { it.copy(explainLanguage = language) }
    }

    fun updateSourceText(manualText: String) {
        _state.update { it.copy(extractedSourceText = manualText) }
    }

    fun updateSecondSourceText(manualText: String) {
        _state.update { it.copy(secondSourceText = manualText) }
    }

    private fun isDeviceOnline(): Boolean {
        return runCatching {
            val cm = container.appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return true
            val active = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(active) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }.getOrDefault(true)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; failing over to flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model transient failure; failing over to flash-lite", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    fun loadDocumentText(documentId: Long, isSecondDoc: Boolean = false) {
        viewModelScope.launch {
            _state.update { it.copy(isExtractingText = true, aiState = AiUiState.Idle) }
            val entity = container.repository.getDocumentById(documentId)
            if (entity == null) {
                _state.update { it.copy(isExtractingText = false) }
                return@launch
            }
            val file = File(entity.filePath)
            loadLocalFileInternal(file = file, displayName = entity.name, isSecondDoc = isSecondDoc)
        }
    }

    fun loadPdfFile(file: File, displayName: String = file.name, isSecondDoc: Boolean = false) {
        viewModelScope.launch {
            _state.update { it.copy(isExtractingText = true, aiState = AiUiState.Idle) }
            loadLocalFileInternal(file = file, displayName = displayName, isSecondDoc = isSecondDoc)
        }
    }

    private suspend fun loadLocalFileInternal(file: File, displayName: String, isSecondDoc: Boolean) {
        val text = withContext(Dispatchers.IO) {
            if (!file.exists()) return@withContext ""
            when {
                displayName.endsWith(".txt", true) || displayName.endsWith(".csv", true) -> {
                    runCatching { file.readText().take(MAX_EXTRACT_CHARS) }.getOrDefault("")
                }
                displayName.endsWith(".pdf", true) -> extractPdfTextBounded(file)
                else -> ""
            }
        }
        if (isSecondDoc) {
            _state.update {
                it.copy(
                    secondDocTitle = displayName,
                    secondSourceText = text,
                    isExtractingText = false
                )
            }
        } else {
            chatHistory.clear()
            _state.update {
                it.copy(
                    documentTitle = displayName,
                    selectedPdfFile = if (displayName.endsWith(".pdf", true)) file else null,
                    extractedSourceText = text,
                    isExtractingText = false,
                    chatMessages = emptyList(),
                    extractedImages = emptyList(),
                    imageExtractionNotice = null
                )
            }
        }
    }

    private fun extractPdfTextBounded(file: File): String = runCatching {
        PDDocument.load(file).use { doc ->
            val pagesToRead = doc.numberOfPages.coerceAtMost(MAX_EXTRACT_PAGES)
            val stripper = PDFTextStripper().apply {
                sortByPosition = true
                startPage = 1
                endPage = pagesToRead
            }
            stripper.getText(doc).trim().take(MAX_EXTRACT_CHARS)
        }
    }.getOrDefault("")

    fun extractImagesFromSelectedPdf(overrideFile: File? = null) {
        val target = overrideFile ?: _state.value.selectedPdfFile
        if (target == null || !target.exists()) {
            _state.update {
                it.copy(imageExtractionNotice = "Please pick a PDF file first to extract embedded images.")
            }
            return
        }
        viewModelScope.launch {
            _state.update {
                it.copy(
                    selectedPdfFile = target,
                    documentTitle = target.name,
                    isExtractingImages = true,
                    imageExtractionNotice = null
                )
            }
            runCatching {
                PdfImageExtractorEngine.extractImages(target, container.fileManager.tempDir)
            }.onSuccess { images ->
                _state.update {
                    it.copy(
                        isExtractingImages = false,
                        extractedImages = images,
                        imageExtractionNotice = if (images.isEmpty()) {
                            "No embedded raster images found in ${target.name} (vector-only or text-only PDF)."
                        } else {
                            "Extracted ${images.size} image(s) offline from ${target.name}."
                        }
                    )
                }
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        isExtractingImages = false,
                        imageExtractionNotice = err.localizedMessage ?: "Failed to extract images from PDF."
                    )
                }
            }
        }
    }

    fun runActiveTool() {
        val current = _state.value
        if (current.activeTool == DocumentIntelligenceTool.EXTRACT_IMAGES) {
            extractImagesFromSelectedPdf()
            return
        }
        if (!isDeviceOnline()) {
            _state.update {
                it.copy(
                    aiState = AiUiState.Error(
                        "No internet connection detected. Connect to the internet to run optional AI tools — " +
                            "all core PDF, Scanner, Extract Images, and Student tools work 100% offline."
                    )
                )
            }
            return
        }

        val docA = current.extractedSourceText.trim()
        val docB = current.secondSourceText.trim()

        val prompt = when (current.activeTool) {
            DocumentIntelligenceTool.SUMMARIZE_PDF -> {
                if (docA.isEmpty()) return emitMissingTextError()
                "${current.summaryDepth.instruction}\n\n--- DOCUMENT (${current.documentTitle.ifBlank { "Selected Text" }}) ---\n${docA.take(18_000)}"
            }
            DocumentIntelligenceTool.IMPORTANT_POINTS -> {
                if (docA.isEmpty()) return emitMissingTextError()
                "Extract the most important points, key takeaways, definitions, formulas, dates, names, and exam-ready facts as clean categorized bullet points.\n\n" +
                    "--- DOCUMENT ---\n${docA.take(18_000)}"
            }
            DocumentIntelligenceTool.PDF_TO_MCQ -> {
                if (docA.isEmpty()) return emitMissingTextError()
                "Generate exactly ${current.mcqCount} high-quality Multiple Choice Questions (MCQs) strictly based on the document below.\n" +
                    "Format each question cleanly as:\n" +
                    "Q1. [Question]\nA) ...\nB) ...\nC) ...\nD) ...\nCorrect Answer: [Letter]\nExplanation: [1-2 concise sentences]\n\n" +
                    "--- STUDY MATERIAL ---\n${docA.take(18_000)}"
            }
            DocumentIntelligenceTool.PDF_TO_NOTES -> {
                if (docA.isEmpty()) return emitMissingTextError()
                "Convert the document below into structured, easy-to-revise Study Notes with clear topic headings, sub-bullets, key terms highlighted, and a quick-revision recap at the end.\n\n" +
                    "--- DOCUMENT ---\n${docA.take(18_000)}"
            }
            DocumentIntelligenceTool.PDF_TRANSLATION -> {
                if (docA.isEmpty()) return emitMissingTextError()
                "${current.translateDirection.instruction}\n\n--- SOURCE TEXT ---\n${docA.take(16_000)}"
            }
            DocumentIntelligenceTool.EXTRACT_TABLES -> {
                if (docA.isEmpty()) return emitMissingTextError()
                "Detect all tabular data, rows, schedules, marksheets, or key-value tables in the document below.\n" +
                    "1. First display a clean readable table preview.\n" +
                    "2. Then output the exact CSV data wrapped inside ```csv and ``` fences (valid RFC-4180 comma-separated values with a header row) so the user can export it directly as a .csv file.\n\n" +
                    "--- DOCUMENT ---\n${docA.take(18_000)}"
            }
            DocumentIntelligenceTool.AI_COMPARE_DOCS -> {
                if (docA.isEmpty() || docB.isEmpty()) {
                    _state.update {
                        it.copy(aiState = AiUiState.Error("Please load or paste both Document A and Document B to compare with AI."))
                    }
                    return
                }
                "Compare Document A and Document B semantically. Provide:\n" +
                    "1. High-Level Summary of Changes\n" +
                    "2. Added Information (in Document B)\n" +
                    "3. Removed Information (from Document A)\n" +
                    "4. Modified Clauses / Numbers / Meaning\n\n" +
                    "--- DOCUMENT A (${current.documentTitle.ifBlank { "Doc A" }}) ---\n${docA.take(9_500)}\n\n" +
                    "--- DOCUMENT B (${current.secondDocTitle.ifBlank { "Doc B" }}) ---\n${docB.take(9_500)}"
            }
            DocumentIntelligenceTool.EXPLAIN_TEXT -> {
                if (docA.isEmpty()) return emitMissingTextError()
                "${current.explainLanguage.instruction}\n\n--- DIFFICULT TEXT ---\n${docA.take(12_000)}"
            }
            DocumentIntelligenceTool.ASK_PDF -> {
                if (docA.isEmpty()) return emitMissingTextError()
                "Give a brief 3-line overview of this document and suggest 3 helpful questions the user can ask about it.\n\n--- DOCUMENT ---\n${docA.take(16_000)}"
            }
            DocumentIntelligenceTool.EXTRACT_IMAGES -> return
        }

        streamPrompt(prompt)
    }

    private fun emitMissingTextError() {
        _state.update {
            it.copy(aiState = AiUiState.Error("Select a PDF/TXT document or paste text above first."))
        }
    }

    private fun streamPrompt(prompt: String) {
        viewModelScope.launch {
            try {
                val fullText = runWithFallback { model ->
                    _state.update { it.copy(aiState = AiUiState.Loading) }
                    val buffer = StringBuilder()
                    model.generateContentStream(prompt).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            buffer.append(delta)
                            _state.update { it.copy(aiState = AiUiState.Streaming(buffer.toString())) }
                        }
                    }
                    buffer.toString()
                }
                if (fullText.isNotBlank()) {
                    _state.update { it.copy(aiState = AiUiState.Success(fullText)) }
                } else {
                    _state.update { it.copy(aiState = AiUiState.Error("AI returned an empty response.")) }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI action timed out", e)
                _state.update { it.copy(aiState = AiUiState.Error("Request timed out. Check your connection and try again.")) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI action failed", e)
                _state.update { it.copy(aiState = AiUiState.Error(e.localizedMessage ?: "Online AI request failed.")) }
            }
        }
    }

    fun askQuestion(question: String) {
        val q = question.trim()
        val docText = _state.value.extractedSourceText.trim()
        if (q.isEmpty()) return
        if (!isDeviceOnline()) {
            _state.update {
                it.copy(
                    aiState = AiUiState.Error(
                        "No internet connection detected. Connect to the internet to chat with your PDF."
                    )
                )
            }
            return
        }
        if (docText.isEmpty()) {
            emitMissingTextError()
            return
        }
        viewModelScope.launch {
            _state.update {
                it.copy(
                    chatMessages = it.chatMessages + AiChatMessage(isUser = true, text = q),
                    aiState = AiUiState.Loading
                )
            }
            val contextualMessage = if (chatHistory.isEmpty()) {
                "Document context (${_state.value.documentTitle.ifBlank { "PDF" }}):\n${docText.take(15_000)}\n\nQuestion: $q"
            } else {
                q
            }
            try {
                val reply = runWithFallback { model ->
                    val chat = model.startChat(history = chatHistory.toList())
                    val buffer = StringBuilder()
                    chat.sendMessageStream(contextualMessage).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            buffer.append(delta)
                            _state.update { it.copy(aiState = AiUiState.Streaming(buffer.toString())) }
                        }
                    }
                    buffer.toString()
                }
                if (reply.isNotBlank()) {
                    chatHistory.add(content("user") { text(contextualMessage) })
                    chatHistory.add(content("model") { text(reply) })
                    _state.update {
                        it.copy(
                            chatMessages = it.chatMessages + AiChatMessage(isUser = false, text = reply),
                            aiState = AiUiState.Success(reply)
                        )
                    }
                } else {
                    _state.update { it.copy(aiState = AiUiState.Error("AI returned an empty answer.")) }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI Q&A timed out", e)
                _state.update { it.copy(aiState = AiUiState.Error("Answer timed out. Please try again.")) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI Q&A failed", e)
                _state.update { it.copy(aiState = AiUiState.Error(e.localizedMessage ?: "Failed to answer question.")) }
            }
        }
    }

    /**
     * Parses CSV block from Extract Tables AI output (or falls back to converting pipe/tab rows to CSV).
     */
    fun extractCsvFromResult(rawOutput: String): String {
        val fenced = Regex("```(?:csv)?\\s*\\n([\\s\\S]*?)```", RegexOption.IGNORE_CASE)
            .find(rawOutput)
            ?.groupValues
            ?.getOrNull(1)
            ?.trim()
        if (!fenced.isNullOrBlank()) return fenced

        val lines = rawOutput.lines().map { it.trim() }.filter { it.isNotBlank() }
        val csvLines = lines.mapNotNull { line ->
            when {
                line.startsWith("|") && line.endsWith("|") -> {
                    val cells = line.trim('|').split("|").map { it.trim() }
                    if (cells.all { it.matches(Regex("^[-: ]+$")) }) null
                    else cells.joinToString(",") { cell ->
                        if (cell.contains(',') || cell.contains('"')) "\"${cell.replace("\"", "\"\"")}\"" else cell
                    }
                }
                line.contains(",") -> line
                else -> null
            }
        }
        return if (csvLines.isNotEmpty()) csvLines.joinToString("\n") else rawOutput
    }

    class Factory(private val container: SfEditorContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AiDocumentViewModel(container) as T
        }
    }
}
