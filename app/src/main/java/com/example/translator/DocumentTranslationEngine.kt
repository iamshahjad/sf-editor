package com.example.translator

import com.example.ocr.OcrEngine
import com.example.ocr.OcrLanguage
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.ThinkingConfig
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.generationConfig
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File

enum class TranslationDirection(
    val label: String,
    val sourceLabel: String,
    val targetLabel: String,
    val mlKitSource: String,
    val mlKitTarget: String
) {
    EN_TO_HI(
        label = "English → Hindi",
        sourceLabel = "English",
        targetLabel = "Hindi (हिन्दी)",
        mlKitSource = TranslateLanguage.ENGLISH,
        mlKitTarget = TranslateLanguage.HINDI
    ),
    HI_TO_EN(
        label = "Hindi → English",
        sourceLabel = "Hindi (हिन्दी)",
        targetLabel = "English",
        mlKitSource = TranslateLanguage.HINDI,
        mlKitTarget = TranslateLanguage.ENGLISH
    )
}

enum class TranslationEngineMode(val label: String) {
    OFFLINE_MLKIT("Offline On-Device (ML Kit)"),
    ONLINE_AI_FALLBACK("Cloud AI Polish (Optional)")
}

data class TranslationOutcome(
    val translatedText: String,
    val engineUsed: String
)

/**
 * Shared transient handoff holder so OCR Scanner or Reader can open the Translator
 * pre-filled with extracted text without hitting Navigation route length limits.
 */
object TranslatorTextHandoff {
    @Volatile
    var pendingText: String? = null

    fun consume(): String? {
        val text = pendingText
        pendingText = null
        return text
    }
}

object DocumentTranslationEngine {

    private const val PRIMARY_AI_MODEL = "gemini-4-hydrogen"
    private const val FALLBACK_AI_MODEL = "gemini-3.5-flash-lite"

    suspend fun isOfflineHindiModelReady(): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val manager = RemoteModelManager.getInstance()
            val hindiModel = TranslateRemoteModel.Builder(TranslateLanguage.HINDI).build()
            manager.isModelDownloaded(hindiModel).await()
        }.getOrDefault(false)
    }

    suspend fun downloadOfflineHindiModel(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val options = TranslatorOptions.Builder()
                .setSourceLanguage(TranslateLanguage.ENGLISH)
                .setTargetLanguage(TranslateLanguage.HINDI)
                .build()
            val client = Translation.getClient(options)
            try {
                val conditions = DownloadConditions.Builder().build()
                client.downloadModelIfNeeded(conditions).await()
            } finally {
                client.close()
            }
            Unit
        }
    }

    /**
     * Extracts text from a PDF for translation: tries native PDFBox text extraction first,
     * and falls back automatically to offline ML Kit OCR if the PDF is a scanned image.
     */
    suspend fun extractTextFromPdfForTranslation(
        pdfFile: File,
        direction: TranslationDirection
    ): String = withContext(Dispatchers.IO) {
        val nativeText = runCatching {
            PDDocument.load(pdfFile).use { doc ->
                PDFTextStripper().apply {
                    sortByPosition = true
                    startPage = 1
                    endPage = doc.numberOfPages.coerceAtMost(20)
                }.getText(doc).trim()
            }
        }.getOrDefault("")

        if (nativeText.length >= 20) {
            nativeText
        } else {
            val ocrLang = if (direction == TranslationDirection.HI_TO_EN) {
                OcrLanguage.HINDI_DEVANAGARI
            } else {
                OcrLanguage.MULTILINGUAL
            }
            val (ocrText, pages) = OcrEngine.recognizePdfPages(pdfFile, ocrLang, maxPages = 10)
            pages.forEach { (bmp, _) -> if (!bmp.isRecycled) bmp.recycle() }
            ocrText.trim()
        }
    }

    /**
     * Translates text between English and Hindi using on-device ML Kit models first,
     * with optional Firebase AI Logic failover/online polish when requested or if model download fails.
     */
    suspend fun translate(
        sourceText: String,
        direction: TranslationDirection,
        preferredMode: TranslationEngineMode
    ): TranslationOutcome {
        val clean = sourceText.trim()
        require(clean.isNotEmpty()) { "Enter or import text to translate." }

        if (preferredMode == TranslationEngineMode.ONLINE_AI_FALLBACK) {
            return runCatching {
                val aiOut = translateWithFirebaseAi(clean, direction)
                TranslationOutcome(aiOut, "Cloud AI (Gemini)")
            }.getOrElse { err ->
                if (err is CancellationException) throw err
                val offlineOut = translateOfflineMlKit(clean, direction)
                TranslationOutcome(offlineOut, "Offline ML Kit (Fallback)")
            }
        }

        // Default: Offline ML Kit first, with graceful AI fallback if offline model download isn't available
        return runCatching {
            val offlineOut = translateOfflineMlKit(clean, direction)
            TranslationOutcome(offlineOut, "Offline On-Device ML Kit")
        }.getOrElse { offlineErr ->
            if (offlineErr is CancellationException) throw offlineErr
            val aiOut = translateWithFirebaseAi(clean, direction)
            TranslationOutcome(aiOut, "Cloud AI Fallback")
        }
    }

    private suspend fun translateOfflineMlKit(
        text: String,
        direction: TranslationDirection
    ): String = withContext(Dispatchers.IO) {
        val options = TranslatorOptions.Builder()
            .setSourceLanguage(direction.mlKitSource)
            .setTargetLanguage(direction.mlKitTarget)
            .build()
        val translator = Translation.getClient(options)
        try {
            val conditions = DownloadConditions.Builder().build()
            translator.downloadModelIfNeeded(conditions).await()

            // Preserve paragraph & line structure by translating line-by-line / paragraph chunks
            val lines = text.split("\n")
            val translatedLines = ArrayList<String>(lines.size)
            for (line in lines) {
                if (line.isBlank()) {
                    translatedLines.add("")
                } else {
                    translatedLines.add(translator.translate(line).await())
                }
            }
            translatedLines.joinToString("\n")
        } finally {
            translator.close()
        }
    }

    private suspend fun translateWithFirebaseAi(
        text: String,
        direction: TranslationDirection
    ): String {
        val prompt = buildString {
            appendLine("Translate the following document text accurately from ${direction.sourceLabel} to ${direction.targetLabel}.")
            appendLine("Preserve headings, bullet points, numbers, and paragraph breaks. Return ONLY the translated text without commentary.")
            appendLine()
            append(text.take(12_000))
        }

        return try {
            val primary = Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
                modelName = PRIMARY_AI_MODEL,
                generationConfig = generationConfig {
                    thinkingConfig = ThinkingConfig.Builder()
                        .setThinkingLevel(ThinkingLevel.LOW)
                        .build()
                }
            )
            withTimeout(25_000L) {
                primary.generateContent(prompt).text?.trim()
                    ?: throw IllegalStateException("Empty translation response.")
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            val fallback = Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
                modelName = FALLBACK_AI_MODEL,
                generationConfig = generationConfig {
                    thinkingConfig = ThinkingConfig.Builder()
                        .setThinkingLevel(ThinkingLevel.MINIMAL)
                        .build()
                }
            )
            withTimeout(35_000L) {
                fallback.generateContent(prompt).text?.trim()
                    ?: throw IllegalStateException("Translation failed.")
            }
        }
    }
}
