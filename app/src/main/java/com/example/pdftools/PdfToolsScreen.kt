package com.example.pdftools

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BrandingWatermark
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.FileCopy
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Title
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.SfEditorContainer
import com.example.core.database.DocumentEntity
import com.example.core.storage.DocumentFileManager
import com.example.core.ui.SfSectionHeader
import com.example.core.ui.SfStatusBanner
import com.example.core.ui.SfToolActionTile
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
    REPAIR_PDF("Repair PDF", "Rebuild PDF structure", Icons.Filled.Build, AmberGold)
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
    onOpenEditorForDoc: (Long, Boolean) -> Unit
) {
    val scope = rememberCoroutineScope()
    val allDocs by container.repository.allDocuments.collectAsStateWithLifecycle(initialValue = emptyList())
    val pdfDocs = remember(allDocs) {
        allDocs.filter { it.mimeType.contains("pdf", true) || it.name.endsWith(".pdf", true) }
    }

    var activeTool by remember(initialTool) { mutableStateOf(initialTool) }
    var isRunning by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var lastOutputDocId by remember { mutableStateOf<Long?>(null) }

    // Photo Picker for Images / JPG / PNG to PDF
    val imageToPdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(maxItems = 30)
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                isRunning = true
                errorMessage = null
                try {
                    val bitmaps = uris.mapNotNull { container.fileManager.decodeSampledBitmapFromUri(it, 1800) }
                    require(bitmaps.isNotEmpty()) { "Could not read selected images." }
                    val dest = container.fileManager.createUniqueFile(container.fileManager.documentsDir, "Images_to_PDF_${System.currentTimeMillis() % 10000}", "pdf")
                    val pages = ImageProcessingEngine.exportBitmapsToPdf(bitmaps, dest)
                    bitmaps.forEach { it.recycle() }
                    val doc = container.repository.registerLocalFile(dest, dest.name, "application/pdf", pages)
                    statusMessage = "Converted ${uris.size} image(s) into ${doc.name}"
                    lastOutputDocId = doc.id
                } catch (e: Exception) {
                    errorMessage = e.localizedMessage ?: "Conversion failed."
                } finally {
                    isRunning = false
                }
            }
        }
    }

    // SAF Picker for Word (.docx) to PDF
    val docxPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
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
                } catch (e: Exception) {
                    errorMessage = e.localizedMessage ?: "Could not convert DOCX. Ensure it is a valid .docx file."
                } finally {
                    isRunning = false
                }
            }
        }
    }

    val sections = listOf(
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

            // Quick Smart Suites (OCR, Sign, Scan, Optional AI)
            item {
                SfSectionHeader(title = "Smart Suites")
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SfToolActionTile(
                        title = "OCR Scanner",
                        subtitle = "Offline EN & Hindi",
                        icon = Icons.Filled.DocumentScanner,
                        accentColor = TealCyan,
                        testTagName = "tools_open_ocr",
                        onClick = onOpenOcr,
                        modifier = Modifier.weight(1f)
                    )
                    SfToolActionTile(
                        title = "AI Assistant",
                        subtitle = "Optional online Gemini",
                        icon = Icons.Filled.AutoAwesome,
                        accentColor = IndigoAccent,
                        testTagName = "tools_open_ai",
                        onClick = onOpenAi,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            sections.forEach { (sectionTitle, tools) ->
                item {
                    SfSectionHeader(title = sectionTitle)
                }
                val chunked = tools.chunked(2)
                items(chunked) { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        pair.forEach { tool ->
                            SfToolActionTile(
                                title = tool.title,
                                subtitle = tool.subtitle,
                                icon = tool.icon,
                                accentColor = tool.color,
                                testTagName = "pdf_tool_${tool.name.lowercase()}",
                                onClick = {
                                    when (tool) {
                                        PdfToolId.IMAGES_TO_PDF -> {
                                            imageToPdfLauncher.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        }
                                        PdfToolId.WORD_TO_PDF -> {
                                            docxPickerLauncher.launch(
                                                arrayOf("application/vnd.openxmlformats-officedocument.wordprocessingml.document")
                                            )
                                        }
                                        else -> activeTool = tool
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    activeTool?.let { tool ->
        PdfToolRunnerDialog(
            tool = tool,
            pdfDocs = pdfDocs,
            onDismiss = { activeTool = null },
            onRunTool = { block ->
                activeTool = null
                scope.launch {
                    isRunning = true
                    errorMessage = null
                    statusMessage = null
                    lastOutputDocId = null
                    try {
                        val (msg, outId) = block()
                        statusMessage = msg
                        lastOutputDocId = outId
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
}

@Composable
private fun PdfToolRunnerDialog(
    tool: PdfToolId,
    pdfDocs: List<DocumentEntity>,
    container: SfEditorContainer,
    onDismiss: () -> Unit,
    onRunTool: (suspend () -> Pair<String, Long?>) -> Unit
) {
    var selectedDoc by remember { mutableStateOf(pdfDocs.firstOrNull()) }
    var secondDoc by remember { mutableStateOf(pdfDocs.getOrNull(1)) }
    var selectedMultiIds by remember { mutableStateOf(pdfDocs.take(2).map { it.id }.toSet()) }

    var startPageText by remember { mutableStateOf("1") }
    var endPageText by remember { mutableStateOf("1") }
    var pageSpecText by remember { mutableStateOf("1") }
    var rotateDeg by remember { mutableIntStateOf(90) }
    var compressionLevel by remember { mutableStateOf(CompressionLevel.MEDIUM) }
    var pageNumberPos by remember { mutableStateOf(PageNumberPosition.BOTTOM_CENTER) }

    var passwordInput by remember { mutableStateOf("") }
    var ownerPwdInput by remember { mutableStateOf("") }
    var allowPrint by remember { mutableStateOf(true) }
    var allowCopy by remember { mutableStateOf(false) }
    var allowModify by remember { mutableStateOf(false) }

    var watermarkText by remember { mutableStateOf("CONFIDENTIAL") }
    var headerText by remember { mutableStateOf("SF Editor Document") }
    var footerText by remember { mutableStateOf("Private & Confidential") }

    var metaTitle by remember { mutableStateOf("") }
    var metaAuthor by remember { mutableStateOf("") }
    var metaSubject by remember { mutableStateOf("") }
    var metaKeywords by remember { mutableStateOf("") }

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
                if (pdfDocs.isEmpty()) {
                    Text(
                        "No local PDF documents available yet. Scan a document or import a PDF in the Documents tab first.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                } else {
                    if (tool == PdfToolId.MERGE) {
                        Text("Select 2 or more PDFs to merge:", style = MaterialTheme.typography.labelLarge)
                        pdfDocs.forEach { doc ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedMultiIds = if (doc.id in selectedMultiIds) {
                                            selectedMultiIds - doc.id
                                        } else {
                                            selectedMultiIds + doc.id
                                        }
                                    }
                            ) {
                                Checkbox(
                                    checked = doc.id in selectedMultiIds,
                                    onCheckedChange = { checked ->
                                        selectedMultiIds = if (checked) selectedMultiIds + doc.id else selectedMultiIds - doc.id
                                    }
                                )
                                Text(doc.name, maxLines = 1, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    } else {
                        Text("Select source PDF:", style = MaterialTheme.typography.labelLarge)
                        pdfDocs.take(8).forEach { doc ->
                            val isSel = selectedDoc?.id == doc.id
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSel) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, if (isSel) MaterialTheme.colorScheme.primary else Color.Transparent),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedDoc = doc }
                            ) {
                                Text(
                                    text = "${doc.name} (${doc.pageCount} pg)",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }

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
                            Text("Select donor PDF to insert:", style = MaterialTheme.typography.labelLarge)
                            pdfDocs.filter { it.id != selectedDoc?.id }.take(5).forEach { doc ->
                                val isSel = secondDoc?.id == doc.id
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isSel) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { secondDoc = doc }
                                ) {
                                    Text(doc.name, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(8.dp))
                                }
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
                        PdfToolId.ADD_PASSWORD -> {
                            OutlinedTextField(
                                value = passwordInput,
                                onValueChange = { passwordInput = it },
                                label = { Text("Open Password (Required)") },
                                visualTransformation = PasswordVisualTransformation(),
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = ownerPwdInput,
                                onValueChange = { ownerPwdInput = it },
                                label = { Text("Owner Password (Optional)") },
                                visualTransformation = PasswordVisualTransformation(),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = allowPrint, onCheckedChange = { allowPrint = it })
                                Text("Allow Printing")
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = allowCopy, onCheckedChange = { allowCopy = it })
                                Text("Allow Text Copying")
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = allowModify, onCheckedChange = { allowModify = it })
                                Text("Allow Modifications")
                            }
                        }
                        PdfToolId.REMOVE_PASSWORD -> {
                            OutlinedTextField(
                                value = passwordInput,
                                onValueChange = { passwordInput = it },
                                label = { Text("Current PDF Password") },
                                visualTransformation = PasswordVisualTransformation(),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        PdfToolId.EDIT_METADATA -> {
                            OutlinedTextField(value = metaTitle, onValueChange = { metaTitle = it }, label = { Text("Title") })
                            OutlinedTextField(value = metaAuthor, onValueChange = { metaAuthor = it }, label = { Text("Author") })
                            OutlinedTextField(value = metaSubject, onValueChange = { metaSubject = it }, label = { Text("Subject") })
                            OutlinedTextField(value = metaKeywords, onValueChange = { metaKeywords = it }, label = { Text("Keywords") })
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
                        PdfToolId.WATERMARK -> {
                            OutlinedTextField(
                                value = watermarkText,
                                onValueChange = { watermarkText = it },
                                label = { Text("Watermark Text") },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        PdfToolId.HEADER_FOOTER -> {
                            OutlinedTextField(value = headerText, onValueChange = { headerText = it }, label = { Text("Header Text") })
                            OutlinedTextField(value = footerText, onValueChange = { footerText = it }, label = { Text("Footer Text") })
                        }
                        else -> Unit
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = pdfDocs.isNotEmpty() && (tool != PdfToolId.MERGE || selectedMultiIds.size >= 2),
                modifier = Modifier.testTag("pdf_tool_execute_btn"),
                onClick = {
                    onRunTool {
                        val fm = container.fileManager
                        val repo = container.repository
                        val doc = selectedDoc ?: error("No PDF selected")
                        val srcFile = File(doc.filePath)
                        val stem = doc.name.substringBeforeLast('.')

                        when (tool) {
                            PdfToolId.MERGE -> {
                                val files = pdfDocs.filter { it.id in selectedMultiIds }.map { File(it.filePath) }
                                val out = fm.createUniqueFile(fm.documentsDir, "Merged_${System.currentTimeMillis() % 10000}", "pdf")
                                val pages = PdfToolkitEngine.mergePdfs(files, out)
                                val saved = repo.registerLocalFile(out, out.name, "application/pdf", pages)
                                "Merged ${files.size} PDFs into ${saved.name} ($pages pages)" to saved.id
                            }
                            PdfToolId.SPLIT -> {
                                val s = startPageText.toIntOrNull() ?: 1
                                val e = endPageText.toIntOrNull() ?: doc.pageCount
                                val out = fm.createUniqueFile(fm.documentsDir, "${stem}_Split_${s}_${e}", "pdf")
                                val pages = PdfToolkitEngine.splitPdf(srcFile, s, e, out)
                                val saved = repo.registerLocalFile(out, out.name, "application/pdf", pages)
                                "Split pages $s–$e into ${saved.name}" to saved.id
                            }
                            PdfToolId.COMPRESS -> {
                                val out = fm.createUniqueFile(fm.documentsDir, "${stem}_Compressed", "pdf")
                                val (before, after) = PdfToolkitEngine.compressPdf(srcFile, out, compressionLevel)
                                val saved = repo.registerLocalFile(out, out.name, "application/pdf")
                                "Compressed from ${DocumentFileManager.formatFileSize(before)} to ${DocumentFileManager.formatFileSize(after)}" to saved.id
                            }
                            PdfToolId.ROTATE -> {
                                val out = fm.createUniqueFile(fm.documentsDir, "${stem}_Rotated", "pdf")
                                val pages = PdfToolkitEngine.rotatePdf(srcFile, rotateDeg, out)
                                val saved = repo.registerLocalFile(out, out.name, "application/pdf", pages)
                                "Rotated all pages by ${rotateDeg}° -> ${saved.name}" to saved.id
                            }
                            PdfToolId.DELETE_PAGES -> {
                                val toDel = PdfToolkitEngine.parsePageSpec(pageSpecText, doc.pageCount).toSet()
                                val out = fm.createUniqueFile(fm.documentsDir, "${stem}_Trimmed", "pdf")
                                val pages = PdfToolkitEngine.deletePages(srcFile, toDel, out)
                                val saved = repo.registerLocalFile(out, out.name, "application/pdf", pages)
                                "Deleted ${toDel.size} page(s) -> ${saved.name} ($pages remaining)" to saved.id
                            }
                            PdfToolId.REORDER_PAGES -> {
                                val order = PdfToolkitEngine.parsePageSpec(pageSpecText, doc.pageCount)
                                val out = fm.createUniqueFile(fm.documentsDir, "${stem}_Reordered", "pdf")
                                val pages = PdfToolkitEngine.reorderPages(srcFile, order, out)
                                val saved = repo.registerLocalFile(out, out.name, "application/pdf", pages)
                                "Reordered PDF saved as ${saved.name}" to saved.id
                            }
                            PdfToolId.EXTRACT_PAGES -> {
                                val list = PdfToolkitEngine.parsePageSpec(pageSpecText, doc.pageCount)
                                val out = fm.createUniqueFile(fm.documentsDir, "${stem}_Extracted", "pdf")
                                val pages = PdfToolkitEngine.extractPages(srcFile, list, out)
                                val saved = repo.registerLocalFile(out, out.name, "application/pdf", pages)
                                "Extracted $pages page(s) into ${saved.name}" to saved.id
                            }
                            PdfToolId.DUPLICATE_PAGE -> {
                                val p = pageSpecText.toIntOrNull() ?: 1
                                val out = fm.createUniqueFile(fm.documentsDir, "${stem}_Duplicated", "pdf")
                                val pages = PdfToolkitEngine.duplicatePage(srcFile, p, out)
                                val saved = repo.registerLocalFile(out, out.name, "application/pdf", pages)
                                "Duplicated page $p -> ${saved.name} ($pages pages)" to saved.id
                            }
                            PdfToolId.INSERT_BLANK -> {
                                val p = pageSpecText.toIntOrNull() ?: 1
                                val out = fm.createUniqueFile(fm.documentsDir, "${stem}_WithBlank", "pdf")
                                val pages = PdfToolkitEngine.insertBlankPage(srcFile, p, out)
                                val saved = repo.registerLocalFile(out, out.name, "application/pdf", pages)
                                "Inserted blank A4 page -> ${saved.name} ($pages pages)" to saved.id
                            }
                            PdfToolId.INSERT_FROM_PDF -> {
                                val donor = secondDoc ?: error("Select a second PDF to insert pages from.")
                                val p = pageSpecText.toIntOrNull() ?: doc.pageCount
                                val out = fm.createUniqueFile(fm.documentsDir, "${stem}_Spliced", "pdf")
                                val pages = PdfToolkitEngine.insertPagesFromPdf(srcFile, File(donor.filePath), p, out)
                                val saved = repo.registerLocalFile(out, out.name, "application/pdf", pages)
                                "Inserted pages from ${donor.name} -> ${saved.name} ($pages pages)" to saved.id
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
                                "Exported ${imgs.size} ${if (asPng) "PNG" else "JPG"} image(s) to Documents" to null
                            }
                            PdfToolId.PDF_TO_TEXT -> {
                                val out = fm.createUniqueFile(fm.documentsDir, stem, "txt")
                                val txt = PdfToolkitEngine.pdfToText(srcFile, out)
                                repo.registerLocalFile(out, out.name, "text/plain", 1)
                                "Extracted ${txt.length} chars to ${out.name}" to null
                            }
                            PdfToolId.PDF_TO_WORD -> {
                                val out = fm.createUniqueFile(fm.documentsDir, stem, "docx")
                                val pages = PdfToolkitEngine.pdfToWordDocx(srcFile, out)
                                repo.registerLocalFile(out, out.name, fm.guessMimeType("docx"), pages)
                                "Created Word document ${out.name} ($pages page(s))" to null
                            }
                            PdfToolId.PDF_TO_EXCEL -> {
                                val out = fm.createUniqueFile(fm.documentsDir, stem, "xlsx")
                                val rows = PdfToolkitEngine.pdfToExcelXlsx(srcFile, out)
                                repo.registerLocalFile(out, out.name, fm.guessMimeType("xlsx"), 1)
                                "Created Excel workbook ${out.name} ($rows row(s))" to null
                            }
                            PdfToolId.ADD_PASSWORD -> {
                                val out = fm.createUniqueFile(fm.documentsDir, "${stem}_Protected", "pdf")
                                PdfToolkitEngine.addPasswordProtection(srcFile, passwordInput, ownerPwdInput, allowPrint, allowCopy, allowModify, out)
                                val saved = repo.registerLocalFile(out, out.name, "application/pdf", doc.pageCount)
                                "AES-128 password protection applied -> ${saved.name}" to saved.id
                            }
                            PdfToolId.REMOVE_PASSWORD -> {
                                val out = fm.createUniqueFile(fm.documentsDir, "${stem}_Unlocked", "pdf")
                                PdfToolkitEngine.removePasswordProtection(srcFile, passwordInput, out)
                                val saved = repo.registerLocalFile(out, out.name, "application/pdf")
                                "Password removed -> ${saved.name}" to saved.id
                            }
                            PdfToolId.EDIT_METADATA -> {
                                val out = fm.createUniqueFile(fm.documentsDir, "${stem}_Meta", "pdf")
                                PdfToolkitEngine.updateMetadata(srcFile, metaTitle, metaAuthor, metaSubject, metaKeywords, out)
                                val saved = repo.registerLocalFile(out, out.name, "application/pdf", doc.pageCount)
                                "Metadata updated -> ${saved.name}" to saved.id
                            }
                            PdfToolId.PAGE_NUMBERS -> {
                                val out = fm.createUniqueFile(fm.documentsDir, "${stem}_Numbered", "pdf")
                                val pages = PdfToolkitEngine.addPageNumbers(srcFile, pageNumberPos, out)
                                val saved = repo.registerLocalFile(out, out.name, "application/pdf", pages)
                                "Stamped page numbers on $pages page(s) -> ${saved.name}" to saved.id
                            }
                            PdfToolId.WATERMARK -> {
                                val out = fm.createUniqueFile(fm.documentsDir, "${stem}_Watermarked", "pdf")
                                val pages = PdfToolkitEngine.addWatermark(srcFile, watermarkText, 0.25f, out)
                                val saved = repo.registerLocalFile(out, out.name, "application/pdf", pages)
                                "Watermark applied to $pages page(s) -> ${saved.name}" to saved.id
                            }
                            PdfToolId.HEADER_FOOTER -> {
                                val out = fm.createUniqueFile(fm.documentsDir, "${stem}_HeaderFooter", "pdf")
                                val pages = PdfToolkitEngine.addHeaderAndFooter(srcFile, headerText, footerText, out)
                                val saved = repo.registerLocalFile(out, out.name, "application/pdf", pages)
                                "Header & footer stamped -> ${saved.name}" to saved.id
                            }
                            PdfToolId.REPAIR_PDF -> {
                                val out = fm.createUniqueFile(fm.documentsDir, "${stem}_Repaired", "pdf")
                                val pages = PdfToolkitEngine.repairPdf(srcFile, out)
                                val saved = repo.registerLocalFile(out, out.name, "application/pdf", pages)
                                "Rebuilt clean PDF cross-reference table -> ${saved.name} ($pages page(s))" to saved.id
                            }
                            else -> "Done" to null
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
