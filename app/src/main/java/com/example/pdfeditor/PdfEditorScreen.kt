package com.example.pdfeditor

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.core.SfEditorContainer
import com.example.core.database.DocumentEntity
import com.example.core.storage.ExportOutputFormat
import com.example.core.storage.ExportSource
import com.example.core.storage.ExportSourceKind
import com.example.core.ui.InSectionResultExportSheet
import com.example.core.ui.SfStatusBanner
import com.example.core.ui.takePersistableReadPermissionSafe
import com.example.pdfreader.PdfRendererEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private sealed interface TextEditorModalState {
    data class AddNew(val normPos: Pair<Float, Float>) : TextEditorModalState
    data class ManualReplace(val normPos: Pair<Float, Float>) : TextEditorModalState
    data class EditDetectedBlock(val block: DetectedPdfTextBlock) : TextEditorModalState
    data class EditPlacedText(val element: TextElement) : TextEditorModalState
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfEditorScreen(
    documentId: Long,
    initialTool: EditorTool = EditorTool.SELECT,
    container: SfEditorContainer,
    onBack: () -> Unit,
    onSavedOpenReader: (Long) -> Unit,
    onOpenOcr: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val engine = remember { PdfRendererEngine(container.fileManager.tempDir) }

    var docEntity by remember { mutableStateOf<DocumentEntity?>(null) }
    var sourceFile by remember { mutableStateOf<File?>(null) }
    var pageCount by remember { mutableIntStateOf(1) }
    var currentPage by remember { mutableIntStateOf(0) }
    var pageBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var textLayerReport by remember { mutableStateOf<PageTextLayerReport?>(null) }
    var detectedTextBlocks by remember { mutableStateOf<List<DetectedPdfTextBlock>>(emptyList()) }
    var isExtractingTextBlocks by remember { mutableStateOf(false) }

    var activeTool by remember { mutableStateOf(initialTool) }
    var activeColorArgb by remember { mutableIntStateOf(0xFF1D63ED.toInt()) }
    var activeFontSize by remember { mutableFloatStateOf(16f) }
    var selectedElementId by remember { mutableStateOf<String?>(null) }

    // Unified Viewport Zoom & Pan State
    var zoomScale by remember { mutableFloatStateOf(1.0f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    var viewportSize by remember { mutableStateOf(IntSize(1, 1)) }
    var fittedPageW by remember { mutableFloatStateOf(1f) }
    var fittedPageH by remember { mutableFloatStateOf(1f) }

    // Undo / Redo Command Stack
    var elements by remember { mutableStateOf<List<PdfAnnotationElement>>(emptyList()) }
    var undoStack by remember { mutableStateOf<List<List<PdfAnnotationElement>>>(emptyList()) }
    var redoStack by remember { mutableStateOf<List<List<PdfAnnotationElement>>>(emptyList()) }

    var textModalState by remember { mutableStateOf<TextEditorModalState?>(null) }
    var editingStickyNote by remember { mutableStateOf<StickyNoteElement?>(null) }
    var showNoteDialog by remember { mutableStateOf(false) }
    var pendingNoteNorm by remember { mutableStateOf(0.2f to 0.25f) }
    var showSignatureSheet by remember { mutableStateOf(initialTool == EditorTool.SIGNATURE) }
    var showSaveConfirm by remember { mutableStateOf(false) }

    var isSaving by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var errorBanner by remember { mutableStateOf<String?>(null) }
    var completedExportSource by remember { mutableStateOf<ExportSource?>(null) }

    fun pushMutation(newList: List<PdfAnnotationElement>) {
        undoStack = (undoStack + listOf(elements)).takeLast(40)
        redoStack = emptyList()
        elements = newList
    }

    fun snapshotForLiveDrag() {
        undoStack = (undoStack + listOf(elements)).takeLast(40)
        redoStack = emptyList()
    }

    fun undo() {
        if (undoStack.isEmpty()) return
        redoStack = redoStack + listOf(elements)
        elements = undoStack.last()
        undoStack = undoStack.dropLast(1)
        selectedElementId = null
    }

    fun redo() {
        if (redoStack.isEmpty()) return
        undoStack = undoStack + listOf(elements)
        elements = redoStack.last()
        redoStack = redoStack.dropLast(1)
    }

    /** Computes the normalized center of the currently visible PDF viewport. */
    fun visibleViewportCenterNorm(): Pair<Float, Float> {
        val safeW = fittedPageW.coerceAtLeast(1f)
        val safeH = fittedPageH.coerceAtLeast(1f)
        val nx = (0.5f - panOffset.x / (zoomScale * safeW)).coerceIn(0.10f, 0.85f)
        val ny = (0.5f - panOffset.y / (zoomScale * safeH)).coerceIn(0.10f, 0.85f)
        return nx to ny
    }

    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val bmp = container.fileManager.decodeSampledBitmapFromUri(uri, 1000)
                if (bmp != null) {
                    val tempImg = container.fileManager.createUniqueFile(
                        container.fileManager.tempDir,
                        "embed_${System.nanoTime()}",
                        "png"
                    )
                    withContext(Dispatchers.IO) {
                        FileOutputStream(tempImg).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    }
                    val aspect = bmp.height.toFloat() / bmp.width.coerceAtLeast(1)
                    val pageAspect = (pageBitmap?.width?.toFloat() ?: 612f) /
                        (pageBitmap?.height?.coerceAtLeast(1)?.toFloat() ?: 792f)
                    bmp.recycle()
                    val wNorm = 0.30f
                    val hNorm = (wNorm * aspect * pageAspect).coerceIn(0.06f, 0.50f)
                    val (cx, cy) = visibleViewportCenterNorm()
                    val newImg = ImageElement(
                        pageIndex = currentPage,
                        xNorm = (cx - wNorm / 2f).coerceIn(0.02f, 1f - wNorm),
                        yNorm = (cy - hNorm / 2f).coerceIn(0.02f, 1f - hNorm),
                        widthNorm = wNorm,
                        heightNorm = hNorm,
                        imagePath = tempImg.absolutePath
                    )
                    pushMutation(elements + newImg)
                    selectedElementId = newImg.id
                    activeTool = EditorTool.SELECT
                    statusBanner = "Image placed — drag to move or drag any corner handle to resize"
                }
            }
        }
    }

    val changeFileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            context.takePersistableReadPermissionSafe(uri)
            scope.launch {
                isSaving = true
                errorBanner = null
                statusBanner = null
                completedExportSource = null
                try {
                    val freshDoc = container.repository.importFromSafUri(uri)
                    val freshFile = File(freshDoc.filePath)
                    engine.close()
                    docEntity = freshDoc
                    sourceFile = freshFile
                    elements = emptyList()
                    undoStack = emptyList()
                    redoStack = emptyList()
                    selectedElementId = null
                    detectedTextBlocks = emptyList()
                    currentPage = 0
                    zoomScale = 1.0f
                    panOffset = Offset.Zero
                    when (val res = engine.openPdf(freshFile)) {
                        is PdfRendererEngine.OpenResult.Opened -> {
                            pageCount = res.pageCount
                            pageBitmap = engine.renderPage(0, 1280)
                            textLayerReport = PdfEditorEngine.inspectPageTextLayer(freshFile, 0)
                            statusBanner = "Loaded ${freshDoc.name}"
                        }
                        is PdfRendererEngine.OpenResult.PasswordRequired -> {
                            errorBanner = "This PDF is password-protected. Unlock it via PDF Tools -> Unlock PDF before editing."
                        }
                        is PdfRendererEngine.OpenResult.Error -> {
                            errorBanner = res.message
                        }
                    }
                } catch (e: Exception) {
                    errorBanner = e.localizedMessage ?: "Failed to load selected PDF."
                } finally {
                    isSaving = false
                }
            }
        }
    }

    LaunchedEffect(documentId) {
        val entity = container.repository.getDocumentById(documentId)
        docEntity = entity
        val file = entity?.let { File(it.filePath) }
        sourceFile = file
        if (file != null && file.exists()) {
            when (val res = engine.openPdf(file)) {
                is PdfRendererEngine.OpenResult.Opened -> {
                    pageCount = res.pageCount
                    val rendered = engine.renderPage(0, 1280)
                    pageBitmap = rendered
                    textLayerReport = PdfEditorEngine.inspectPageTextLayer(file, 0)
                }
                is PdfRendererEngine.OpenResult.PasswordRequired -> {
                    errorBanner = "This PDF is password-protected. Unlock it via PDF Tools -> Remove Password before editing."
                }
                is PdfRendererEngine.OpenResult.Error -> {
                    errorBanner = res.message
                }
            }
        } else {
            errorBanner = "PDF file could not be loaded."
        }
    }

    LaunchedEffect(currentPage, sourceFile) {
        val file = sourceFile ?: return@LaunchedEffect
        val rendered = engine.renderPage(currentPage, 1280)
        pageBitmap = rendered
        textLayerReport = PdfEditorEngine.inspectPageTextLayer(file, currentPage)
        detectedTextBlocks = emptyList()
        selectedElementId = null
        zoomScale = 1.0f
        panOffset = Offset.Zero
    }

    // Extract PDFBox (or ML Kit OCR fallback) text blocks whenever Edit Text tool is active on the current page
    LaunchedEffect(activeTool, currentPage, sourceFile, pageBitmap) {
        val file = sourceFile ?: return@LaunchedEffect
        val bmp = pageBitmap ?: return@LaunchedEffect
        if (activeTool == EditorTool.REPLACE_TEXT && detectedTextBlocks.isEmpty()) {
            isExtractingTextBlocks = true
            val blocks = PdfEditorEngine.extractPageTextBlocks(file, currentPage, bmp)
            detectedTextBlocks = blocks
            isExtractingTextBlocks = false
            statusBanner = if (blocks.isNotEmpty()) {
                val srcLabel = if (blocks.first().fromOcr) "via on-device OCR" else "from PDF text layer"
                "Tap any outlined text block to edit in place (${blocks.size} blocks detected $srcLabel)"
            } else {
                "Tap anywhere on the page to cover & place replacement text"
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose { scope.launch { engine.close() } }
    }

    BackHandler {
        if (elements.isNotEmpty()) showSaveConfirm = true else onBack()
    }

    val colorSwatches = listOf(
        0xFF0B1F3A.toInt(),
        0xFF1D63ED.toInt(),
        0xFFDC2626.toInt(),
        0xFF059669.toInt(),
        0xFFF59E0B.toInt(),
        0xFF000000.toInt()
    )

    val selectedElement = elements.find { it.id == selectedElementId }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            docEntity?.name ?: "PDF Editor",
                            maxLines = 1,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            "Page ${currentPage + 1} / $pageCount • ${elements.size} edit(s)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { if (elements.isNotEmpty()) showSaveConfirm = true else onBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { changeFileLauncher.launch(arrayOf("application/pdf")) },
                        enabled = !isSaving,
                        modifier = Modifier.testTag("editor_change_file_btn")
                    ) {
                        Icon(Icons.Filled.FolderOpen, contentDescription = "Change File")
                    }
                    IconButton(
                        onClick = ::undo,
                        enabled = undoStack.isNotEmpty(),
                        modifier = Modifier.testTag("editor_undo_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo")
                    }
                    IconButton(
                        onClick = ::redo,
                        enabled = redoStack.isNotEmpty(),
                        modifier = Modifier.testTag("editor_redo_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo")
                    }
                    IconButton(
                        onClick = { showSaveConfirm = true },
                        enabled = !isSaving && sourceFile != null,
                        modifier = Modifier.testTag("editor_save_btn")
                    ) {
                        Icon(Icons.Filled.Save, contentDescription = "Save edited PDF")
                    }
                }
            )
        },
        bottomBar = {
            Surface(tonalElevation = 4.dp) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Selected Object Controls (Resize / Rotate / Delete)
                    if (selectedElement != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("Selected:", style = MaterialTheme.typography.labelMedium)
                            if (selectedElement is ImageElement) {
                                IconButton(onClick = {
                                    pushMutation(elements.map {
                                        if (it.id == selectedElement.id && it is ImageElement) {
                                            it.copy(
                                                widthNorm = (it.widthNorm * 0.85f).coerceAtLeast(0.06f),
                                                heightNorm = (it.heightNorm * 0.85f).coerceAtLeast(0.04f)
                                            )
                                        } else it
                                    })
                                }) {
                                    Icon(Icons.Filled.Remove, contentDescription = "Shrink object")
                                }
                                IconButton(onClick = {
                                    pushMutation(elements.map {
                                        if (it.id == selectedElement.id && it is ImageElement) {
                                            it.copy(
                                                widthNorm = (it.widthNorm * 1.18f).coerceAtMost(0.92f),
                                                heightNorm = (it.heightNorm * 1.18f).coerceAtMost(0.82f)
                                            )
                                        } else it
                                    })
                                }) {
                                    Icon(Icons.Filled.Add, contentDescription = "Enlarge object")
                                }
                                IconButton(onClick = {
                                    pushMutation(elements.map {
                                        if (it.id == selectedElement.id && it is ImageElement) {
                                            it.copy(rotationDeg = (it.rotationDeg + 15f) % 360f)
                                        } else it
                                    })
                                }) {
                                    Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = "Rotate object")
                                }
                            } else if (selectedElement is TextElement) {
                                IconButton(onClick = {
                                    pushMutation(elements.map {
                                        if (it.id == selectedElement.id && it is TextElement) {
                                            it.copy(fontSizePt = (it.fontSizePt - 2f).coerceAtLeast(6f))
                                        } else it
                                    })
                                }) {
                                    Icon(Icons.Filled.Remove, contentDescription = "Smaller text")
                                }
                                IconButton(onClick = {
                                    pushMutation(elements.map {
                                        if (it.id == selectedElement.id && it is TextElement) {
                                            it.copy(fontSizePt = (it.fontSizePt + 2f).coerceAtMost(64f))
                                        } else it
                                    })
                                }) {
                                    Icon(Icons.Filled.Add, contentDescription = "Larger text")
                                }
                                IconButton(onClick = {
                                    pushMutation(elements.map {
                                        if (it.id == selectedElement.id && it is TextElement) {
                                            it.copy(rotationDeg = (it.rotationDeg + 15f) % 360f)
                                        } else it
                                    })
                                }) {
                                    Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = "Rotate text")
                                }
                            }
                            Spacer(Modifier.weight(1f))
                            IconButton(onClick = {
                                pushMutation(elements.filterNot { it.id == selectedElement.id })
                                selectedElementId = null
                            }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Delete selected", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }

                    // Color Palette + Page Switcher (Preserved Unchanged)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            colorSwatches.forEach { argb ->
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(Color(argb))
                                        .border(
                                            width = if (activeColorArgb == argb) 2.5.dp else 1.dp,
                                            color = if (activeColorArgb == argb) MaterialTheme.colorScheme.primary else Color.LightGray,
                                            shape = CircleShape
                                        )
                                        .clickable { activeColorArgb = argb }
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { if (currentPage > 0) currentPage-- },
                                enabled = currentPage > 0
                            ) {
                                Icon(Icons.Filled.KeyboardArrowLeft, contentDescription = "Previous page")
                            }
                            Text("${currentPage + 1}/$pageCount", style = MaterialTheme.typography.labelMedium)
                            IconButton(
                                onClick = { if (currentPage < pageCount - 1) currentPage++ },
                                enabled = currentPage < pageCount - 1
                            ) {
                                Icon(Icons.Filled.KeyboardArrowRight, contentDescription = "Next page")
                            }
                        }
                    }

                    // Tools Ribbon (Preserved Unchanged)
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(EditorTool.entries) { tool ->
                            FilterChip(
                                selected = activeTool == tool,
                                onClick = {
                                    activeTool = tool
                                    when (tool) {
                                        EditorTool.ADD_IMAGE -> {
                                            imagePicker.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        }
                                        EditorTool.SIGNATURE -> showSignatureSheet = true
                                        EditorTool.DATE_STAMP -> {
                                            val today = SimpleDateFormat("MMM dd, yyyy", Locale.US).format(Date())
                                            val (cx, cy) = visibleViewportCenterNorm()
                                            val stamp = TextElement(
                                                pageIndex = currentPage,
                                                xNorm = (cx - 0.10f).coerceIn(0.04f, 0.78f),
                                                yNorm = cy.coerceIn(0.04f, 0.90f),
                                                text = today,
                                                fontSizePt = 13f,
                                                colorArgb = activeColorArgb
                                            )
                                            pushMutation(elements + stamp)
                                            selectedElementId = stamp.id
                                            activeTool = EditorTool.SELECT
                                            statusBanner = "Date stamp added — drag to reposition or resize"
                                        }
                                        EditorTool.REPLACE_TEXT -> {
                                            if (detectedTextBlocks.isNotEmpty()) {
                                                statusBanner = "Tap any outlined text block to edit in place (${detectedTextBlocks.size} blocks detected)"
                                            }
                                        }
                                        else -> Unit
                                    }
                                },
                                label = { Text(tool.label) },
                                modifier = Modifier.testTag("editor_tool_${tool.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            errorBanner?.let {
                SfStatusBanner(message = it, isError = true, onDismiss = { errorBanner = null })
            }
            statusBanner?.let {
                SfStatusBanner(message = it, isError = false, onDismiss = { statusBanner = null })
            }
            if (activeTool == EditorTool.REPLACE_TEXT && textLayerReport != null && textLayerReport?.hasExtractableText == false) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFFFF7ED),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Scanned Raster Page — OCR Required",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color(0xFF9A3412)
                            )
                            Text(
                                "This page is a flat image without native PDF text objects. Run Offline OCR to embed a searchable text layer, or tap detected blocks to patch text.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF7C2D12)
                            )
                        }
                        TextButton(
                            onClick = onOpenOcr,
                            modifier = Modifier.testTag("editor_raster_run_ocr_button")
                        ) {
                            Text("Run OCR")
                        }
                    }
                }
            }

            // Interactive Zoomable & Pannable PDF Canvas Area
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFFE2E8F0)),
                contentAlignment = Alignment.Center
            ) {
                val bmp = pageBitmap
                if (bmp == null) {
                    CircularProgressIndicator()
                } else {
                    val pageElements = remember(elements, currentPage) {
                        elements.filter { it.pageIndex == currentPage }
                    }
                    PdfEditorCanvas(
                        pageBitmap = bmp,
                        currentPage = currentPage,
                        pageWidthPt = textLayerReport?.pageWidthPt ?: 612f,
                        pageHeightPt = textLayerReport?.pageHeightPt ?: 792f,
                        activeTool = activeTool,
                        activeColorArgb = activeColorArgb,
                        pageElements = pageElements,
                        detectedTextBlocks = detectedTextBlocks,
                        selectedElementId = selectedElementId,
                        zoomScale = zoomScale,
                        panOffset = panOffset,
                        onViewportTransformChange = { nextZoom, nextPan ->
                            zoomScale = nextZoom
                            panOffset = nextPan
                        },
                        onViewportGeometryChanged = { vp, pw, ph ->
                            viewportSize = vp
                            fittedPageW = pw
                            fittedPageH = ph
                        },
                        onSelectElement = { id -> selectedElementId = id },
                        onBeginLiveMutation = ::snapshotForLiveDrag,
                        onUpdateElementLive = { id, updater ->
                            elements = elements.map { item -> if (item.id == id) updater(item) else item }
                        },
                        onAddElement = { newEl ->
                            pushMutation(elements + newEl)
                        },
                        onDeleteElement = { id ->
                            pushMutation(elements.filterNot { it.id == id })
                            if (selectedElementId == id) selectedElementId = null
                        },
                        onEditExistingElement = { el ->
                            when (el) {
                                is TextElement -> textModalState = TextEditorModalState.EditPlacedText(el)
                                is StickyNoteElement -> {
                                    editingStickyNote = el
                                    showNoteDialog = true
                                }
                                else -> Unit
                            }
                        },
                        onTapAddText = { norm ->
                            textModalState = TextEditorModalState.AddNew(norm)
                        },
                        onTapStickyNote = { norm ->
                            editingStickyNote = null
                            pendingNoteNorm = norm
                            showNoteDialog = true
                        },
                        onTapDetectedTextBlock = { block ->
                            textModalState = TextEditorModalState.EditDetectedBlock(block)
                        },
                        onTapManualReplaceText = { norm ->
                            textModalState = TextEditorModalState.ManualReplace(norm)
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }

                if (isSaving || isExtractingTextBlocks) {
                    CircularProgressIndicator()
                }
            }
        }
    }

    // Unified Styled Text Editor Dialog (Add Text / In-Place Edit PDF Text / Edit Existing Text)
    when (val modal = textModalState) {
        is TextEditorModalState.EditDetectedBlock -> {
            val block = modal.block
            PdfTextStyleEditorDialog(
                title = if (block.fromOcr) "Edit Scanned Text (OCR Overlay)" else "Edit Native PDF Text Object",
                subtitle = (if (block.fromOcr) "Scanned image page (OCR patch)" else "Direct PDF text stream edit") +
                    " • ${block.fontFamily.label}" +
                    (if (block.isBold) " • Bold" else "") +
                    (if (block.isItalic) " • Italic" else "") +
                    " • ${String.format(Locale.US, "%.1f", block.fontSizePt)} pt",
                initialText = block.text,
                initialFontSizePt = block.fontSizePt,
                initialColorArgb = block.textColorArgb,
                initialFontFamily = block.fontFamily,
                initialBold = block.isBold,
                initialItalic = block.isItalic,
                backgroundPatchColorArgb = block.backgroundColorArgb,
                confirmLabel = "Apply Edit",
                onDismiss = { textModalState = null },
                onConfirm = { newText, fontPt, color, family, bold, italic ->
                    val el = TextElement(
                        pageIndex = currentPage,
                        xNorm = block.leftNorm,
                        yNorm = block.topNorm,
                        text = newText,
                        fontSizePt = fontPt,
                        colorArgb = color,
                        coverBackgroundWhite = true,
                        coverWidthNorm = block.widthNorm,
                        coverHeightNorm = block.heightNorm,
                        fontFamily = family,
                        isBold = bold,
                        isItalic = italic,
                        backgroundPatchColorArgb = block.backgroundColorArgb,
                        originalBlockId = block.id,
                        originalSourceText = block.text,
                        isDirectStreamEdit = !block.fromOcr
                    )
                    pushMutation(elements + el)
                    selectedElementId = el.id
                    textModalState = null
                    statusBanner = if (block.fromOcr) {
                        "OCR text patch applied (scanned image page)"
                    } else {
                        "Native PDF text edit queued — will modify PDF text stream directly on Save"
                    }
                }
            )
        }
        is TextEditorModalState.EditPlacedText -> {
            val existing = modal.element
            PdfTextStyleEditorDialog(
                title = if (existing.coverBackgroundWhite) "Edit Replaced Text" else "Edit Text",
                subtitle = null,
                initialText = existing.text,
                initialFontSizePt = existing.fontSizePt,
                initialColorArgb = existing.colorArgb,
                initialFontFamily = existing.fontFamily,
                initialBold = existing.isBold,
                initialItalic = existing.isItalic,
                backgroundPatchColorArgb = if (existing.coverBackgroundWhite) existing.backgroundPatchColorArgb else null,
                confirmLabel = "Update Text",
                onDismiss = { textModalState = null },
                onConfirm = { newText, fontPt, color, family, bold, italic ->
                    pushMutation(elements.map { item ->
                        if (item.id == existing.id && item is TextElement) {
                            item.copy(
                                text = newText,
                                fontSizePt = fontPt,
                                colorArgb = color,
                                fontFamily = family,
                                isBold = bold,
                                isItalic = italic
                            )
                        } else item
                    })
                    textModalState = null
                }
            )
        }
        is TextEditorModalState.AddNew -> {
            PdfTextStyleEditorDialog(
                title = "Add Text to PDF",
                subtitle = null,
                initialText = "",
                initialFontSizePt = activeFontSize,
                initialColorArgb = activeColorArgb,
                initialFontFamily = PdfFontStyleFamily.SANS_SERIF,
                initialBold = false,
                initialItalic = false,
                backgroundPatchColorArgb = null,
                confirmLabel = "Place Text",
                onDismiss = { textModalState = null },
                onConfirm = { newText, fontPt, color, family, bold, italic ->
                    activeFontSize = fontPt
                    val el = TextElement(
                        pageIndex = currentPage,
                        xNorm = modal.normPos.first,
                        yNorm = modal.normPos.second,
                        text = newText,
                        fontSizePt = fontPt,
                        colorArgb = color,
                        coverBackgroundWhite = false,
                        fontFamily = family,
                        isBold = bold,
                        isItalic = italic
                    )
                    pushMutation(elements + el)
                    selectedElementId = el.id
                    activeTool = EditorTool.SELECT
                    textModalState = null
                }
            )
        }
        is TextEditorModalState.ManualReplace -> {
            PdfTextStyleEditorDialog(
                title = "Replace / Cover Text",
                subtitle = "Places a clean white background patch over the target area with your replacement text.",
                initialText = "",
                initialFontSizePt = activeFontSize,
                initialColorArgb = activeColorArgb,
                initialFontFamily = PdfFontStyleFamily.SANS_SERIF,
                initialBold = false,
                initialItalic = false,
                backgroundPatchColorArgb = 0xFFFFFFFF.toInt(),
                confirmLabel = "Place Replacement",
                onDismiss = { textModalState = null },
                onConfirm = { newText, fontPt, color, family, bold, italic ->
                    activeFontSize = fontPt
                    val el = TextElement(
                        pageIndex = currentPage,
                        xNorm = modal.normPos.first,
                        yNorm = modal.normPos.second,
                        text = newText,
                        fontSizePt = fontPt,
                        colorArgb = color,
                        coverBackgroundWhite = true,
                        coverWidthNorm = 0.34f,
                        coverHeightNorm = 0.045f,
                        fontFamily = family,
                        isBold = bold,
                        isItalic = italic,
                        backgroundPatchColorArgb = 0xFFFFFFFF.toInt()
                    )
                    pushMutation(elements + el)
                    selectedElementId = el.id
                    activeTool = EditorTool.SELECT
                    textModalState = null
                }
            )
        }
        null -> Unit
    }

    // Sticky Note Dialog (Add or Edit)
    if (showNoteDialog) {
        val existingNote = editingStickyNote
        var noteTitle by remember(existingNote) { mutableStateOf(existingNote?.author ?: "Comment") }
        var noteBody by remember(existingNote) { mutableStateOf(existingNote?.comment ?: "") }
        AlertDialog(
            onDismissRequest = { showNoteDialog = false; editingStickyNote = null },
            title = { Text(if (existingNote != null) "Edit Sticky Note" else "Add Sticky Note / Comment") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = noteTitle,
                        onValueChange = { noteTitle = it },
                        label = { Text("Label") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = noteBody,
                        onValueChange = { noteBody = it },
                        label = { Text("Comment") },
                        minLines = 2,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("editor_note_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = noteBody.isNotBlank(),
                    onClick = {
                        if (existingNote != null) {
                            pushMutation(elements.map { item ->
                                if (item.id == existingNote.id && item is StickyNoteElement) {
                                    item.copy(author = noteTitle.ifBlank { "Note" }, comment = noteBody)
                                } else item
                            })
                        } else {
                            val el = StickyNoteElement(
                                pageIndex = currentPage,
                                xNorm = pendingNoteNorm.first,
                                yNorm = pendingNoteNorm.second,
                                author = noteTitle.ifBlank { "Note" },
                                comment = noteBody
                            )
                            pushMutation(elements + el)
                            selectedElementId = el.id
                            activeTool = EditorTool.SELECT
                        }
                        editingStickyNote = null
                        showNoteDialog = false
                    }
                ) { Text(if (existingNote != null) "Save Note" else "Add Note") }
            },
            dismissButton = {
                TextButton(onClick = { showNoteDialog = false; editingStickyNote = null }) { Text("Cancel") }
            }
        )
    }

    // Upgraded Sign Bottom Sheet (Draw Signature + Upload Signature with Auto White Background Removal)
    if (showSignatureSheet) {
        SignatureStudioSheet(
            container = container,
            onDismiss = {
                showSignatureSheet = false
                activeTool = EditorTool.SELECT
            },
            onSignatureSelected = { sigFile ->
                val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(sigFile.absolutePath, boundsOpts)
                val sigAspect = if (boundsOpts.outWidth > 0 && boundsOpts.outHeight > 0) {
                    boundsOpts.outHeight.toFloat() / boundsOpts.outWidth.toFloat()
                } else {
                    0.42f
                }
                val pageAspect = (pageBitmap?.width?.toFloat() ?: 612f) /
                    (pageBitmap?.height?.coerceAtLeast(1)?.toFloat() ?: 792f)
                val wNorm = 0.34f
                val hNorm = (wNorm * sigAspect * pageAspect).coerceIn(0.06f, 0.34f)
                val (cx, cy) = visibleViewportCenterNorm()

                val sigEl = ImageElement(
                    pageIndex = currentPage,
                    xNorm = (cx - wNorm / 2f).coerceIn(0.02f, 1f - wNorm),
                    yNorm = (cy - hNorm / 2f).coerceIn(0.02f, 1f - hNorm),
                    widthNorm = wNorm,
                    heightNorm = hNorm,
                    imagePath = sigFile.absolutePath,
                    isSignature = true
                )
                pushMutation(elements + sigEl)
                selectedElementId = sigEl.id
                showSignatureSheet = false
                activeTool = EditorTool.SELECT
                statusBanner = "Signature placed — drag onto the signature line and resize with corner handles"
            }
        )
    }

    if (showSaveConfirm) {
        AlertDialog(
            onDismissRequest = { showSaveConfirm = false },
            title = { Text("Save Edited PDF") },
            text = {
                Text(
                    "Save your ${elements.size} edit(s) as a new local PDF copy while preserving your original file intact?"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showSaveConfirm = false
                        val src = sourceFile ?: return@Button
                        scope.launch {
                            isSaving = true
                            errorBanner = null
                            try {
                                val baseName = (docEntity?.name ?: "Document").substringBeforeLast('.') + "_Edited"
                                val dest = container.fileManager.createUniqueFile(container.fileManager.documentsDir, baseName, "pdf")
                                val pages = PdfEditorEngine.saveEditedPdf(src, dest, elements)
                                val saved = container.repository.registerLocalFile(
                                    file = dest,
                                    displayName = dest.name,
                                    mimeType = "application/pdf",
                                    pageCount = pages
                                )
                                isSaving = false
                                completedExportSource = ExportSource(
                                    title = "Edited PDF Saved",
                                    summary = "${saved.name} • $pages page(s) • ${elements.size} edit(s)",
                                    baseName = dest.nameWithoutExtension,
                                    files = listOf(dest),
                                    sourceKind = ExportSourceKind.PDF,
                                    defaultFormat = ExportOutputFormat.PDF,
                                    savedDocumentId = saved.id,
                                    pageCount = pages
                                )
                            } catch (e: Exception) {
                                isSaving = false
                                errorBanner = e.localizedMessage ?: "Failed to save edited PDF."
                            }
                        }
                    },
                    modifier = Modifier.testTag("editor_confirm_save_btn")
                ) { Text("Save New Copy") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { showSaveConfirm = false; onBack() }) {
                        Text("Discard")
                    }
                    TextButton(onClick = { showSaveConfirm = false }) {
                        Text("Keep Editing")
                    }
                }
            }
        )
    }

    completedExportSource?.let { source ->
        InSectionResultExportSheet(
            source = source,
            container = container,
            onDismiss = { completedExportSource = null },
            onOpenInViewer = onSavedOpenReader
        )
    }
}
