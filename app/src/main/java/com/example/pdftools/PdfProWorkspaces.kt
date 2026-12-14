package com.example.pdftools

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.SfEditorContainer
import com.example.core.database.DocumentEntity
import com.example.core.storage.ExportOutputFormat
import com.example.core.storage.ExportSource
import com.example.core.storage.ExportSourceKind
import com.example.core.ui.InSectionResultExportSheet
import com.example.core.ui.SfStatusBanner
import com.example.core.ui.takePersistableReadPermissionSafe
import com.example.ui.theme.CrimsonRed
import kotlinx.coroutines.launch
import java.io.File

// =========================================================================
// 1. PDF FORM FILLER WORKSPACE (Interactive AcroForm + Free-Text / Sign)
// =========================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfFormFillerScreen(
    initialDocumentId: Long,
    container: SfEditorContainer,
    onBack: () -> Unit,
    onOpenReader: (Long) -> Unit,
    onOpenSignEditor: (Long) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var currentDoc by remember { mutableStateOf<DocumentEntity?>(null) }
    var detectedFields by remember { mutableStateOf<List<PdfFormFieldItem>>(emptyList()) }
    val textFieldValues = remember { mutableStateMapOf<String, String>() }
    val checkboxValues = remember { mutableStateMapOf<String, Boolean>() }
    val freeTexts = remember { mutableStateListOf<FreeFormTextPlacement>() }

    var activeTab by remember { mutableIntStateOf(0) } // 0 = Interactive Fields, 1 = Add Text on Page
    var pageIndex by remember { mutableIntStateOf(0) }
    var totalPages by remember { mutableIntStateOf(1) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var flattenOnSave by remember { mutableStateOf(false) }

    var newFreeText by remember { mutableStateOf("") }
    var newFreeX by remember { mutableFloatStateOf(0.18f) }
    var newFreeY by remember { mutableFloatStateOf(0.28f) }

    var isLoading by remember { mutableStateOf(true) }
    var isSaving by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var exportSource by remember { mutableStateOf<ExportSource?>(null) }

    fun loadDoc(doc: DocumentEntity) {
        scope.launch {
            isLoading = true
            errorMessage = null
            currentDoc = doc
            pageIndex = 0
            textFieldValues.clear()
            checkboxValues.clear()
            freeTexts.clear()
            try {
                val file = File(doc.filePath)
                val fields = PdfProEngine.inspectFormFields(file)
                detectedFields = fields
                fields.forEach { f ->
                    if (f.type == PdfFormFieldType.CHECKBOX) {
                        checkboxValues[f.fullyQualifiedName] = f.isChecked
                    } else {
                        textFieldValues[f.fullyQualifiedName] = f.value
                    }
                }
                if (fields.isEmpty()) {
                    activeTab = 1
                    statusMessage = "No interactive AcroForm fields detected — add text fields or signatures directly on any page."
                } else {
                    activeTab = 0
                    statusMessage = "Detected ${fields.size} interactive PDF form field(s)."
                }
                val (bmp, total) = PdfProEngine.renderPdfPagePreview(file, 0, 900)
                previewBitmap = bmp
                totalPages = total.coerceAtLeast(1)
            } catch (e: Exception) {
                errorMessage = e.localizedMessage ?: "Failed to inspect PDF form."
            } finally {
                isLoading = false
            }
        }
    }

    LaunchedEffect(initialDocumentId) {
        val doc = container.repository.getDocumentById(initialDocumentId)
        if (doc != null) loadDoc(doc) else {
            isLoading = false
            errorMessage = "PDF document not found."
        }
    }

    LaunchedEffect(currentDoc?.id, pageIndex) {
        val doc = currentDoc ?: return@LaunchedEffect
        runCatching {
            val (bmp, total) = PdfProEngine.renderPdfPagePreview(File(doc.filePath), pageIndex, 900)
            previewBitmap = bmp
            totalPages = total.coerceAtLeast(1)
        }
    }

    val changePdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            context.takePersistableReadPermissionSafe(uri)
            scope.launch {
                runCatching { container.repository.importFromSafUri(uri) }
                    .onSuccess { loadDoc(it) }
                    .onFailure { errorMessage = it.localizedMessage }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("PDF Form Filler", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            text = currentDoc?.name ?: "Select PDF",
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("form_filler_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { changePdfPicker.launch(arrayOf("application/pdf")) },
                        modifier = Modifier.testTag("form_filler_change_file")
                    ) {
                        Icon(Icons.Filled.FolderOpen, contentDescription = "Change PDF file")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding()
        ) {
            errorMessage?.let {
                Box(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    SfStatusBanner(message = it, isError = true, onDismiss = { errorMessage = null })
                }
            }
            statusMessage?.let {
                Box(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    SfStatusBanner(message = it, isError = false, onDismiss = { statusMessage = null })
                }
            }

            TabRow(selectedTabIndex = activeTab) {
                Tab(
                    selected = activeTab == 0,
                    onClick = { activeTab = 0 },
                    text = { Text("Form Fields (${detectedFields.size})") }
                )
                Tab(
                    selected = activeTab == 1,
                    onClick = { activeTab = 1 },
                    text = { Text("Add Text & Sign (${freeTexts.size})") }
                )
            }

            if (isLoading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (activeTab == 0) {
                        if (detectedFields.isEmpty()) {
                            item {
                                Card(
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                ) {
                                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("Flat PDF Form Detected", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Text(
                                            "This PDF has no embedded AcroForm metadata. Switch to the \"Add Text & Sign\" tab to place text or electronic signatures anywhere on the page.",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                        Button(onClick = { activeTab = 1 }) { Text("Switch to Add Text & Sign") }
                                    }
                                }
                            }
                        } else {
                            items(detectedFields, key = { it.fullyQualifiedName }) { field ->
                                Card(
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                ) {
                                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        when (field.type) {
                                            PdfFormFieldType.TEXT -> {
                                                OutlinedTextField(
                                                    value = textFieldValues[field.fullyQualifiedName] ?: "",
                                                    onValueChange = { textFieldValues[field.fullyQualifiedName] = it },
                                                    label = { Text(field.label) },
                                                    enabled = !field.readOnly,
                                                    modifier = Modifier.fillMaxWidth()
                                                )
                                            }
                                            PdfFormFieldType.CHECKBOX -> {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Checkbox(
                                                        checked = checkboxValues[field.fullyQualifiedName] ?: false,
                                                        onCheckedChange = { checkboxValues[field.fullyQualifiedName] = it },
                                                        enabled = !field.readOnly
                                                    )
                                                    Text(field.label, style = MaterialTheme.typography.bodyMedium)
                                                }
                                            }
                                            PdfFormFieldType.RADIO, PdfFormFieldType.CHOICE -> {
                                                Text(field.label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                                if (field.options.isNotEmpty()) {
                                                    field.options.forEach { opt ->
                                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                                            RadioButton(
                                                                selected = (textFieldValues[field.fullyQualifiedName] == opt),
                                                                onClick = { textFieldValues[field.fullyQualifiedName] = opt },
                                                                enabled = !field.readOnly
                                                            )
                                                            Text(opt, style = MaterialTheme.typography.bodySmall)
                                                        }
                                                    }
                                                } else {
                                                    OutlinedTextField(
                                                        value = textFieldValues[field.fullyQualifiedName] ?: "",
                                                        onValueChange = { textFieldValues[field.fullyQualifiedName] = it },
                                                        label = { Text("Value") },
                                                        modifier = Modifier.fillMaxWidth()
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        // Tab 1: Visual Page Preview + Free-Text Placement + Direct Signature Editor Jump
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Page ${pageIndex + 1} of $totalPages", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                Row {
                                    IconButton(onClick = { if (pageIndex > 0) pageIndex-- }, enabled = pageIndex > 0) {
                                        Icon(Icons.Filled.ChevronLeft, contentDescription = "Previous page")
                                    }
                                    IconButton(onClick = { if (pageIndex < totalPages - 1) pageIndex++ }, enabled = pageIndex < totalPages - 1) {
                                        Icon(Icons.Filled.ChevronRight, contentDescription = "Next page")
                                    }
                                }
                            }
                        }
                        item {
                            previewBitmap?.let { bmp ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(bmp.width.toFloat() / bmp.height.coerceAtLeast(1))
                                ) {
                                    Box(Modifier.fillMaxSize()) {
                                        Image(
                                            bitmap = bmp.asImageBitmap(),
                                            contentDescription = "PDF page preview",
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.FillBounds
                                        )
                                        Canvas(Modifier.fillMaxSize()) {
                                            // Marker for next text placement
                                            drawCircle(
                                                color = Color(0xFF7C3AED),
                                                radius = 10f,
                                                center = Offset(newFreeX * size.width, newFreeY * size.height)
                                            )
                                            freeTexts.filter { it.pageIndex == pageIndex }.forEach { item ->
                                                drawCircle(
                                                    color = Color(0xFF10B981),
                                                    radius = 8f,
                                                    center = Offset(item.xFraction * size.width, item.yFraction * size.height)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        item {
                            OutlinedTextField(
                                value = newFreeText,
                                onValueChange = { newFreeText = it },
                                label = { Text("Text to fill on Page ${pageIndex + 1}") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("form_free_text_input")
                            )
                            Spacer(Modifier.height(6.dp))
                            Text("Horizontal Position: ${(newFreeX * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
                            Slider(value = newFreeX, onValueChange = { newFreeX = it }, valueRange = 0.05f..0.85f)
                            Text("Vertical Position: ${(newFreeY * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
                            Slider(value = newFreeY, onValueChange = { newFreeY = it }, valueRange = 0.06f..0.94f)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Button(
                                    onClick = {
                                        if (newFreeText.isNotBlank()) {
                                            freeTexts.add(FreeFormTextPlacement(pageIndex, newFreeText.trim(), newFreeX, newFreeY))
                                            newFreeText = ""
                                            statusMessage = "Added text placement on Page ${pageIndex + 1}"
                                        }
                                    },
                                    enabled = newFreeText.isNotBlank(),
                                    modifier = Modifier.weight(1f).testTag("form_add_text_btn")
                                ) {
                                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Place Text")
                                }
                                currentDoc?.let { doc ->
                                    OutlinedButton(
                                        onClick = { onOpenSignEditor(doc.id) },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Add Signature")
                                    }
                                }
                            }
                        }
                        items(freeTexts) { placed ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Pg ${placed.pageIndex + 1}: \"${placed.text}\"", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                    IconButton(onClick = { freeTexts.remove(placed) }, modifier = Modifier.size(28.dp)) {
                                        Icon(Icons.Filled.DeleteSweep, contentDescription = "Remove text", modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                // Bottom Save Bar
                Surface(tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Flatten fields permanently on save", style = MaterialTheme.typography.bodySmall)
                            Switch(checked = flattenOnSave, onCheckedChange = { flattenOnSave = it })
                        }
                        Button(
                            onClick = {
                                val doc = currentDoc ?: return@Button
                                scope.launch {
                                    isSaving = true
                                    errorMessage = null
                                    try {
                                        val dest = container.fileManager.createUniqueFile(
                                            container.fileManager.documentsDir,
                                            "${doc.name.substringBeforeLast('.')}_Filled",
                                            "pdf"
                                        )
                                        val pages = PdfProEngine.fillPdfForm(
                                            inputFile = File(doc.filePath),
                                            textValues = textFieldValues.toMap(),
                                            checkboxValues = checkboxValues.toMap(),
                                            freeTexts = freeTexts.toList(),
                                            flattenAfterFill = flattenOnSave,
                                            outputFile = dest
                                        )
                                        val saved = container.repository.registerLocalFile(
                                            file = dest,
                                            displayName = dest.name,
                                            mimeType = "application/pdf",
                                            pageCount = pages,
                                            activityAction = "Form Filled"
                                        )
                                        exportSource = ExportSource(
                                            title = "Filled PDF Form Ready",
                                            summary = "${saved.name} • $pages page(s)",
                                            baseName = dest.nameWithoutExtension,
                                            files = listOf(dest),
                                            sourceKind = ExportSourceKind.PDF,
                                            defaultFormat = ExportOutputFormat.PDF,
                                            savedDocumentId = saved.id,
                                            pageCount = pages
                                        )
                                    } catch (e: Exception) {
                                        errorMessage = e.localizedMessage ?: "Failed to save filled form."
                                    } finally {
                                        isSaving = false
                                    }
                                }
                            },
                            enabled = !isSaving && currentDoc != null,
                            modifier = Modifier.fillMaxWidth().testTag("form_filler_save_btn")
                        ) {
                            if (isSaving) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                            } else {
                                Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Save Filled PDF")
                            }
                        }
                    }
                }
            }
        }
    }

    exportSource?.let { src ->
        InSectionResultExportSheet(
            source = src,
            container = container,
            onDismiss = { exportSource = null },
            onOpenInViewer = { id ->
                exportSource = null
                onOpenReader(id)
            }
        )
    }
}

// =========================================================================
// 2. ADVANCED PERMANENT PDF REDACTION WORKSPACE
// =========================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfRedactionScreen(
    initialDocumentId: Long,
    container: SfEditorContainer,
    onBack: () -> Unit,
    onOpenReader: (Long) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var currentDoc by remember { mutableStateOf<DocumentEntity?>(null) }
    var pageIndex by remember { mutableIntStateOf(0) }
    var totalPages by remember { mutableIntStateOf(1) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }

    val redactionsByPage = remember { mutableStateMapOf<Int, List<NormalizedRect>>() }
    var activeDragStart by remember { mutableStateOf<Offset?>(null) }
    var activeDragCurrent by remember { mutableStateOf<Offset?>(null) }
    var keywordQuery by remember { mutableStateOf("") }
    val scrubbedKeywords = remember { mutableStateListOf<String>() }

    var isProcessing by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var exportSource by remember { mutableStateOf<ExportSource?>(null) }

    fun loadDoc(doc: DocumentEntity) {
        currentDoc = doc
        pageIndex = 0
        redactionsByPage.clear()
        scrubbedKeywords.clear()
        statusMessage = "Drag across sensitive areas or search text below to permanently strip content."
    }

    LaunchedEffect(initialDocumentId) {
        val doc = container.repository.getDocumentById(initialDocumentId)
        if (doc != null) loadDoc(doc) else errorMessage = "PDF document not found."
    }

    LaunchedEffect(currentDoc?.id, pageIndex) {
        val doc = currentDoc ?: return@LaunchedEffect
        runCatching {
            val (bmp, total) = PdfProEngine.renderPdfPagePreview(File(doc.filePath), pageIndex, 1000)
            previewBitmap = bmp
            totalPages = total.coerceAtLeast(1)
        }.onFailure { errorMessage = it.localizedMessage }
    }

    val changePdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            context.takePersistableReadPermissionSafe(uri)
            scope.launch {
                runCatching { container.repository.importFromSafUri(uri) }
                    .onSuccess { loadDoc(it) }
                    .onFailure { errorMessage = it.localizedMessage }
            }
        }
    }

    val totalMarkedCount = redactionsByPage.values.sumOf { it.size }
    val currentPageRects = redactionsByPage[pageIndex].orEmpty()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Permanent PDF Redaction", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            text = currentDoc?.name ?: "Select PDF",
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("redact_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            if (currentPageRects.isNotEmpty()) {
                                redactionsByPage[pageIndex] = currentPageRects.dropLast(1)
                            }
                        },
                        enabled = currentPageRects.isNotEmpty()
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo last redaction box")
                    }
                    IconButton(
                        onClick = { changePdfPicker.launch(arrayOf("application/pdf")) },
                        modifier = Modifier.testTag("redact_change_file")
                    ) {
                        Icon(Icons.Filled.FolderOpen, contentDescription = "Change PDF")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            errorMessage?.let { SfStatusBanner(message = it, isError = true, onDismiss = { errorMessage = null }) }
            statusMessage?.let { SfStatusBanner(message = it, isError = false, onDismiss = { statusMessage = null }) }

            // Keyword Auto-Redact Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = keywordQuery,
                    onValueChange = { keywordQuery = it },
                    placeholder = { Text("Find & mark text (e.g. PAN, phone, name)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("redact_keyword_input")
                )
                Button(
                    onClick = {
                        val doc = currentDoc ?: return@Button
                        val kw = keywordQuery.trim()
                        if (kw.isEmpty()) return@Button
                        scope.launch {
                            isProcessing = true
                            try {
                                val hits = PdfProEngine.findTextRedactionBoxes(File(doc.filePath), kw)
                                if (hits.isEmpty()) {
                                    statusMessage = "No selectable text matched \"$kw\" (drag directly on scanned pages)."
                                } else {
                                    var added = 0
                                    hits.forEach { (pg, list) ->
                                        val existing = redactionsByPage[pg].orEmpty()
                                        redactionsByPage[pg] = existing + list
                                        added += list.size
                                    }
                                    scrubbedKeywords.add(kw)
                                    val firstHitPage = hits.keys.minOrNull()
                                    if (firstHitPage != null) pageIndex = firstHitPage
                                    statusMessage = "Marked $added match(es) of \"$kw\" across ${hits.size} page(s)."
                                    keywordQuery = ""
                                }
                            } catch (e: Exception) {
                                errorMessage = e.localizedMessage
                            } finally {
                                isProcessing = false
                            }
                        }
                    },
                    enabled = !isProcessing && keywordQuery.isNotBlank(),
                    modifier = Modifier.testTag("redact_find_btn")
                ) {
                    Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            }

            // Page switcher
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Icons.Filled.Shield, contentDescription = null, tint = CrimsonRed, modifier = Modifier.size(16.dp))
                    Text(
                        text = "Strips hidden text permanently • $totalMarkedCount marked",
                        style = MaterialTheme.typography.labelSmall,
                        color = CrimsonRed,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { if (pageIndex > 0) pageIndex-- }, enabled = pageIndex > 0, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Filled.ChevronLeft, contentDescription = "Previous page")
                    }
                    Text("${pageIndex + 1}/$totalPages", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    IconButton(onClick = { if (pageIndex < totalPages - 1) pageIndex++ }, enabled = pageIndex < totalPages - 1, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Filled.ChevronRight, contentDescription = "Next page")
                    }
                }
            }

            // Interactive Drag-to-Redact Page Canvas
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(Color(0xFF1F1D2B), RoundedCornerShape(14.dp))
                    .padding(10.dp),
                contentAlignment = Alignment.Center
            ) {
                val bmp = previewBitmap
                if (bmp != null) {
                    val aspect = bmp.width.toFloat() / bmp.height.coerceAtLeast(1)
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        shadowElevation = 4.dp,
                        modifier = Modifier.aspectRatio(aspect)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(pageIndex) {
                                    detectDragGestures(
                                        onDragStart = { start ->
                                            activeDragStart = start
                                            activeDragCurrent = start
                                        },
                                        onDrag = { change, _ ->
                                            change.consume()
                                            activeDragCurrent = change.position
                                        },
                                        onDragEnd = {
                                            val s = activeDragStart
                                            val e = activeDragCurrent
                                            if (s != null && e != null && size.width > 0 && size.height > 0) {
                                                val rect = NormalizedRect(
                                                    left = s.x / size.width,
                                                    top = s.y / size.height,
                                                    right = e.x / size.width,
                                                    bottom = e.y / size.height
                                                ).normalized()
                                                if (rect.width > 0.015f && rect.height > 0.012f) {
                                                    val existing = redactionsByPage[pageIndex].orEmpty()
                                                    redactionsByPage[pageIndex] = existing + rect
                                                }
                                            }
                                            activeDragStart = null
                                            activeDragCurrent = null
                                        },
                                        onDragCancel = {
                                            activeDragStart = null
                                            activeDragCurrent = null
                                        }
                                    )
                                }
                        ) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Redactable PDF page ${pageIndex + 1}",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.FillBounds
                            )
                            Canvas(Modifier.fillMaxSize()) {
                                currentPageRects.forEach { r ->
                                    drawRect(
                                        color = Color.Black.copy(alpha = 0.88f),
                                        topLeft = Offset(r.left * size.width, r.top * size.height),
                                        size = Size(r.width * size.width, r.height * size.height)
                                    )
                                    drawRect(
                                        color = Color(0xFFEF4444),
                                        topLeft = Offset(r.left * size.width, r.top * size.height),
                                        size = Size(r.width * size.width, r.height * size.height),
                                        style = Stroke(width = 2.dp.toPx())
                                    )
                                }
                                val s = activeDragStart
                                val e = activeDragCurrent
                                if (s != null && e != null) {
                                    val tl = Offset(minOf(s.x, e.x), minOf(s.y, e.y))
                                    val sz = Size(kotlin.math.abs(e.x - s.x), kotlin.math.abs(e.y - s.y))
                                    drawRect(color = Color.Black.copy(alpha = 0.65f), topLeft = tl, size = sz)
                                    drawRect(color = Color(0xFFF59E0B), topLeft = tl, size = sz, style = Stroke(width = 2.dp.toPx()))
                                }
                            }
                        }
                    }
                } else {
                    CircularProgressIndicator()
                }
            }

            // Bottom Apply Permanent Redaction Button
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = { redactionsByPage.clear() },
                    enabled = totalMarkedCount > 0 && !isProcessing,
                    modifier = Modifier.weight(0.42f)
                ) {
                    Text("Clear All")
                }
                Button(
                    onClick = {
                        val doc = currentDoc ?: return@Button
                        scope.launch {
                            isProcessing = true
                            errorMessage = null
                            try {
                                val dest = container.fileManager.createUniqueFile(
                                    container.fileManager.documentsDir,
                                    "${doc.name.substringBeforeLast('.')}_Redacted",
                                    "pdf"
                                )
                                val pages = PdfProEngine.applyPermanentRedaction(
                                    inputFile = File(doc.filePath),
                                    redactionsByPage = redactionsByPage.toMap(),
                                    scrubKeywords = scrubbedKeywords.toList(),
                                    outputFile = dest
                                )
                                val saved = container.repository.registerLocalFile(
                                    file = dest,
                                    displayName = dest.name,
                                    mimeType = "application/pdf",
                                    pageCount = pages,
                                    activityAction = "Redacted Permanently"
                                )
                                exportSource = ExportSource(
                                    title = "Permanently Redacted PDF Ready",
                                    summary = "${saved.name} • Hidden text stripped from ${redactionsByPage.count { it.value.isNotEmpty() }} page(s)",
                                    baseName = dest.nameWithoutExtension,
                                    files = listOf(dest),
                                    sourceKind = ExportSourceKind.PDF,
                                    defaultFormat = ExportOutputFormat.PDF,
                                    savedDocumentId = saved.id,
                                    pageCount = pages
                                )
                            } catch (e: Exception) {
                                errorMessage = e.localizedMessage ?: "Redaction failed."
                            } finally {
                                isProcessing = false
                            }
                        }
                    },
                    enabled = totalMarkedCount > 0 && !isProcessing,
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonRed),
                    modifier = Modifier.weight(1f).testTag("redact_apply_btn")
                ) {
                    if (isProcessing) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                    } else {
                        Text("Apply Permanent Redaction")
                    }
                }
            }
        }
    }

    exportSource?.let { src ->
        InSectionResultExportSheet(
            source = src,
            container = container,
            onDismiss = { exportSource = null },
            onOpenInViewer = { id ->
                exportSource = null
                onOpenReader(id)
            }
        )
    }
}
