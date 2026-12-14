package com.example.pdftools

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMerge
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.BrandingWatermark
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.DynamicForm
import androidx.compose.material.icons.filled.FileCopy
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.Numbers
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Title
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Workspaces
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.SfEditorContainer
import com.example.core.database.DocumentEntity
import com.example.core.storage.DocumentFileManager
import com.example.core.storage.ExportOutputFormat
import com.example.core.storage.ExportSource
import com.example.core.storage.ExportSourceKind
import com.example.core.ui.InSectionResultExportSheet
import com.example.core.ui.SfSectionHeader
import com.example.core.ui.SfStatusBanner
import com.example.core.ui.SfToolActionTile
import com.example.core.ui.rememberMultiImagePicker
import com.example.core.ui.takePersistableReadPermissionSafe
import com.example.scanner.ImageProcessingEngine
import com.example.ui.theme.AmberGold
import com.example.ui.theme.Cobalt600
import com.example.ui.theme.CrimsonRed
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.IndigoAccent
import com.example.ui.theme.SfScreenHeadingTextStyle
import com.example.ui.theme.TealCyan
import com.example.ui.theme.sfHeadingColor
import kotlinx.coroutines.launch
import java.io.File

enum class PdfToolId(val title: String, val subtitle: String, val icon: ImageVector, val color: Color) {
    // Management
    MERGE("Merge PDF", "Combine 2+ PDFs", Icons.AutoMirrored.Filled.CallMerge, Cobalt600),
    SPLIT("Split PDF", "Extract page range", Icons.AutoMirrored.Filled.CallSplit, Cobalt600),
    COMPRESS("Compress PDF", "Reduce file size", Icons.Filled.Compress, EmeraldSuccess),
    ROTATE("Rotate PDF", "Rotate all pages", Icons.AutoMirrored.Filled.RotateRight, Cobalt600),
    DELETE_PAGES("Delete Pages", "Remove selected pages", Icons.Filled.DeleteSweep, CrimsonRed),
    REORDER_PAGES("Reorder Pages", "Change page order", Icons.Filled.SwapVert, IndigoAccent),
    EXTRACT_PAGES("Extract Pages", "Pick specific pages", Icons.Filled.ContentCopy, Cobalt600),
    DUPLICATE_PAGE("Duplicate Page", "Clone a PDF page", Icons.Filled.FileCopy, IndigoAccent),
    INSERT_BLANK("Insert Blank Page", "Add A4 blank sheet", Icons.Filled.NoteAdd, TealCyan),
    INSERT_FROM_PDF("Insert PDF Pages", "Splice another PDF", Icons.Filled.AddBox, Cobalt600),

    // Conversion
    IMAGES_TO_PDF("Images / JPG / PNG to PDF", "Convert photos to PDF", Icons.Filled.Image, TealCyan),
    PDF_TO_JPG("PDF to JPG", "Export pages as JPG", Icons.Filled.PictureAsPdf, AmberGold),
    PDF_TO_PNG("PDF to PNG", "Export pages as PNG", Icons.Filled.PictureAsPdf, AmberGold),
    PDF_TO_TEXT("PDF to Text", "Extract plain .txt", Icons.Filled.TextFields, IndigoAccent),
    PDF_TO_WORD("PDF to Word (.docx)", "Editable text DOCX", Icons.Filled.Description, Cobalt600),
    PDF_TO_EXCEL("PDF to Excel (.xlsx)", "Extract tables XLSX", Icons.Filled.TableChart, EmeraldSuccess),
    WORD_TO_PDF("Word (.docx) to PDF", "Convert DOCX to PDF", Icons.Filled.Description, CrimsonRed),

    // Security
    ADD_PASSWORD("Lock PDF", "AES-128 password & perms", Icons.Filled.Lock, CrimsonRed),
    REMOVE_PASSWORD("Unlock PDF", "Remove PDF password", Icons.Filled.LockOpen, EmeraldSuccess),
    EDIT_METADATA("Edit Metadata", "Title, author, keywords", Icons.Filled.Info, IndigoAccent),

    // Utilities
    PAGE_NUMBERS("Page Numbers", "Stamp page numbering", Icons.Filled.FormatListNumbered, Cobalt600),
    WATERMARK("Watermark", "Diagonal stamp overlay", Icons.Filled.BrandingWatermark, TealCyan),
    HEADER_FOOTER("Header & Footer", "Add top/bottom text", Icons.Filled.Title, IndigoAccent),
    REPAIR_PDF("Repair PDF", "Rebuild PDF structure", Icons.Filled.Build, AmberGold),

    // Professional P0 Tools
    FORM_FILLER("PDF Form Filler", "AcroForm fields & text", Icons.Filled.DynamicForm, Cobalt600),
    REDACT_PDF("PDF Redaction", "Permanently scrub text", Icons.Filled.VisibilityOff, CrimsonRed),
    BATCH_PROCESS("Batch PDF Tools", "Bulk compress/rotate/rename", Icons.Filled.Workspaces, IndigoAccent),
    CROP_PDF("PDF Page Crop", "Trim margins & ratios", Icons.Filled.Crop, TealCyan),
    FLATTEN_PDF("Flatten PDF", "Lock forms & signatures", Icons.Filled.Layers, EmeraldSuccess),

