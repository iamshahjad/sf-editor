package com.example.ocr

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.SfEditorContainer
import com.example.core.storage.ExportOutputFormat
import com.example.core.storage.ExportSource
import com.example.core.storage.ExportSourceKind
import com.example.core.ui.InSectionResultExportSheet
import com.example.core.ui.SfPrivacyPill
import com.example.core.ui.SfStatusBanner
import com.example.core.ui.rememberSingleImagePicker
import com.example.core.ui.takePersistableReadPermissionSafe
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OcrScreen(
    container: SfEditorContainer,
    onBack: () -> Unit,
    onOpenDocument: (Long) -> Unit,
    initialLanguage: OcrLanguage = OcrLanguage.ENGLISH_LATIN,
    onOpenTranslator: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val history by container.repository.ocrHistory.collectAsStateWithLifecycle(initialValue = emptyList())

    var selectedLanguage by remember { mutableStateOf(initialLanguage) }
    var extractedText by remember { mutableStateOf("") }
    var searchWithinText by remember { mutableStateOf("") }
    var sourceLabel by remember { mutableStateOf("No source selected") }
    var lastOcrPages by remember { mutableStateOf<List<Pair<Bitmap, OcrPageResult>>>(emptyList()) }

    var isProcessing by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var errorBanner by remember { mutableStateOf<String?>(null) }
    var completedExportSource by remember { mutableStateOf<ExportSource?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            lastOcrPages.forEach { (bmp, _) -> if (!bmp.isRecycled) bmp.recycle() }
        }
    }

    BackHandler(onBack = onBack)

    // Native Android Photo Picker (with GetContent("image/*") fallback) for OCR Gallery Import
    val launchImagePicker = rememberSingleImagePicker { uri ->
        scope.launch {
            isProcessing = true
            errorBanner = null
            statusBanner = null
            try {
                val bmp = container.fileManager.decodeSampledBitmapFromUri(uri, 1800)
                    ?: throw IllegalStateException("Could not decode image.")
                val result = OcrEngine.recognizeBitmap(bmp, selectedLanguage)
                lastOcrPages.forEach { (old, _) -> if (!old.isRecycled) old.recycle() }
                lastOcrPages = listOf(bmp to result)
                extractedText = result.fullText
                sourceLabel = container.fileManager.queryDisplayName(uri) ?: "Selected Image"
                if (result.fullText.isNotBlank()) {
                    container.repository.saveOcrHistory(sourceLabel, selectedLanguage.label, result.fullText)
                    statusBanner = "Recognized ${result.lines.size} line(s) offline (${selectedLanguage.label})"
                } else {
                    statusBanner = "No readable text found in image."
                }
            } catch (e: Exception) {
                errorBanner = e.localizedMessage ?: "OCR failed."
            } finally {
                isProcessing = false
            }
        }
    }

    // Direct Native Android System File Manager for PDF OCR
    val pdfPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            context.takePersistableReadPermissionSafe(uri)
            scope.launch {
                isProcessing = true
                errorBanner = null
                statusBanner = null
                try {
                    val doc = container.repository.importFromSafUri(uri)
                    val (text, pages) = OcrEngine.recognizePdfPages(File(doc.filePath), selectedLanguage)
                    lastOcrPages.forEach { (old, _) -> if (!old.isRecycled) old.recycle() }
                    lastOcrPages = pages
                    extractedText = text
                    sourceLabel = doc.name
                    container.repository.saveOcrHistory(doc.name, selectedLanguage.label, text)
                    statusBanner = "OCR completed on ${pages.size} page(s) of ${doc.name}"
                } catch (e: Exception) {
                    errorBanner = e.localizedMessage ?: "PDF OCR failed."
                } finally {
                    isProcessing = false
                }
            }
        }
    }

    val matchCount = remember(extractedText, searchWithinText) {
        if (searchWithinText.isBlank()) 0
        else Regex(Regex.escape(searchWithinText), RegexOption.IGNORE_CASE).findAll(extractedText).count()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("On-Device OCR Scanner") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("ocr_back_btn")) {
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
            SfPrivacyPill(text = "Offline On-Device ML Kit • English + Hindi")

            errorBanner?.let { SfStatusBanner(message = it, isError = true, onDismiss = { errorBanner = null }) }
            statusBanner?.let { SfStatusBanner(message = it, isError = false, onDismiss = { statusBanner = null }) }

            Text("Recognition Language", style = MaterialTheme.typography.titleMedium)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(OcrLanguage.entries) { lang ->
                    FilterChip(
                        selected = selectedLanguage == lang,
                        onClick = { selectedLanguage = lang },
                        label = { Text(lang.label) },
                        modifier = Modifier.testTag("ocr_lang_${lang.name.lowercase()}")
                    )
                }
            }

            // Input Source Buttons
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = launchImagePicker,
                    enabled = !isProcessing,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ocr_pick_image_btn")
                ) {
                    Icon(Icons.Filled.PhotoLibrary, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("From Image")
                }
                OutlinedButton(
                    onClick = { pdfPickerLauncher.launch(arrayOf("application/pdf")) },
                    enabled = !isProcessing,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ocr_pick_pdf_btn")
                ) {
                    Icon(Icons.Filled.PictureAsPdf, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("From PDF")
                }
            }

            if (isProcessing) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.height(20.dp).width(20.dp), strokeWidth = 2.5.dp)
                    Text("Running offline text recognition…", style = MaterialTheme.typography.bodyMedium)
                }
            }

            // Search within extracted text
            if (extractedText.isNotBlank()) {
                OutlinedTextField(
                    value = searchWithinText,
                    onValueChange = { searchWithinText = it },
                    label = { Text("Search extracted text") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    supportingText = {
                        if (searchWithinText.isNotBlank()) {
                            Text("$matchCount occurrence(s) found")
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ocr_search_input")
                )
            }

            // Editable OCR Result Box
            OutlinedTextField(
                value = extractedText,
                onValueChange = { extractedText = it },
                label = { Text("Recognized Text ($sourceLabel)") },
                placeholder = { Text("Pick a scanned photo or PDF above to extract editable text offline…") },
                minLines = 8,
                maxLines = 16,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ocr_result_textfield")
            )

            // Action Buttons (Copy, Export TXT, Create Searchable PDF)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    enabled = extractedText.isNotBlank(),
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("SF PDF Tools OCR", extractedText))
                        statusBanner = "Copied recognized text to clipboard"
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ocr_copy_btn")
                ) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Copy")
                }

                OutlinedButton(
                    enabled = extractedText.isNotBlank(),
                    onClick = {
                        scope.launch {
                            val out = container.fileManager.createUniqueFile(
                                container.fileManager.documentsDir,
                                "OCR_${sourceLabel.substringBeforeLast('.')}",
                                "txt"
                            )
                            out.writeText(extractedText, Charsets.UTF_8)
                            container.repository.registerLocalFile(out, out.name, "text/plain", 1)
                            statusBanner = "Exported OCR text to ${out.name}"
                            completedExportSource = ExportSource(
                                title = "OCR Text Ready (.txt)",
                                summary = "${extractedText.length} characters • ${out.name}",
                                baseName = out.nameWithoutExtension,
                                files = listOf(out),
                                sourceKind = ExportSourceKind.OTHER_FILE,
                                defaultFormat = ExportOutputFormat.PDF,
                                savedDocumentId = null,
                                pageCount = 1,
                                nativeMimeType = "text/plain"
                            )
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ocr_export_txt_btn")
                ) {
                    Icon(Icons.Filled.Description, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Save TXT")
                }
            }

            if (extractedText.isNotBlank()) {
                OutlinedButton(
                    onClick = { onOpenTranslator(extractedText) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ocr_translate_btn")
                ) {
                    Icon(Icons.Filled.Translate, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Translate Extracted Text (English ↔ Hindi)")
                }
            }

            Button(
                enabled = lastOcrPages.isNotEmpty() && !isProcessing,
                onClick = {
                    scope.launch {
                        isProcessing = true
                        errorBanner = null
                        try {
                            val out = container.fileManager.createUniqueFile(
                                container.fileManager.documentsDir,
                                "Searchable_${sourceLabel.substringBeforeLast('.')}",
                                "pdf"
                            )
                            val pages = OcrEngine.createSearchablePdf(lastOcrPages, out)
                            val doc = container.repository.registerLocalFile(out, out.name, "application/pdf", pages)
                            statusBanner = "Created Searchable PDF (${doc.name})"
                            completedExportSource = ExportSource(
                                title = "Searchable PDF Ready",
                                summary = "${doc.name} • $pages page(s) with embedded text layer",
                                baseName = out.nameWithoutExtension,
                                files = listOf(out),
                                sourceKind = ExportSourceKind.PDF,
                                defaultFormat = ExportOutputFormat.PDF,
                                savedDocumentId = doc.id,
                                pageCount = pages
                            )
                        } catch (e: Exception) {
                            errorBanner = e.localizedMessage ?: "Failed to build searchable PDF."
                        } finally {
                            isProcessing = false
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ocr_searchable_pdf_btn")
            ) {
                Icon(Icons.Filled.PictureAsPdf, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Create Searchable PDF (Embedded Text Layer)")
            }

            // Recent OCR History
            if (history.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text("Recent OCR Extracts", style = MaterialTheme.typography.titleMedium)
                history.take(6).forEach { item ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                extractedText = item.extractedText
                                sourceLabel = item.title
                            }
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("${item.title} • ${item.language}", style = MaterialTheme.typography.labelLarge)
                            Text(
                                item.extractedText.take(110),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2
                            )
                        }
                    }
                }
            }
        }
    }

    completedExportSource?.let { source ->
        InSectionResultExportSheet(
            source = source,
            container = container,
            onDismiss = { completedExportSource = null },
            onOpenInViewer = onOpenDocument
        )
    }
}
