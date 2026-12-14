package com.example.ai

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FolderOpen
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.SfEditorContainer
import com.example.core.preferences.AppSettingsState
import com.example.core.storage.ExportOutputFormat
import com.example.core.storage.ExportSource
import com.example.core.storage.ExportSourceKind
import com.example.core.ui.InSectionResultExportSheet
import com.example.core.ui.SfStatusBanner
import com.example.core.ui.rememberSinglePdfPicker
import com.example.pdftools.PdfPhase2Engine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiAssistantScreen(
    initialDocumentId: Long?,
    container: SfEditorContainer,
    onBack: () -> Unit,
    initialTool: DocumentIntelligenceTool? = null,
    onOpenReader: (Long) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val vm: AiDocumentViewModel = viewModel(factory = AiDocumentViewModel.Factory(container))
    val uiState by vm.state.collectAsStateWithLifecycle()
    val settings by container.preferences.settingsFlow.collectAsStateWithLifecycle(initialValue = AppSettingsState())
    val docs by container.repository.allDocuments.collectAsStateWithLifecycle(initialValue = emptyList())

    var questionInput by remember { mutableStateOf("") }
    var showDocPickerForSecond by remember { mutableStateOf<Boolean?>(null) }
    var statusNotice by remember { mutableStateOf<String?>(null) }
    var errorNotice by remember { mutableStateOf<String?>(null) }
    var exportSource by remember { mutableStateOf<ExportSource?>(null) }

    val pickPdfPrimary = rememberSinglePdfPicker(
        fileManager = container.fileManager,
        onPicked = { file ->
            vm.loadPdfFile(file, file.name, isSecondDoc = false)
            if (uiState.activeTool == DocumentIntelligenceTool.EXTRACT_IMAGES) {
                vm.extractImagesFromSelectedPdf(file)
            }
        },
        onError = { errorNotice = it }
    )

    val pickPdfSecondary = rememberSinglePdfPicker(
        fileManager = container.fileManager,
        onPicked = { file -> vm.loadPdfFile(file, file.name, isSecondDoc = true) },
        onError = { errorNotice = it }
    )

    LaunchedEffect(initialTool) {
        if (initialTool != null) {
            vm.selectTool(initialTool)
        }
    }

    LaunchedEffect(initialDocumentId) {
        if (initialDocumentId != null && initialDocumentId > 0L) {
            vm.loadDocumentText(initialDocumentId)
        }
    }

    BackHandler(onBack = onBack)

    val needsConsentGate = uiState.activeTool.requiresOnlineAi &&
        (!settings.aiConsentAccepted || !settings.isAiFeatureEnabled)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = uiState.activeTool.title,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (uiState.activeTool.requiresOnlineAi) "Optional Document Intelligence" else "100% Offline PDF Extractor",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("ai_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        if (needsConsentGate) {
            AiConsentGatePanel(
                activeTool = uiState.activeTool,
                onAccept = {
                    scope.launch {
                        container.preferences.setAiEnabled(enabled = true, consentAccepted = true)
                    }
                },
                onSwitchOfflineExtractImages = {
                    vm.selectTool(DocumentIntelligenceTool.EXTRACT_IMAGES)
                },
                onBack = onBack,
                modifier = Modifier.padding(padding)
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 10-Tool Horizontal Switcher Strip
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(DocumentIntelligenceTool.entries) { tool ->
                        val selected = uiState.activeTool == tool
                        FilterChip(
                            selected = selected,
                            onClick = { vm.selectTool(tool) },
                            label = { Text(tool.shortTitle, maxLines = 1) },
                            modifier = Modifier.testTag("ai_tool_chip_${tool.name.lowercase()}")
                        )
                    }
                }

                errorNotice?.let {
                    SfStatusBanner(message = it, isError = true, onDismiss = { errorNotice = null })
                }
                statusNotice?.let {
                    SfStatusBanner(message = it, isError = false, onDismiss = { statusNotice = null })
                }
                uiState.imageExtractionNotice?.let { notice ->
                    if (uiState.activeTool == DocumentIntelligenceTool.EXTRACT_IMAGES) {
                        SfStatusBanner(message = notice, isError = false)
                    }
                }

                if (uiState.activeTool == DocumentIntelligenceTool.EXTRACT_IMAGES) {
                    AiExtractImagesPanel(
                        uiState = uiState,
                        container = container,
                        onPickPdf = pickPdfPrimary,
                        onPickLibrary = { showDocPickerForSecond = false },
                        onSaveSingleToGallery = { img ->
                            scope.launch {
                                runCatching {
                                    PdfImageExtractorEngine.saveImageToGallery(context, img.file)
                                }.onSuccess { path ->
                                    statusNotice = "Saved to Gallery: $path"
                                }.onFailure { err ->
                                    errorNotice = err.localizedMessage ?: "Failed to save image."
                                }
                            }
                        },
                        onSaveAllToGallery = {
                            scope.launch {
                                var savedCount = 0
                                for (img in uiState.extractedImages) {
                                    runCatching {
                                        PdfImageExtractorEngine.saveImageToGallery(context, img.file)
                                    }.onSuccess { savedCount++ }
                                }
                                statusNotice = "Saved $savedCount of ${uiState.extractedImages.size} images to Pictures/SF PDF Tools"
                            }
                        }
                    )
                } else {
                    // Transparent Online Privacy Reminder
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                    ) {
                        Text(
                            text = "Optional Online AI: Only text you submit below is processed via Gemini. Disable anytime in Settings.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }

                    // Document A Picker Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = pickPdfPrimary,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ai_pick_device_pdf_btn")
                        ) {
                            Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (uiState.activeTool == DocumentIntelligenceTool.AI_COMPARE_DOCS) "Pick PDF A" else "Pick Device PDF",
                                maxLines = 1
                            )
                        }
                        OutlinedButton(
                            onClick = { showDocPickerForSecond = false },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ai_select_doc_btn")
                        ) {
                            Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = uiState.documentTitle.ifBlank { "From Library" },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (uiState.isExtractingText) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text("Extracting document text locally…", style = MaterialTheme.typography.bodySmall)
                        }
                    }

                    OutlinedTextField(
                        value = uiState.extractedSourceText,
                        onValueChange = vm::updateSourceText,
                        label = {
                            Text(
                                when (uiState.activeTool) {
                                    DocumentIntelligenceTool.AI_COMPARE_DOCS -> "Document A Text (${uiState.documentTitle.ifBlank { "Paste or Pick PDF" }})"
                                    DocumentIntelligenceTool.EXPLAIN_TEXT -> "Paste Difficult Text or Pick PDF"
                                    else -> "Document Content (${uiState.documentTitle.ifBlank { "Pick PDF or Paste Text" }})"
                                }
                            )
                        },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_source_text_input")
                    )

                    // Second Document Input when Compare Docs with AI is selected
                    if (uiState.activeTool == DocumentIntelligenceTool.AI_COMPARE_DOCS) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = pickPdfSecondary,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("ai_pick_pdf_b_btn")
                            ) {
                                Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Pick PDF B", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { showDocPickerForSecond = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("ai_select_lib_b_btn")
                            ) {
                                Text(
                                    text = uiState.secondDocTitle.ifBlank { "Library PDF B" },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        OutlinedTextField(
                            value = uiState.secondSourceText,
                            onValueChange = vm::updateSecondSourceText,
                            label = { Text("Document B Text (${uiState.secondDocTitle.ifBlank { "Paste or Pick PDF B" }})") },
                            minLines = 3,
                            maxLines = 6,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_second_text_input")
                        )
                    }

                    // Per-Tool Options Bar
                    when (uiState.activeTool) {
                        DocumentIntelligenceTool.SUMMARIZE_PDF -> {
                            Text("Summary Length", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SummaryDepth.entries.forEach { depth ->
                                    FilterChip(
                                        selected = uiState.summaryDepth == depth,
                                        onClick = { vm.setSummaryDepth(depth) },
                                        label = { Text(depth.label) },
                                        modifier = Modifier.testTag("ai_summary_${depth.name.lowercase()}")
                                    )
                                }
                            }
                        }
                        DocumentIntelligenceTool.PDF_TO_MCQ -> {
                            Text("Number of MCQs", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(5, 10, 15, 20).forEach { count ->
                                    FilterChip(
                                        selected = uiState.mcqCount == count,
                                        onClick = { vm.setMcqCount(count) },
                                        label = { Text("$count MCQs") },
                                        modifier = Modifier.testTag("ai_mcq_count_$count")
                                    )
                                }
                            }
                        }
                        DocumentIntelligenceTool.PDF_TRANSLATION -> {
                            Text("Translation Direction", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AiTranslateDirection.entries.forEach { dir ->
                                    FilterChip(
                                        selected = uiState.translateDirection == dir,
                                        onClick = { vm.setTranslateDirection(dir) },
                                        label = { Text(dir.label) },
                                        modifier = Modifier.testTag("ai_translate_${dir.name.lowercase()}")
                                    )
                                }
                            }
                        }
                        DocumentIntelligenceTool.EXPLAIN_TEXT -> {
                            Text("Explanation Language", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ExplainLanguage.entries.forEach { lang ->
                                    FilterChip(
                                        selected = uiState.explainLanguage == lang,
                                        onClick = { vm.setExplainLanguage(lang) },
                                        label = { Text(lang.label) },
                                        modifier = Modifier.testTag("ai_explain_${lang.name.lowercase()}")
                                    )
                                }
                            }
                        }
                        else -> Unit
                    }

                    // Primary Tool Run Button (for non-chat tools, or quick overview in Ask PDF)
                    val actionLabel = when (uiState.activeTool) {
                        DocumentIntelligenceTool.ASK_PDF -> "Generate Quick Overview & Suggested Questions"
                        DocumentIntelligenceTool.SUMMARIZE_PDF -> "Generate ${uiState.summaryDepth.label} Summary"
                        DocumentIntelligenceTool.IMPORTANT_POINTS -> "Extract Important Points"
                        DocumentIntelligenceTool.PDF_TO_MCQ -> "Generate ${uiState.mcqCount} MCQs with Answers"
                        DocumentIntelligenceTool.PDF_TO_NOTES -> "Generate Structured Study Notes"
                        DocumentIntelligenceTool.PDF_TRANSLATION -> "Translate (${uiState.translateDirection.label})"
                        DocumentIntelligenceTool.EXTRACT_TABLES -> "Extract Tables & Generate CSV"
                        DocumentIntelligenceTool.AI_COMPARE_DOCS -> "Compare Document A & B with AI"
                        DocumentIntelligenceTool.EXPLAIN_TEXT -> "Explain in ${uiState.explainLanguage.label}"
                        DocumentIntelligenceTool.EXTRACT_IMAGES -> "Extract Images"
                    }
                    Button(
                        onClick = { vm.runActiveTool() },
                        enabled = uiState.aiState !is AiUiState.Loading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_run_active_tool_btn")
                    ) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(actionLabel)
                    }

                    // Live Streaming / Result Output
                    when (val s = uiState.aiState) {
                        is AiUiState.Loading -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.5.dp)
                                Text("Processing with Gemini AI…", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        is AiUiState.Error -> {
                            SfStatusBanner(message = s.message, isError = true)
                        }
                        is AiUiState.Streaming -> {
                            AiOutputResultCard(
                                title = "Generating…",
                                content = s.text,
                                showCsvExport = false,
                                onCopy = null,
                                onExportPdf = null,
                                onExportCsv = null
                            )
                        }
                        is AiUiState.Success -> {
                            AiOutputResultCard(
                                title = "${uiState.activeTool.title} Result",
                                content = s.text,
                                showCsvExport = uiState.activeTool == DocumentIntelligenceTool.EXTRACT_TABLES,
                                onCopy = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("SF Document Intelligence", s.text))
                                    statusNotice = "Copied result to clipboard"
                                },
                                onExportPdf = {
                                    scope.launch {
                                        runCatching {
                                            val base = "AI_${uiState.activeTool.name}_${System.currentTimeMillis()}"
                                            val outFile = container.fileManager.createUniqueFile(
                                                container.fileManager.documentsDir,
                                                base,
                                                "pdf"
                                            )
                                            val pages = PdfPhase2Engine.renderUnicodeTextToPdf(
                                                title = uiState.activeTool.title,
                                                subtitle = uiState.documentTitle.ifBlank { "SF PDF Tools Document Intelligence" },
                                                bodyText = s.text,
                                                outputFile = outFile
                                            )
                                            val savedDoc = container.repository.registerLocalFile(
                                                file = outFile,
                                                displayName = outFile.name,
                                                pageCount = pages,
                                                categoryOverride = "Study Notes",
                                                tagsOverride = listOf("AI", uiState.activeTool.shortTitle),
                                                activityAction = "AI Export"
                                            )
                                            ExportSource(
                                                title = "${uiState.activeTool.title} Ready",
                                                summary = "$pages page(s) saved to Library",
                                                baseName = outFile.nameWithoutExtension,
                                                files = listOf(outFile),
                                                sourceKind = ExportSourceKind.PDF,
                                                defaultFormat = ExportOutputFormat.PDF,
                                                savedDocumentId = savedDoc.id,
                                                pageCount = pages
                                            )
                                        }.onSuccess { src ->
                                            exportSource = src
                                        }.onFailure { err ->
                                            errorNotice = err.localizedMessage ?: "PDF export failed."
                                        }
                                    }
                                },
                                onExportCsv = {
                                    scope.launch {
                                        runCatching {
                                            val csvBody = vm.extractCsvFromResult(s.text)
                                            val outCsv = withContext(Dispatchers.IO) {
                                                val f = container.fileManager.createUniqueFile(
                                                    container.fileManager.exportsDir,
                                                    "Extracted_Table_${System.currentTimeMillis()}",
                                                    "csv"
                                                )
                                                f.writeText(csvBody)
                                                f
                                            }
                                            ExportSource(
                                                title = "Extracted Table CSV Ready",
                                                summary = "Clean CSV table ready to save or share",
                                                baseName = outCsv.nameWithoutExtension,
                                                files = listOf(outCsv),
                                                sourceKind = ExportSourceKind.OTHER_FILE,
                                                nativeMimeType = "text/csv"
                                            )
                                        }.onSuccess { src ->
                                            exportSource = src
                                        }.onFailure { err ->
                                            errorNotice = err.localizedMessage ?: "CSV export failed."
                                        }
                                    }
                                }
                            )
                        }
                        AiUiState.Idle -> Unit
                    }

                    // Interactive Q&A Chat Section
                    AiChatSection(
                        messages = uiState.chatMessages,
                        questionInput = questionInput,
                        isBusy = uiState.aiState is AiUiState.Loading,
                        onQuestionChange = { questionInput = it },
                        onSend = {
                            val q = questionInput
                            questionInput = ""
                            vm.askQuestion(q)
                        }
                    )
                }

                Spacer(Modifier.height(16.dp))
            }
        }
    }

    showDocPickerForSecond?.let { pickingSecond ->
        AiLibraryDocPickerDialog(
            title = if (pickingSecond) "Select Document B from Library" else "Select Document from Library",
            docs = docs,
            onSelect = { doc ->
                showDocPickerForSecond = null
                if (!pickingSecond && uiState.activeTool == DocumentIntelligenceTool.EXTRACT_IMAGES) {
                    vm.extractImagesFromSelectedPdf(java.io.File(doc.filePath))
                } else {
                    vm.loadDocumentText(doc.id, isSecondDoc = pickingSecond)
                }
            },
            onDismiss = { showDocPickerForSecond = null }
        )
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