    // Phase 2 Advanced Professional PDF Tools
    COMPARE_PDF("Compare PDFs", "Side-by-side text diff", Icons.Filled.Compare, IndigoAccent),
    BATES_NUMBERING("Bates Numbering", "Sequential legal stamps", Icons.Filled.Numbers, Cobalt600),
    BOOKLET_PDF("PDF Booklet", "Printable 2-up layout", Icons.Filled.MenuBook, TealCyan),
    ACCESSIBILITY_CHECK("Accessibility Check", "Audit & fix PDF/UA", Icons.Filled.AccessibilityNew, EmeraldSuccess)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfToolsScreen(
    container: SfEditorContainer,
    initialTool: PdfToolId? = null,
    onOpenDocument: (Long) -> Unit,
    onOpenOcr: () -> Unit,
    onOpenAi: () -> Unit,
    onOpenScanner: () -> Unit,
    onOpenEditorForDoc: (Long, Boolean) -> Unit,
    onOpenWatermarkStudio: (Long) -> Unit = {},
    onOpenSecurityWorkspace: (SecurityMetadataTool, Long) -> Unit = { _, _ -> },
    onOpenFormFiller: (Long) -> Unit = {},
    onOpenRedaction: (Long) -> Unit = {},
    onOpenPageCrop: (Long) -> Unit = {},
    onOpenQrScanner: () -> Unit = {},
    onOpenIdCardScanner: () -> Unit = {},
    onOpenComparePdf: () -> Unit = {},
    onOpenAccessibilityChecker: () -> Unit = {},
    onOpenTranslator: () -> Unit = {},
    onOpenHandwritingOcr: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var pendingToolName by rememberSaveable { mutableStateOf<String?>(null) }
    var activeTool by remember { mutableStateOf<PdfToolId?>(null) }
    var pickedPrimaryDoc by remember { mutableStateOf<DocumentEntity?>(null) }
    var pickedMergeDocs by remember { mutableStateOf<List<DocumentEntity>>(emptyList()) }
    var pickedDonorDoc by remember { mutableStateOf<DocumentEntity?>(null) }
    var consumedInitialTool by rememberSaveable(initialTool) { mutableStateOf(false) }

    var isRunning by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var lastOutputDocId by remember { mutableStateOf<Long?>(null) }
    var exportResultSource by remember { mutableStateOf<ExportSource?>(null) }

    // Native Android System File Manager for any single-PDF tool
    val singlePdfPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        val targetTool = pendingToolName?.let { runCatching { PdfToolId.valueOf(it) }.getOrNull() }
        pendingToolName = null
        if (uri != null && targetTool != null) {
            context.takePersistableReadPermissionSafe(uri)
            scope.launch {
                isRunning = true
                errorMessage = null
                try {
                    val doc = container.repository.importFromSafUri(uri)
                    val securityTool = SecurityMetadataTool.fromToolId(targetTool)
                    when {
                        targetTool == PdfToolId.WATERMARK -> {
                            activeTool = null
                            pickedPrimaryDoc = null
                            pickedDonorDoc = null
                            onOpenWatermarkStudio(doc.id)
                        }
                        targetTool == PdfToolId.FORM_FILLER -> {
                            activeTool = null
                            pickedPrimaryDoc = null
                            pickedDonorDoc = null
                            onOpenFormFiller(doc.id)
                        }
                        targetTool == PdfToolId.REDACT_PDF -> {
                            activeTool = null
                            pickedPrimaryDoc = null
                            pickedDonorDoc = null
                            onOpenRedaction(doc.id)
                        }
                        targetTool == PdfToolId.CROP_PDF -> {
                            activeTool = null
                            pickedPrimaryDoc = null
                            pickedDonorDoc = null
                            onOpenPageCrop(doc.id)
                        }
                        securityTool != null -> {
                            activeTool = null
                            pickedPrimaryDoc = null
                            pickedDonorDoc = null
                            onOpenSecurityWorkspace(securityTool, doc.id)
                        }
                        else -> {
                            pickedPrimaryDoc = doc
                            pickedDonorDoc = null
                            activeTool = targetTool
                        }
                    }
                } catch (e: Exception) {
                    errorMessage = e.localizedMessage ?: "Failed to load selected PDF."
                } finally {
                    isRunning = false
                }
            }
        }
    }

