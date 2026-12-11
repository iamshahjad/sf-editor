package com.example.ai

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

enum class AiDocumentAction(val label: String, val instruction: String) {
    SUMMARIZE("Summarize", "Provide a clear, structured executive summary of this document with key takeaways."),
    NOTES("Auto Notes", "Generate clean, organized study/meeting notes with bullet points and section headings."),
    EXTRACT_KEY_INFO("Extract Info", "Extract all important dates, names, monetary amounts, deadlines, contact details, and action items."),
    EXPLAIN("Explain Text", "Explain the main ideas and any technical or legal jargon in simple, plain language."),
    TRANSLATE_HINDI("Translate -> Hindi", "Translate this document text accurately into natural Hindi (Devanagari script)."),
    TRANSLATE_ENGLISH("Translate -> English", "Translate this document text accurately into clear, natural English.")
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
    val documentTitle: String = "",
    val extractedSourceText: String = "",
    val aiState: AiUiState = AiUiState.Idle,
    val chatMessages: List<AiChatMessage> = emptyList(),
    val isExtractingText: Boolean = false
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
                    "You are a concise, accurate document assistant inside SF PDF Tools. " +
                        "Answer strictly based on the document text explicitly shared by the user. " +
                        "If information is not in the document, state that clearly."
                )
            }
        )

    private val primaryModel by lazy {
        createModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        createModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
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

    fun loadDocumentText(documentId: Long) {
        viewModelScope.launch {
            _state.update { it.copy(isExtractingText = true, aiState = AiUiState.Idle) }
            val entity = container.repository.getDocumentById(documentId)
            if (entity == null) {
                _state.update { it.copy(isExtractingText = false) }
                return@launch
            }
            val text = withContext(Dispatchers.IO) {
                val file = File(entity.filePath)
                if (!file.exists()) return@withContext ""
                when {
                    entity.name.endsWith(".txt", true) -> file.readText().take(18_000)
                    entity.name.endsWith(".pdf", true) -> runCatching {
                        PDDocument.load(file).use { PDFTextStripper().getText(it).trim().take(18_000) }
                    }.getOrDefault("")
                    else -> ""
                }
            }
            chatHistory.clear()
            _state.update {
                it.copy(
                    documentTitle = entity.name,
                    extractedSourceText = text,
                    isExtractingText = false,
                    chatMessages = emptyList()
                )
            }
        }
    }

    fun updateSourceText(manualText: String) {
        _state.update { it.copy(extractedSourceText = manualText) }
    }

    fun runAction(action: AiDocumentAction) {
        val docText = _state.value.extractedSourceText.trim()
        if (docText.isEmpty()) {
            _state.update {
                it.copy(aiState = AiUiState.Error("No text selected yet. Select a PDF with text or paste text above."))
            }
            return
        }
        val prompt = "${action.instruction}\n\n--- SELECTED DOCUMENT CONTENT ---\n${docText.take(16_000)}"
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
        if (docText.isEmpty()) {
            _state.update { it.copy(aiState = AiUiState.Error("Select a document or paste text before asking questions.")) }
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
                "Document context:\n${docText.take(14_000)}\n\nQuestion: $q"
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

    class Factory(private val container: SfEditorContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AiDocumentViewModel(container) as T
        }
    }
}
