package com.example.translator

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.SfEditorContainer
import com.example.core.storage.ExportOutputFormat
import com.example.core.storage.ExportSource
import com.example.core.storage.ExportSourceKind
import com.example.core.ui.InSectionResultExportSheet
import com.example.core.ui.SfStatusBanner
import com.example.core.ui.rememberSingleImagePicker
import com.example.core.ui.rememberSinglePdfPicker
import com.example.ocr.OcrEngine
import com.example.ocr.OcrLanguage
import com.example.pdftools.PdfPhase2Engine
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentTranslatorScreen(
    container: SfEditorContainer,
    onBack: () -> Unit,
    onOpenReader: (Long) -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var direction by remember { mutableStateOf(TranslationDirection.EN_TO_HI) }
    var engineMode by remember { mutableStateOf(TranslationEngineMode.OFFLINE_MLKIT) }
    var sourceText by remember { mutableStateOf(TranslatorTextHandoff.consume().orEmpty()) }
    var translatedText by remember { mutableStateOf("") }
    var lastEngineUsed by remember { mutableStateOf<String?>(null) }
    var offlineModelReady by remember { mutableStateOf(false) }
    var isDownloadingModel by remember { mutableStateOf(false) }
    var isTranslating by remember { mutableStateOf(false) }
    var isImporting by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var errorBanner by remember { mutableStateOf<String?>(null) }
    var exportSource by remember { mutableStateOf<ExportSource?>(null) }

    LaunchedEffect(Unit) {
        offlineModelReady = DocumentTranslationEngine.isOfflineHindiModelReady()
    }

    val pickPdf = rememberSinglePdfPicker(
        fileManager = container.fileManager,
        onPicked = { file ->
            scope.launch {
                isImporting = true
                errorBanner = null
                runCatching {
                    val extracted = DocumentTranslationEngine.extractTextFromPdfForTranslation(file, direction)
                    sourceText = extracted
                    statusBanner = "Imported ${extracted.length} characters from ${file.name}"
                }.onFailure { errorBanner = it.message ?: "Failed to read PDF text." }
                isImporting = false
            }
        },
        onError = { errorBanner = it }
    )

    val pickImage = rememberSingleImagePicker { uri ->
        scope.launch {
            isImporting = true
            errorBanner = null
            runCatching {
                val bmp = container.fileManager.decodeSampledBitmapFromUri(uri, 1800)
                    ?: throw IllegalStateException("Could not decode image.")
                val ocrLang = if (direction == TranslationDirection.HI_TO_EN) {
                    OcrLanguage.HINDI_DEVANAGARI
                } else {
                    OcrLanguage.MULTILINGUAL
                }
                val res = OcrEngine.recognizeBitmap(bmp, ocrLang)
                bmp.recycle()
                sourceText = res.fullText
                statusBanner = "Extracted ${res.lines.size} OCR lines from image — ready to translate."
            }.onFailure { errorBanner = it.message ?: "Image OCR import failed." }
            isImporting = false
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Document Translator (EN ↔ HI)", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("translator_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            errorBanner?.let { SfStatusBanner(message = it, isError = true, onDismiss = { errorBanner = null }) }
            statusBanner?.let { SfStatusBanner(message = it, isError = false, onDismiss = { statusBanner = null }) }

            // Language Direction Switcher Card
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        direction.sourceLabel,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    IconButton(
                        onClick = {
                            direction = if (direction == TranslationDirection.EN_TO_HI) {
                                TranslationDirection.HI_TO_EN
                            } else {
                                TranslationDirection.EN_TO_HI
                            }
                            if (translatedText.isNotBlank()) {
                                val oldOut = translatedText
                                translatedText = ""
                                sourceText = oldOut
                            }
                        },
                        modifier = Modifier.testTag("translator_swap_lang")
                    ) {
                        Icon(Icons.Filled.SwapHoriz, contentDescription = "Swap Languages", tint = MaterialTheme.colorScheme.primary)
                    }
                    Text(
                        direction.targetLabel,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            // Engine Mode Selector & Offline Model Status
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TranslationEngineMode.entries.forEach { mode ->
                    FilterChip(
                        selected = engineMode == mode,
                        onClick = { engineMode = mode },
                        label = { Text(mode.label, maxLines = 1) }
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (offlineModelReady) Color(0xFFDCFCE7) else Color(0xFFF3E8FF),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        if (offlineModelReady) {
                            "Offline EN ↔ HI Pack Ready (Works without internet)"
                        } else {
                            "Offline EN ↔ HI Pack (~30 MB) downloads automatically on first offline run"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (offlineModelReady) Color(0xFF14532D) else Color(0xFF4C1D95),
                        modifier = Modifier.weight(1f)
                    )
                    if (!offlineModelReady) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    isDownloadingModel = true
                                    errorBanner = null
                                    DocumentTranslationEngine.downloadOfflineHindiModel()
                                        .onSuccess {
                                            offlineModelReady = true
                                            statusBanner = "Offline English ↔ Hindi model downloaded!"
                                        }
                                        .onFailure {
                                            errorBanner = "Offline download requires internet once: ${it.localizedMessage ?: "Failed"}"
                                        }
                                    isDownloadingModel = false
                                }
                            },
                            enabled = !isDownloadingModel
                        ) {
                            if (isDownloadingModel) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Get Pack")
                            }
                        }
                    }
                }
            }

            // Import Source Row
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = pickPdf,
                    enabled = !isImporting && !isTranslating,
                    modifier = Modifier.weight(1f).testTag("translator_import_pdf")
                ) {
                    Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Import PDF")
                }
                OutlinedButton(
                    onClick = pickImage,
                    enabled = !isImporting && !isTranslating,
                    modifier = Modifier.weight(1f).testTag("translator_import_image")
                ) {
                    Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("OCR Photo")
                }
            }

            OutlinedTextField(
                value = sourceText,
                onValueChange = { sourceText = it },
                label = { Text("Source Text (${direction.sourceLabel})") },
                placeholder = { Text("Paste text, or import a PDF / photo above…") },
                minLines = 5,
                maxLines = 10,
                modifier = Modifier.fillMaxWidth().testTag("translator_source_input")
            )

            Button(
                onClick = {
                    scope.launch {
                        isTranslating = true
                        errorBanner = null
                        statusBanner = null
                        runCatching {
                            val res = DocumentTranslationEngine.translate(sourceText, direction, engineMode)
                            translatedText = res.translatedText
                            lastEngineUsed = res.engineUsed
                            offlineModelReady = DocumentTranslationEngine.isOfflineHindiModelReady()
                            statusBanner = "Translated via ${res.engineUsed}"
                        }.onFailure { err ->
                            errorBanner = err.localizedMessage ?: "Translation failed."
                        }
                        isTranslating = false
                    }
                },
                enabled = sourceText.isNotBlank() && !isTranslating && !isImporting,
                modifier = Modifier.fillMaxWidth().testTag("translator_run_button")
            ) {
                if (isTranslating || isImporting) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                    Spacer(Modifier.width(8.dp))
                    Text(if (isImporting) "Extracting Text..." else "Translating...")
                } else {
                    Icon(Icons.Filled.Translate, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Translate (${direction.label})")
                }
            }

            if (translatedText.isNotBlank()) {
                OutlinedTextField(
                    value = translatedText,
                    onValueChange = { translatedText = it },
                    label = {
                        Text(
                            "Translated (${direction.targetLabel})" +
                                (lastEngineUsed?.let { " • $it" } ?: "")
                        )
                    },
                    minLines = 6,
                    maxLines = 12,
                    modifier = Modifier.fillMaxWidth().testTag("translator_output_field")
                )

                // One-tap Copy Translated Text
                Button(
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("SF PDF Tools Translation", translatedText))
                        statusBanner = "Copied translated text to clipboard!"
                    },
                    modifier = Modifier.fillMaxWidth().testTag("translator_copy_btn")
                ) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Copy Translated Text")
                }

                // Export to PDF / TXT
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                runCatching {
                                    val out = container.fileManager.createUniqueFile(
                                        container.fileManager.documentsDir,
                                        "Translated_${direction.name}",
                                        "pdf"
                                    )
                                    val pages = PdfPhase2Engine.renderUnicodeTextToPdf(
                                        title = "Translated Document (${direction.label})",
                                        subtitle = "Generated by SF PDF Tools • ${lastEngineUsed ?: "Offline"}",
                                        bodyText = translatedText,
                                        outputFile = out
                                    )
                                    val doc = container.repository.registerLocalFile(out, out.name, "application/pdf", pages)
                                    exportSource = ExportSource(
                                        title = "Translated PDF Ready",
                                        summary = "${doc.name} • $pages page(s) (${direction.label})",
                                        baseName = out.nameWithoutExtension,
                                        files = listOf(out),
                                        sourceKind = ExportSourceKind.PDF,
                                        defaultFormat = ExportOutputFormat.PDF,
                                        savedDocumentId = doc.id,
                                        pageCount = pages
                                    )
                                }.onFailure { errorBanner = it.localizedMessage ?: "PDF export failed." }
                            }
                        },
                        modifier = Modifier.weight(1f).testTag("translator_export_pdf_btn")
                    ) {
                        Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Export PDF")
                    }

                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                runCatching {
                                    val out = container.fileManager.createUniqueFile(
                                        container.fileManager.documentsDir,
                                        "Translated_${direction.name}",
                                        "txt"
                                    )
                                    out.writeText(translatedText, Charsets.UTF_8)
                                    container.repository.registerLocalFile(out, out.name, "text/plain", 1)
                                    exportSource = ExportSource(
                                        title = "Translated Text Ready (.txt)",
                                        summary = "${translatedText.length} characters • ${out.name}",
                                        baseName = out.nameWithoutExtension,
                                        files = listOf(out),
                                        sourceKind = ExportSourceKind.OTHER_FILE,
                                        defaultFormat = ExportOutputFormat.PDF,
                                        pageCount = 1,
                                        nativeMimeType = "text/plain"
                                    )
                                }.onFailure { errorBanner = it.localizedMessage ?: "TXT export failed." }
                            }
                        },
                        modifier = Modifier.weight(1f).testTag("translator_export_txt_btn")
                    ) {
                        Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Export TXT")
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    exportSource?.let { src ->
        InSectionResultExportSheet(
            source = src,
            container = container,
            onDismiss = { exportSource = null },
            onOpenInViewer = { docId ->
                exportSource = null
                onOpenReader(docId)
            }
        )
    }
}