    // Native Android System File Manager (Multi-select) for Merge PDF & Batch PDF Processing
    val multiPdfPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        val targetTool = pendingToolName?.let { runCatching { PdfToolId.valueOf(it) }.getOrNull() } ?: activeTool
        pendingToolName = null
        if (uris.isNotEmpty() && (targetTool == PdfToolId.MERGE || targetTool == PdfToolId.BATCH_PROCESS || targetTool == PdfToolId.BATES_NUMBERING)) {
            scope.launch {
                isRunning = true
                errorMessage = null
                try {
                    val imported = uris.map { uri ->
                        context.takePersistableReadPermissionSafe(uri)
                        container.repository.importFromSafUri(uri)
                    }
                    val combined = if (activeTool == targetTool) {
                        (pickedMergeDocs + imported).distinctBy { it.id }
                    } else {
                        imported
                    }
                    pickedMergeDocs = combined
                    activeTool = targetTool
                } catch (e: Exception) {
                    errorMessage = e.localizedMessage ?: "Failed to load selected PDFs."
                } finally {
                    isRunning = false
                }
            }
        }
    }

    // Native Android System File Manager for selecting a 2nd donor PDF (Insert PDF Pages)
    val donorPdfPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            context.takePersistableReadPermissionSafe(uri)
            scope.launch {
                isRunning = true
                errorMessage = null
                try {
                    pickedDonorDoc = container.repository.importFromSafUri(uri)
                } catch (e: Exception) {
                    errorMessage = e.localizedMessage ?: "Failed to load donor PDF."
                } finally {
                    isRunning = false
                }
            }
        }
    }

    // Direct Native Android Photo Picker (with GetMultipleContents fallback) for Images to PDF
    val launchMultiImagePicker = rememberMultiImagePicker(maxItems = 30) { uris ->
        scope.launch {
            isRunning = true
            errorMessage = null
            try {
                val bitmaps = uris.mapNotNull { container.fileManager.decodeSampledBitmapFromUri(it, 1800) }
                require(bitmaps.isNotEmpty()) { "Could not read selected images." }
                val dest = container.fileManager.createUniqueFile(
                    container.fileManager.documentsDir,
                    "Images_to_PDF_${System.currentTimeMillis() % 10000}",
                    "pdf"
                )
                val pages = ImageProcessingEngine.exportBitmapsToPdf(bitmaps, dest)
                bitmaps.forEach { it.recycle() }
                val doc = container.repository.registerLocalFile(dest, dest.name, "application/pdf", pages)
                statusMessage = "Converted ${uris.size} image(s) into ${doc.name}"
                lastOutputDocId = doc.id
                exportResultSource = ExportSource(
                    title = "Images Converted to PDF",
                    summary = "${uris.size} image(s) • $pages page(s) • ${doc.name}",
                    baseName = dest.nameWithoutExtension,
                    files = listOf(dest),
                    sourceKind = ExportSourceKind.PDF,
                    defaultFormat = ExportOutputFormat.PDF,
                    savedDocumentId = doc.id,
                    pageCount = pages
                )
            } catch (e: Exception) {
                errorMessage = e.localizedMessage ?: "Conversion failed."
            } finally {
                isRunning = false
            }
        }
    }

    // SAF Picker for Word (.docx) to PDF
    val docxPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            context.takePersistableReadPermissionSafe(uri)
            scope.launch {
                isRunning = true
                errorMessage = null
                try {
                    val imported = container.fileManager.importUriToDocuments(uri, "docx")
                    val dest = container.fileManager.createUniqueFile(
                        container.fileManager.documentsDir,
                        imported.displayName.substringBeforeLast('.') + "_Converted",
                        "pdf"
                    )
                    val pages = PdfToolkitEngine.wordDocxToPdf(imported.file, dest)
                    val saved = container.repository.registerLocalFile(dest, dest.name, "application/pdf", pages)
                    statusMessage = "Converted Word (.docx) to ${saved.name} ($pages page(s))"
                    lastOutputDocId = saved.id
                    exportResultSource = ExportSource(
                        title = "Word Converted to PDF",
                        summary = "${saved.name} • $pages page(s)",
                        baseName = dest.nameWithoutExtension,
                        files = listOf(dest),
                        sourceKind = ExportSourceKind.PDF,
                        defaultFormat = ExportOutputFormat.PDF,
                        savedDocumentId = saved.id,
                        pageCount = pages
                    )
                } catch (e: Exception) {
                    errorMessage = e.localizedMessage ?: "Could not convert DOCX. Ensure it is a valid .docx file."
                } finally {
                    isRunning = false
                }
            }
        }
    }

    fun launchToolPicker(tool: PdfToolId) {
        // Always clear any previously active dialog, result, or cached PDF before launching system picker
        activeTool = null
        pickedPrimaryDoc = null
        pickedDonorDoc = null
        pickedMergeDocs = emptyList()
        exportResultSource = null
        errorMessage = null
        when (tool) {
            PdfToolId.IMAGES_TO_PDF -> launchMultiImagePicker()
            PdfToolId.WORD_TO_PDF -> {
                docxPickerLauncher.launch(
                    arrayOf("application/vnd.openxmlformats-officedocument.wordprocessingml.document")
                )
            }
            PdfToolId.COMPARE_PDF -> onOpenComparePdf()
            PdfToolId.ACCESSIBILITY_CHECK -> onOpenAccessibilityChecker()
            PdfToolId.MERGE, PdfToolId.BATCH_PROCESS, PdfToolId.BATES_NUMBERING -> {
                pendingToolName = tool.name
                multiPdfPickerLauncher.launch(arrayOf("application/pdf"))
            }
            else -> {
                pendingToolName = tool.name
                singlePdfPickerLauncher.launch(arrayOf("application/pdf"))
            }
        }
    }

    LaunchedEffect(initialTool) {
        if (initialTool != null && !consumedInitialTool) {
            consumedInitialTool = true
            launchToolPicker(initialTool)
        }
    }

    val sections = listOf(
        "Professional PDF Tools" to listOf(
            PdfToolId.FORM_FILLER, PdfToolId.REDACT_PDF, PdfToolId.BATCH_PROCESS,
            PdfToolId.CROP_PDF, PdfToolId.FLATTEN_PDF, PdfToolId.COMPARE_PDF,
            PdfToolId.BATES_NUMBERING, PdfToolId.BOOKLET_PDF, PdfToolId.ACCESSIBILITY_CHECK
        ),
        "PDF Management" to listOf(
            PdfToolId.MERGE, PdfToolId.SPLIT, PdfToolId.COMPRESS, PdfToolId.ROTATE,
            PdfToolId.DELETE_PAGES, PdfToolId.REORDER_PAGES, PdfToolId.EXTRACT_PAGES,
            PdfToolId.DUPLICATE_PAGE, PdfToolId.INSERT_BLANK, PdfToolId.INSERT_FROM_PDF
        ),
        "PDF Conversion" to listOf(
            PdfToolId.IMAGES_TO_PDF, PdfToolId.PDF_TO_JPG, PdfToolId.PDF_TO_PNG,
            PdfToolId.PDF_TO_TEXT, PdfToolId.PDF_TO_WORD, PdfToolId.PDF_TO_EXCEL, PdfToolId.WORD_TO_PDF
        ),
        "PDF Security & Metadata" to listOf(
            PdfToolId.ADD_PASSWORD, PdfToolId.REMOVE_PASSWORD, PdfToolId.EDIT_METADATA
        ),
        "PDF Utilities" to listOf(
            PdfToolId.PAGE_NUMBERS, PdfToolId.WATERMARK, PdfToolId.HEADER_FOOTER, PdfToolId.REPAIR_PDF
        )
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("PDF Toolkit", style = SfScreenHeadingTextStyle, color = sfHeadingColor()) }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (isRunning) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.height(22.dp).width(22.dp), strokeWidth = 2.5.dp)
                            Text("Processing PDF locally on device…", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }

            errorMessage?.let { msg ->
                item { SfStatusBanner(message = msg, isError = true, onDismiss = { errorMessage = null }) }
            }
            statusMessage?.let { msg ->
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SfStatusBanner(message = msg, isError = false, onDismiss = { statusMessage = null })
                        lastOutputDocId?.let { id ->
                            OutlinedButton(
                                onClick = { onOpenDocument(id) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Open Output Document")
                            }
                        }
                    }
                }
            }

            // Quick Smart Suites (OCR, Optional AI, ID Card Scanner, QR & Barcode, Translate, Handwriting) — 3-column grid
            item {
                SfSectionHeader(title = "Smart Suites")
                Spacer(Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PdfToolkitThreeColTile(
                            title = "OCR Scanner",
                            subtitle = "Offline EN & Hindi",
                            icon = Icons.Filled.DocumentScanner,
                            accentColor = TealCyan,
                            testTagName = "tools_open_ocr",
                            onClick = onOpenOcr,
                            modifier = Modifier.weight(1f)
                        )
                        PdfToolkitThreeColTile(
                            title = "AI Assistant",
                            subtitle = "Optional online Gemini",
                            icon = Icons.Filled.AutoAwesome,
                            accentColor = IndigoAccent,
                            testTagName = "tools_open_ai",
                            onClick = onOpenAi,
                            modifier = Modifier.weight(1f)
                        )
                        PdfToolkitThreeColTile(
                            title = "ID Card Scanner",
                            subtitle = "Front & back 1-page",
                            icon = Icons.Filled.Badge,
                            accentColor = Cobalt600,
                            testTagName = "tools_open_id_card",
                            onClick = onOpenIdCardScanner,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PdfToolkitThreeColTile(
                            title = "QR & Barcode",
                            subtitle = "Fast offline scanner",
                            icon = Icons.Filled.QrCodeScanner,
                            accentColor = EmeraldSuccess,
                            testTagName = "tools_open_qr",
                            onClick = onOpenQrScanner,
                            modifier = Modifier.weight(1f)
                        )
                        PdfToolkitThreeColTile(
                            title = "Translate EN ↔ HI",
                            subtitle = "Offline doc translator",
                            icon = Icons.Filled.Translate,
                            accentColor = IndigoAccent,
                            testTagName = "tools_open_translator",
                            onClick = onOpenTranslator,
                            modifier = Modifier.weight(1f)
                        )
                        PdfToolkitThreeColTile(
                            title = "Handwriting OCR",
                            subtitle = "Notes to text & PDF",
                            icon = Icons.Filled.Draw,
                            accentColor = AmberGold,
                            testTagName = "tools_open_handwriting_ocr",
                            onClick = onOpenHandwritingOcr,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            sections.forEach { (sectionTitle, tools) ->
                item {
                    SfSectionHeader(title = sectionTitle)
                }
                val chunked = tools.chunked(3)
                items(chunked) { rowTools ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowTools.forEach { tool ->
                            PdfToolkitThreeColTile(
                                title = tool.title,
                                subtitle = tool.subtitle,
                                icon = tool.icon,
                                accentColor = tool.color,
                                testTagName = "pdf_tool_${tool.name.lowercase()}",
                                onClick = { launchToolPicker(tool) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        repeat(3 - rowTools.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    val currentActiveTool = activeTool
    if (currentActiveTool == PdfToolId.BATCH_PROCESS && pickedMergeDocs.isNotEmpty()) {
        BatchPdfProcessorDialog(
            docs = pickedMergeDocs,
            container = container,
            onAddMorePdfs = {
                pendingToolName = PdfToolId.BATCH_PROCESS.name
                multiPdfPickerLauncher.launch(arrayOf("application/pdf"))
            },
            onReplacePdfs = {
                activeTool = null
                pickedMergeDocs = emptyList()
                pendingToolName = PdfToolId.BATCH_PROCESS.name
                multiPdfPickerLauncher.launch(arrayOf("application/pdf"))
            },
            onDismiss = {
                activeTool = null
                pickedMergeDocs = emptyList()
            },
            onCompleted = { result, summaryText ->
                activeTool = null
                pickedMergeDocs = emptyList()
                statusMessage = summaryText
                lastOutputDocId = result.savedDocumentId
                exportResultSource = result
            }
        )
    }

    if (currentActiveTool == PdfToolId.BATES_NUMBERING && pickedMergeDocs.isNotEmpty()) {
        BatesNumberingDialog(
            fileNames = pickedMergeDocs.map { it.name },
            onDismiss = {
                activeTool = null
                pickedMergeDocs = emptyList()
            },
            onConfirm = { config, mergeIntoSingle ->
                val files = pickedMergeDocs.map { File(it.filePath) }
                activeTool = null
                pickedMergeDocs = emptyList()
                scope.launch {
                    isRunning = true
                    errorMessage = null
                    try {
                        val batesRes = PdfPhase2Engine.applyBatesNumbering(
                            inputFiles = files,
                            config = config,
                            outputDir = container.fileManager.documentsDir,
                            mergeIntoSingleFile = mergeIntoSingle
                        )
                        val registered = batesRes.outputFiles.map { out ->
                            container.repository.registerLocalFile(out, out.name, "application/pdf", batesRes.totalPagesStamped)
                        }
                        val primaryDoc = registered.firstOrNull()
                        statusMessage = "Bates stamped ${batesRes.firstStamp} → ${batesRes.lastStamp} (${batesRes.totalPagesStamped} pages)"
                        lastOutputDocId = primaryDoc?.id
                        exportResultSource = ExportSource(
                            title = "Bates Numbering Applied",
                            summary = "${batesRes.firstStamp} to ${batesRes.lastStamp} • ${batesRes.totalPagesStamped} pages",
                            baseName = primaryDoc?.name?.substringBeforeLast('.') ?: "Bates_Stamped",
                            files = batesRes.outputFiles,
                            sourceKind = ExportSourceKind.PDF,
                            defaultFormat = ExportOutputFormat.PDF,
                            savedDocumentId = primaryDoc?.id,
                            pageCount = batesRes.totalPagesStamped
                        )
                    } catch (e: Exception) {
                        errorMessage = e.localizedMessage ?: "Bates numbering failed."
                    } finally {
                        isRunning = false
                    }
                }
            }
        )
    }

    if (currentActiveTool == PdfToolId.BOOKLET_PDF && pickedPrimaryDoc != null) {
        val doc = pickedPrimaryDoc!!
        BookletCreatorDialog(
            fileName = doc.name,
            pageCount = doc.pageCount.coerceAtLeast(1),
            onDismiss = {
                activeTool = null
                pickedPrimaryDoc = null
            },
            onConfirm = { showFoldGuide ->
                activeTool = null
                pickedPrimaryDoc = null
                scope.launch {
                    isRunning = true
                    errorMessage = null
                    try {
                        val out = container.fileManager.createUniqueFile(
                            container.fileManager.documentsDir,
                            "${doc.name.substringBeforeLast('.')}_Booklet",
                            "pdf"
                        )
                        val spreadCount = PdfPhase2Engine.createPdfBooklet(
                            inputFile = File(doc.filePath),
                            outputFile = out,
                            showCenterFoldGuide = showFoldGuide
                        )
                        val saved = container.repository.registerLocalFile(out, out.name, "application/pdf", spreadCount)
                        statusMessage = "Created printable 2-up booklet (${saved.name}, $spreadCount spreads)"
                        lastOutputDocId = saved.id
                        exportResultSource = ExportSource(
                            title = "Printable PDF Booklet Ready",
                            summary = "${saved.name} • $spreadCount two-up Landscape A4 sheet sides",
                            baseName = out.nameWithoutExtension,
                            files = listOf(out),
                            sourceKind = ExportSourceKind.PDF,
                            defaultFormat = ExportOutputFormat.PDF,
                            savedDocumentId = saved.id,
                            pageCount = spreadCount
                        )
                    } catch (e: Exception) {
                        errorMessage = e.localizedMessage ?: "Booklet creation failed."
                    } finally {
                        isRunning = false
                    }
                }
            }
        )
    }

    val hasPickedFreshPdf = when (currentActiveTool) {
        null,
        PdfToolId.WATERMARK,
        PdfToolId.ADD_PASSWORD,
        PdfToolId.REMOVE_PASSWORD,
        PdfToolId.EDIT_METADATA,
        PdfToolId.FORM_FILLER,
        PdfToolId.REDACT_PDF,
        PdfToolId.CROP_PDF,
        PdfToolId.BATCH_PROCESS,
        PdfToolId.COMPARE_PDF,
        PdfToolId.BATES_NUMBERING,
        PdfToolId.BOOKLET_PDF,
        PdfToolId.ACCESSIBILITY_CHECK -> false
        PdfToolId.MERGE -> pickedMergeDocs.isNotEmpty()
        else -> pickedPrimaryDoc != null
    }
    if (currentActiveTool != null && hasPickedFreshPdf) {
        PdfToolRunnerDialog(
            tool = currentActiveTool,
            pickedDoc = pickedPrimaryDoc,
            pickedMergeDocs = pickedMergeDocs,
            pickedDonorDoc = pickedDonorDoc,
            onChangePrimaryPdf = {
                activeTool = null
                pickedPrimaryDoc = null
                pendingToolName = currentActiveTool.name
                singlePdfPickerLauncher.launch(arrayOf("application/pdf"))
            },
            onAddMoreMergePdfs = {
                pendingToolName = PdfToolId.MERGE.name
                multiPdfPickerLauncher.launch(arrayOf("application/pdf"))
            },
            onReplaceMergePdfs = {
                activeTool = null
                pickedMergeDocs = emptyList()
                pendingToolName = PdfToolId.MERGE.name
                multiPdfPickerLauncher.launch(arrayOf("application/pdf"))
            },
            onPickDonorPdf = {
                donorPdfPickerLauncher.launch(arrayOf("application/pdf"))
            },
            onDismiss = {
                activeTool = null
                pickedPrimaryDoc = null
                pickedMergeDocs = emptyList()
                pickedDonorDoc = null
            },
            onRunTool = { block ->
                activeTool = null
                pickedPrimaryDoc = null
                pickedMergeDocs = emptyList()
                pickedDonorDoc = null
                scope.launch {
                    isRunning = true
                    errorMessage = null
                    statusMessage = null
                    lastOutputDocId = null
                    exportResultSource = null
                    try {
                        val result = block()
                        statusMessage = result.summary
                        lastOutputDocId = result.savedDocumentId
                        exportResultSource = result
                    } catch (e: Exception) {
                        errorMessage = e.localizedMessage ?: "Tool operation failed."
                    } finally {
                        isRunning = false
                    }
                }
            },
            container = container
        )
    }

    exportResultSource?.let { source ->
        InSectionResultExportSheet(
            source = source,
            container = container,
            onDismiss = { exportResultSource = null },
            onOpenInViewer = onOpenDocument
        )
    }
}

@Composable
private fun PdfToolRunnerDialog(
    tool: PdfToolId,
    pickedDoc: DocumentEntity?,
    pickedMergeDocs: List<DocumentEntity>,
    pickedDonorDoc: DocumentEntity?,
    onChangePrimaryPdf: () -> Unit,
    onAddMoreMergePdfs: () -> Unit,
    onReplaceMergePdfs: () -> Unit,
    onPickDonorPdf: () -> Unit,
    container: SfEditorContainer,
    onDismiss: () -> Unit,
    onRunTool: (suspend () -> ExportSource) -> Unit
) {
    var startPageText by remember(pickedDoc?.id) { mutableStateOf("1") }
    var endPageText by remember(pickedDoc?.id) { mutableStateOf((pickedDoc?.pageCount ?: 1).toString()) }
    var pageSpecText by remember(pickedDoc?.id) { mutableStateOf("1") }
    var rotateDeg by remember { mutableIntStateOf(90) }
    var compressionLevel by remember { mutableStateOf(CompressionLevel.MEDIUM) }
    var pageNumberPos by remember { mutableStateOf(PageNumberPosition.BOTTOM_CENTER) }

    var headerText by remember(pickedDoc?.id) { mutableStateOf("") }
    var footerText by remember(pickedDoc?.id) { mutableStateOf("") }
    var deepStaticFlatten by remember(pickedDoc?.id) { mutableStateOf(false) }

    // Graceful edge-case validation based on freshly opened PDF's page count
    val pageCount = pickedDoc?.pageCount ?: 0
    val validationWarning: String? = when (tool) {
        PdfToolId.MERGE -> if (pickedMergeDocs.size < 2) {
            "Select at least 2 PDF files from your device to merge."
        } else null
        PdfToolId.DELETE_PAGES -> when {
            pageCount <= 1 -> "This PDF has only 1 page. Select a PDF with at least 2 pages to delete a page."
            else -> {
                val parsed = PdfToolkitEngine.parsePageSpec(pageSpecText, pageCount).toSet()
                when {
                    parsed.isEmpty() -> "Enter valid page numbers between 1 and $pageCount."
                    parsed.size >= pageCount -> "You cannot delete all $pageCount pages. Leave at least 1 page remaining."
                    else -> null
                }
            }
        }
        PdfToolId.REORDER_PAGES -> when {
            pageCount <= 1 -> "This PDF has only 1 page. Select a multi-page PDF to reorder pages."
            PdfToolkitEngine.parsePageSpec(pageSpecText, pageCount).isEmpty() ->
                "Enter a valid page order using numbers 1 to $pageCount (e.g., 2,1)."
            else -> null
        }
        PdfToolId.SPLIT -> when {
            pageCount <= 1 -> "This PDF has only 1 page. Select a multi-page PDF to split a page range."
            else -> {
                val s = startPageText.toIntOrNull()
                val e = endPageText.toIntOrNull()
                if (s == null || e == null || s < 1 || e < s || e > pageCount) {
                    "Enter a valid range between 1 and $pageCount."
                } else null
            }
        }
        PdfToolId.EXTRACT_PAGES -> {
            if (PdfToolkitEngine.parsePageSpec(pageSpecText, pageCount).isEmpty()) {
                "Enter valid page numbers between 1 and $pageCount."
            } else null
        }
        PdfToolId.DUPLICATE_PAGE -> {
            val p = pageSpecText.toIntOrNull()
            if (p == null || p < 1 || p > pageCount) {
                "Enter a page number between 1 and $pageCount."
            } else null
        }
        else -> null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tool.title) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (tool == PdfToolId.MERGE) {
                    Text(
                        "Selected PDFs (${pickedMergeDocs.size}):",
                        style = MaterialTheme.typography.labelLarge
                    )
                    pickedMergeDocs.forEachIndexed { idx, doc ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "${idx + 1}. ${doc.name} (${doc.pageCount} pg)",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onAddMoreMergePdfs,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("merge_add_more_btn")
                        ) {
                            Text("Add PDFs", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onReplaceMergePdfs,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("merge_change_files_btn")
                        ) {
                            Text("Change Files", maxLines = 1)
                        }
                    }
                } else {
                    pickedDoc?.let { doc ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${doc.name} (${doc.pageCount} pg)",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(
                                    onClick = onChangePrimaryPdf,
                                    modifier = Modifier.testTag("pdf_tool_change_file_btn")
                                ) {
                                    Text("Change File")
                                }
                            }
                        }
                    }
                }

                validationWarning?.let { warning ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = warning,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                if (tool == PdfToolId.MERGE || pickedDoc != null) {

                    // Tool-specific controls
                    when (tool) {
                        PdfToolId.SPLIT -> {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = startPageText,
                                    onValueChange = { startPageText = it },
                                    label = { Text("From Page") },
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = endPageText,
                                    onValueChange = { endPageText = it },
                                    label = { Text("To Page") },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        PdfToolId.DELETE_PAGES -> {
                            OutlinedTextField(
                                value = pageSpecText,
                                onValueChange = { pageSpecText = it },
                                label = { Text("Pages to delete (e.g. 2,4-5)") },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        PdfToolId.EXTRACT_PAGES -> {
                            OutlinedTextField(
                                value = pageSpecText,
                                onValueChange = { pageSpecText = it },
                                label = { Text("Pages to extract (e.g. 1,3-4)") },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        PdfToolId.REORDER_PAGES -> {
                            OutlinedTextField(
                                value = pageSpecText,
                                onValueChange = { pageSpecText = it },
                                label = { Text("New page order (e.g. 2,1,3)") },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        PdfToolId.DUPLICATE_PAGE -> {
                            OutlinedTextField(
                                value = pageSpecText,
                                onValueChange = { pageSpecText = it },
                                label = { Text("Page number to duplicate") },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        PdfToolId.INSERT_BLANK -> {
                            OutlinedTextField(
                                value = pageSpecText,
                                onValueChange = { pageSpecText = it },
                                label = { Text("Insert after page (0 = start)") },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        PdfToolId.INSERT_FROM_PDF -> {
                            pickedDonorDoc?.let { donor ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        "Donor PDF: ${donor.name} (${donor.pageCount} pg)",
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = onPickDonorPdf,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(if (pickedDonorDoc == null) "Pick Donor PDF from Files" else "Change Donor PDF")
                            }
                            OutlinedTextField(
                                value = pageSpecText,
                                onValueChange = { pageSpecText = it },
                                label = { Text("Insert after page (0 = start)") },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        PdfToolId.ROTATE -> {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(90, 180, 270).forEach { deg ->
                                    FilterChip(
                                        selected = rotateDeg == deg,
                                        onClick = { rotateDeg = deg },
                                        label = { Text("${deg}°") }
                                    )
                                }
                            }
                        }
                        PdfToolId.COMPRESS -> {
                            CompressionLevel.entries.forEach { lvl ->
                                FilterChip(
                                    selected = compressionLevel == lvl,
                                    onClick = { compressionLevel = lvl },
                                    label = { Text(lvl.label) }
                                )
                            }
                        }
                        PdfToolId.PDF_TO_WORD -> {
                            Text(
                                "Creates a valid Word (.docx) file preserving extracted paragraphs and page breaks. Complex vector layouts and scanned images without OCR text cannot be reconstructed as editable Word graphics.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        PdfToolId.PDF_TO_EXCEL -> {
                            Text(
                                "Creates a valid Excel (.xlsx) workbook by parsing tabular text rows and column separators. Complex multi-line merged tables may require minor manual cleanup in Excel.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        PdfToolId.PAGE_NUMBERS -> {
                            PageNumberPosition.entries.forEach { pos ->
                                FilterChip(
                                    selected = pageNumberPos == pos,
                                    onClick = { pageNumberPos = pos },
                                    label = { Text(pos.label) }
                                )
                            }
                        }
                        PdfToolId.HEADER_FOOTER -> {
                            OutlinedTextField(
                                value = headerText,
                                onValueChange = { headerText = it },
                                label = { Text("Header Text") },
                                placeholder = { Text("e.g., Document Title") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = footerText,
                                onValueChange = { footerText = it },
                                label = { Text("Footer Text") },
                                placeholder = { Text("e.g., Confidential") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        PdfToolId.REPAIR_PDF -> {
                            Text(
                                "Rebuilds the PDF cross-reference table and object streams into a clean, standards-compliant PDF copy.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        PdfToolId.FLATTEN_PDF -> {
                            Text(
                                "Permanently locks interactive form fields, signatures, and annotations so they cannot be edited or moved.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text("Deep Static Flatten (Image Pages)", style = MaterialTheme.typography.labelLarge)
                                    Text(
                                        "Converts every page into a non-editable static sheet for maximum security.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = deepStaticFlatten,
                                    onCheckedChange = { deepStaticFlatten = it }
                                )
                            }
                        }
                        else -> Unit
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = validationWarning == null && when (tool) {
                    PdfToolId.MERGE -> pickedMergeDocs.size >= 2
                    PdfToolId.INSERT_FROM_PDF -> pickedDoc != null && pickedDonorDoc != null
                    else -> pickedDoc != null
                },
                modifier = Modifier.testTag("pdf_tool_execute_btn"),
                onClick = {
                    onRunTool {
                        val fm = container.fileManager
                        val repo = container.repository

                        if (tool == PdfToolId.MERGE) {
                            val files = pickedMergeDocs.map { File(it.filePath) }
                            val out = fm.createUniqueFile(fm.documentsDir, "Merged_${System.currentTimeMillis() % 10000}", "pdf")
                            val pages = PdfToolkitEngine.mergePdfs(files, out)
                            val saved = repo.registerLocalFile(out, out.name, "application/pdf", pages)
                            return@onRunTool ExportSource(
                                title = "PDFs Merged Successfully",
                                summary = "Merged ${files.size} PDFs • $pages page(s) • ${saved.name}",
                                baseName = out.nameWithoutExtension,
                                files = listOf(out),
                                sourceKind = ExportSourceKind.PDF,
                                defaultFormat = ExportOutputFormat.PDF,
                                savedDocumentId = saved.id,
                                pageCount = pages
                            )
                        }

                        val doc = pickedDoc ?: error("No PDF selected")
                        val srcFile = File(doc.filePath)
                        val stem = doc.name.substringBeforeLast('.')

                        when (tool) {
                            PdfToolId.SPLIT -> {
                                val s = startPageText.toIntOrNull() ?: 1
                                val e = endPageText.toIntOrNull() ?: doc.pageCount
                                val out = fm.createUniqueFile(fm.documentsDir, "${stem}_Split_${s}_${e}", "pdf")
                                val pages = PdfToolkitEngine.splitPdf(srcFile, s, e, out)
                                val saved = repo.registerLocalFile(out, out.name, "application/pdf", pages)
                                ExportSource(
                                    title = "PDF Split Complete",
                                    summary = "Pages $s–$e ($pages page(s)) • ${saved.name}",
                                    baseName = out.nameWithoutExtension,
                                    files = listOf(out),
                                    sourceKind = ExportSourceKind.PDF,
                                    defaultFormat = ExportOutputFormat.PDF,
                                    savedDocumentId = saved.id,
                                    pageCount = pages
                                )
                            }
                            PdfToolId.COMPRESS -> {
                                val out = fm.createUniqueFile(fm.documentsDir, "${stem}_Compressed", "pdf")
                                val (before, after) = PdfToolkitEngine.compressPdf(srcFile, out, compressionLevel)
                                val saved = repo.registerLocalFile(out, out.name, "application/pdf")
                                ExportSource(
                                    title = "PDF Compressed",
                                    summary = "${DocumentFileManager.formatFileSize(before)} -> ${DocumentFileManager.formatFileSize(after)} • ${saved.name}",
                                    baseName = out.nameWithoutExtension,
                                    files = listOf(out),
                                    sourceKind = ExportSourceKind.PDF,
                                    defaultFormat = ExportOutputFormat.PDF,
                                    savedDocumentId = saved.id,
                                    pageCount = saved.pageCount
                                )
                            }
                            PdfToolId.ROTATE -> {
                                val out = fm.createUniqueFile(fm.documentsDir, "${stem}_Rotated", "pdf")
                                val pages = PdfToolkitEngine.rotatePdf(srcFile, rotateDeg, out)
                                val saved = repo.registerLocalFile(out, out.name, "application/pdf", pages)
                                ExportSource(
                                    title = "PDF Rotated (${rotateDeg}°)",
                                    summary = "$pages page(s) rotated • ${saved.name}",
                                    baseName = out.nameWithoutExtension,
                                    files = listOf(out),
                                    sourceKind = ExportSourceKind.PDF,
                                    defaultFormat = ExportOutputFormat.PDF,
                                    savedDocumentId = saved.id,
                                    pageCount = pages
                                )
                            }
                            PdfToolId.DELETE_PAGES -> {
                                val toDel = PdfToolkitEngine.parsePageSpec(pageSpecText, doc.pageCount).toSet()
                                val out = fm.createUniqueFile(fm.documentsDir, "${stem}_Trimmed", "pdf")
                                val pages = PdfToolkitEngine.deletePages(srcFile, toDel, out)
                                val saved = repo.registerLocalFile(out, out.name, "application/pdf", pages)
                                ExportSource(
                                    title = "Pages Deleted",
                                    summary = "Removed ${toDel.size} page(s) • $pages remaining • ${saved.name}",
                                    baseName = out.nameWithoutExtension,
                                    files = listOf(out),
                                    sourceKind = ExportSourceKind.PDF,
                                    defaultFormat = ExportOutputFormat.PDF,
                                    savedDocumentId = saved.id,
                                    pageCount = pages
                                )
                            }
                            PdfToolId.REORDER_PAGES -> {
                                val order = PdfToolkitEngine.parsePageSpec(pageSpecText, doc.pageCount)
                                val out = fm.createUniqueFile(fm.documentsDir, "${stem}_Reordered", "pdf")
                                val pages = PdfToolkitEngine.reorderPages(srcFile, order, out)
                                val saved = repo.registerLocalFile(out, out.name, "application/pdf", pages)
                                ExportSource(
                                    title = "Pages Reordered",
                                    summary = "$pages page(s) • ${saved.name}",
                                    baseName = out.nameWithoutExtension,
                                    files = listOf(out),
                                    sourceKind = ExportSourceKind.PDF,
                                    defaultFormat = ExportOutputFormat.PDF,
                                    savedDocumentId = saved.id,
                                    pageCount = pages
                                )
                            }
                            PdfToolId.EXTRACT_PAGES -> {
                                val list = PdfToolkitEngine.parsePageSpec(pageSpecText, doc.pageCount)
                                val out = fm.createUniqueFile(fm.documentsDir, "${stem}_Extracted", "pdf")
                                val pages = PdfToolkitEngine.extractPages(srcFile, list, out)
                                val saved = repo.registerLocalFile(out, out.name, "application/pdf", pages)
                                ExportSource(
                                    title = "Pages Extracted",
                                    summary = "Extracted $pages page(s) • ${saved.name}",
                                    baseName = out.nameWithoutExtension,
                                    files = listOf(out),
                                    sourceKind = ExportSourceKind.PDF,
                                    defaultFormat = ExportOutputFormat.PDF,
                                    savedDocumentId = saved.id,
                                    pageCount = pages
                                )
                            }
                            PdfToolId.DUPLICATE_PAGE -> {
                                val p = pageSpecText.toIntOrNull() ?: 1
                                val out = fm.createUniqueFile(fm.documentsDir, "${stem}_Duplicated", "pdf")
                                val pages = PdfToolkitEngine.duplicatePage(srcFile, p, out)
                                val saved = repo.registerLocalFile(out, out.name, "application/pdf", pages)
                                ExportSource(
                                    title = "Page Duplicated",
                                    summary = "Duplicated page $p • $pages total page(s) • ${saved.name}",
                                    baseName = out.nameWithoutExtension,
                                    files = listOf(out),
                                    sourceKind = ExportSourceKind.PDF,
                                    defaultFormat = ExportOutputFormat.PDF,
                                    savedDocumentId = saved.id,
                                    pageCount = pages
                                )
                            }
                            PdfToolId.INSERT_BLANK -> {
                                val p = pageSpecText.toIntOrNull() ?: 1
                                val out = fm.createUniqueFile(fm.documentsDir, "${stem}_WithBlank", "pdf")
                                val pages = PdfToolkitEngine.insertBlankPage(srcFile, p, out)
                                val saved = repo.registerLocalFile(out, out.name, "application/pdf", pages)
                                ExportSource(
                                    title = "Blank Page Inserted",
                                    summary = "$pages total page(s) • ${saved.name}",
                                    baseName = out.nameWithoutExtension,
                                    files = listOf(out),
                                    sourceKind = ExportSourceKind.PDF,
                                    defaultFormat = ExportOutputFormat.PDF,
                                    savedDocumentId = saved.id,
                                    pageCount = pages
                                )
                            }
                            PdfToolId.INSERT_FROM_PDF -> {
                                val donor = pickedDonorDoc ?: error("Select a second PDF to insert pages from.")
                                val p = pageSpecText.toIntOrNull() ?: doc.pageCount
                                val out = fm.createUniqueFile(fm.documentsDir, "${stem}_Spliced", "pdf")
                                val pages = PdfToolkitEngine.insertPagesFromPdf(srcFile, File(donor.filePath), p, out)
                                val saved = repo.registerLocalFile(out, out.name, "application/pdf", pages)
                                ExportSource(
                                    title = "PDF Pages Inserted",
                                    summary = "Inserted from ${donor.name} • $pages page(s) • ${saved.name}",
                                    baseName = out.nameWithoutExtension,
                                    files = listOf(out),
                                    sourceKind = ExportSourceKind.PDF,
                                    defaultFormat = ExportOutputFormat.PDF,
                                    savedDocumentId = saved.id,
                                    pageCount = pages
                                )
                            }
                            PdfToolId.PDF_TO_JPG, PdfToolId.PDF_TO_PNG -> {
                                val asPng = tool == PdfToolId.PDF_TO_PNG
                                val imgs = PdfToolkitEngine.pdfToImages(srcFile, fm.documentsDir, stem, asPng)
                                imgs.forEach { imgFile ->
                                    repo.registerLocalFile(
                                        imgFile,
                                        imgFile.name,
                                        if (asPng) "image/png" else "image/jpeg",
                                        1
                                    )
                                }
                                ExportSource(
                                    title = if (asPng) "PDF Converted to PNG" else "PDF Converted to JPEG",
                                    summary = "${imgs.size} page image(s) ready to Save or Share",
                                    baseName = stem,
                                    files = imgs,
                                    sourceKind = ExportSourceKind.IMAGES,
                                    defaultFormat = if (asPng) ExportOutputFormat.PNG else ExportOutputFormat.JPEG,
                                    savedDocumentId = null,
                                    pageCount = imgs.size
                                )
                            }
                            PdfToolId.PDF_TO_TEXT -> {
                                val out = fm.createUniqueFile(fm.documentsDir, stem, "txt")
                                val txt = PdfToolkitEngine.pdfToText(srcFile, out)
                                repo.registerLocalFile(out, out.name, "text/plain", 1)
                                ExportSource(
                                    title = "Text Extracted (.txt)",
                                    summary = "${txt.length} characters • ${out.name}",
                                    baseName = out.nameWithoutExtension,
                                    files = listOf(out),
                                    sourceKind = ExportSourceKind.OTHER_FILE,
                                    defaultFormat = ExportOutputFormat.PDF,
                                    savedDocumentId = null,
                                    pageCount = 1,
                                    nativeMimeType = "text/plain"
                                )
                            }
                            PdfToolId.PDF_TO_WORD -> {
                                val out = fm.createUniqueFile(fm.documentsDir, stem, "docx")
                                val pages = PdfToolkitEngine.pdfToWordDocx(srcFile, out)
                                repo.registerLocalFile(out, out.name, fm.guessMimeType("docx"), pages)
                                ExportSource(
                                    title = "Word Document Ready (.docx)",
                                    summary = "$pages page(s) • ${out.name}",
                                    baseName = out.nameWithoutExtension,
                                    files = listOf(out),
                                    sourceKind = ExportSourceKind.OTHER_FILE,
                                    defaultFormat = ExportOutputFormat.PDF,
                                    savedDocumentId = null,
                                    pageCount = pages,
                                    nativeMimeType = fm.guessMimeType("docx")
                                )
                            }
                            PdfToolId.PDF_TO_EXCEL -> {
                                val out = fm.createUniqueFile(fm.documentsDir, stem, "xlsx")
                                val rows = PdfToolkitEngine.pdfToExcelXlsx(srcFile, out)
                                repo.registerLocalFile(out, out.name, fm.guessMimeType("xlsx"), 1)
                                ExportSource(
                                    title = "Excel Workbook Ready (.xlsx)",
                                    summary = "$rows row(s) extracted • ${out.name}",
                                    baseName = out.nameWithoutExtension,
                                    files = listOf(out),
                                    sourceKind = ExportSourceKind.OTHER_FILE,
                                    defaultFormat = ExportOutputFormat.PDF,
                                    savedDocumentId = null,
                                    pageCount = 1,
                                    nativeMimeType = fm.guessMimeType("xlsx")
                                )
                            }
                            PdfToolId.PAGE_NUMBERS -> {
                                val out = fm.createUniqueFile(fm.documentsDir, "${stem}_Numbered", "pdf")
                                val pages = PdfToolkitEngine.addPageNumbers(srcFile, pageNumberPos, out)
                                val saved = repo.registerLocalFile(out, out.name, "application/pdf", pages)
                                ExportSource(
                                    title = "Page Numbers Added",
                                    summary = "$pages page(s) numbered • ${saved.name}",
                                    baseName = out.nameWithoutExtension,
                                    files = listOf(out),
                                    sourceKind = ExportSourceKind.PDF,
                                    defaultFormat = ExportOutputFormat.PDF,
                                    savedDocumentId = saved.id,
                                    pageCount = pages
                                )
                            }
                            PdfToolId.HEADER_FOOTER -> {
                                val out = fm.createUniqueFile(fm.documentsDir, "${stem}_HeaderFooter", "pdf")
                                val pages = PdfToolkitEngine.addHeaderAndFooter(srcFile, headerText, footerText, out)
                                val saved = repo.registerLocalFile(out, out.name, "application/pdf", pages)
                                ExportSource(
                                    title = "Header & Footer Stamped",
                                    summary = "$pages page(s) • ${saved.name}",
                                    baseName = out.nameWithoutExtension,
                                    files = listOf(out),
                                    sourceKind = ExportSourceKind.PDF,
                                    defaultFormat = ExportOutputFormat.PDF,
                                    savedDocumentId = saved.id,
                                    pageCount = pages
                                )
                            }
                            PdfToolId.REPAIR_PDF -> {
                                val out = fm.createUniqueFile(fm.documentsDir, "${stem}_Repaired", "pdf")
                                val pages = PdfToolkitEngine.repairPdf(srcFile, out)
                                val saved = repo.registerLocalFile(out, out.name, "application/pdf", pages)
                                ExportSource(
                                    title = "PDF Repaired",
                                    summary = "Rebuilt clean structure • $pages page(s) • ${saved.name}",
                                    baseName = out.nameWithoutExtension,
                                    files = listOf(out),
                                    sourceKind = ExportSourceKind.PDF,
                                    defaultFormat = ExportOutputFormat.PDF,
                                    savedDocumentId = saved.id,
                                    pageCount = pages
                                )
                            }
                            PdfToolId.FLATTEN_PDF -> {
                                val out = fm.createUniqueFile(fm.documentsDir, "${stem}_Flattened", "pdf")
                                val pages = PdfProEngine.flattenPdf(inputFile = srcFile, deepRasterize = deepStaticFlatten, outputFile = out)
                                val saved = repo.registerLocalFile(
                                    file = out,
                                    displayName = out.name,
                                    mimeType = "application/pdf",
                                    pageCount = pages,
                                    activityAction = "Flattened"
                                )
                                ExportSource(
                                    title = "PDF Flattened Successfully",
                                    summary = "${if (deepStaticFlatten) "Deep static" else "Form & annotation"} flatten • $pages page(s) • ${saved.name}",
                                    baseName = out.nameWithoutExtension,
                                    files = listOf(out),
                                    sourceKind = ExportSourceKind.PDF,
                                    defaultFormat = ExportOutputFormat.PDF,
                                    savedDocumentId = saved.id,
                                    pageCount = pages
                                )
                            }
                            else -> error("Unsupported tool")
                        }
                    }
                }
            ) { Text("Run Tool") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun PdfToolkitThreeColTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    testTagName: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .testTag(testTagName)
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(accentColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accentColor,
                    modifier = Modifier.size(22.dp)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}


