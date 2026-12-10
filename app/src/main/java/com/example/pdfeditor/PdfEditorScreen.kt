package com.example.pdfeditor

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.StickyNote2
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
import androidx.compose.material3.Slider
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.SfEditorContainer
import com.example.core.database.DocumentEntity
import com.example.core.ui.SfStatusBanner
import com.example.pdfreader.PdfRendererEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfEditorScreen(
    documentId: Long,
    initialTool: EditorTool = EditorTool.SELECT,
    container: SfEditorContainer,
    onBack: () -> Unit,
    onSavedOpenReader: (Long) -> Unit
) {
    val scope = rememberCoroutineScope()
    val engine = remember { PdfRendererEngine(container.fileManager.tempDir) }
    val density = LocalDensity.current

    var docEntity by remember { mutableStateOf<DocumentEntity?>(null) }
    var sourceFile by remember { mutableStateOf<File?>(null) }
    var pageCount by remember { mutableIntStateOf(1) }
    var currentPage by remember { mutableIntStateOf(0) }
    var pageBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var textLayerReport by remember { mutableStateOf<PageTextLayerReport?>(null) }

    var activeTool by remember { mutableStateOf(initialTool) }
    var activeColorArgb by remember { mutableIntStateOf(0xFF1D63ED.toInt()) }
    var activeFontSize by remember { mutableFloatStateOf(16f) }
    var selectedElementId by remember { mutableStateOf<String?>(null) }

    // Undo / Redo Command Stack
    var elements by remember { mutableStateOf<List<PdfAnnotationElement>>(emptyList()) }
    var undoStack by remember { mutableStateOf<List<List<PdfAnnotationElement>>>(emptyList()) }
    var redoStack by remember { mutableStateOf<List<List<PdfAnnotationElement>>>(emptyList()) }

    var activeFreehandPoints by remember { mutableStateOf<List<Pair<Float, Float>>>(emptyList()) }
    var activeDragStart by remember { mutableStateOf<Pair<Float, Float>?>(null) }
    var activeDragEnd by remember { mutableStateOf<Pair<Float, Float>?>(null) }
    var canvasSize by remember { mutableStateOf(IntSize(1, 1)) }

    var showTextDialog by remember { mutableStateOf(false) }
    var pendingTapNorm by remember { mutableStateOf(0.2f to 0.25f) }
    var textDialogIsReplace by remember { mutableStateOf(false) }
    var showNoteDialog by remember { mutableStateOf(false) }
    var showSignatureDialog by remember { mutableStateOf(initialTool == EditorTool.SIGNATURE) }
    var showSaveConfirm by remember { mutableStateOf(false) }

    var isSaving by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var errorBanner by remember { mutableStateOf<String?>(null) }

    fun pushMutation(newList: List<PdfAnnotationElement>) {
        undoStack = (undoStack + listOf(elements)).takeLast(40)
        redoStack = emptyList()
        elements = newList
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

    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val bmp = container.fileManager.decodeSampledBitmapFromUri(uri, 1000)
                if (bmp != null) {
                    val tempImg = container.fileManager.createUniqueFile(container.fileManager.tempDir, "embed_${System.nanoTime()}", "png")
                    withContext(Dispatchers.IO) {
                        FileOutputStream(tempImg).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    }
                    val aspect = bmp.height.toFloat() / bmp.width.coerceAtLeast(1)
                    bmp.recycle()
                    val wNorm = 0.30f
                    val hNorm = (wNorm * aspect * 0.72f).coerceIn(0.08f, 0.45f)
                    val newImg = ImageElement(
                        pageIndex = currentPage,
                        xNorm = 0.32f,
                        yNorm = 0.32f,
                        widthNorm = wNorm,
                        heightNorm = hNorm,
                        imagePath = tempImg.absolutePath
                    )
                    pushMutation(elements + newImg)
                    selectedElementId = newImg.id
                    activeTool = EditorTool.SELECT
                    statusBanner = "Image placed — drag to move or use controls to resize/rotate"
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
                    pageBitmap = engine.renderPage(0, 1080)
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
        pageBitmap = engine.renderPage(currentPage, 1080)
        textLayerReport = PdfEditorEngine.inspectPageTextLayer(file, currentPage)
        selectedElementId = null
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
                                                widthNorm = (it.widthNorm * 0.85f).coerceAtLeast(0.08f),
                                                heightNorm = (it.heightNorm * 0.85f).coerceAtLeast(0.05f)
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
                                                widthNorm = (it.widthNorm * 1.18f).coerceAtMost(0.85f),
                                                heightNorm = (it.heightNorm * 1.18f).coerceAtMost(0.65f)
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
                                            it.copy(fontSizePt = (it.fontSizePt - 2f).coerceAtLeast(8f))
                                        } else it
                                    })
                                }) {
                                    Icon(Icons.Filled.Remove, contentDescription = "Smaller text")
                                }
                                IconButton(onClick = {
                                    pushMutation(elements.map {
                                        if (it.id == selectedElement.id && it is TextElement) {
                                            it.copy(fontSizePt = (it.fontSizePt + 2f).coerceAtMost(48f))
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

                    // Color Palette + Page Switcher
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

                    // Tools Ribbon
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
                                        EditorTool.SIGNATURE -> showSignatureDialog = true
                                        EditorTool.DATE_STAMP -> {
                                            val today = SimpleDateFormat("MMM dd, yyyy", Locale.US).format(Date())
                                            val stamp = TextElement(
                                                pageIndex = currentPage,
                                                xNorm = 0.62f,
                                                yNorm = 0.84f,
                                                text = today,
                                                fontSizePt = 13f,
                                                colorArgb = activeColorArgb
                                            )
                                            pushMutation(elements + stamp)
                                            selectedElementId = stamp.id
                                            activeTool = EditorTool.SELECT
                                            statusBanner = "Date stamp added — drag to reposition"
                                        }
                                        EditorTool.REPLACE_TEXT -> {
                                            val report = textLayerReport
                                            statusBanner = if (report?.hasExtractableText == true) {
                                                "Tap over text to cover & replace (${report.characterCount} chars detected on this page)"
                                            } else {
                                                "Notice: This page appears scanned/flattened with no editable text layer. Tap to place an opaque white cover + replacement text."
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

            // Interactive PDF Canvas Area
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFFE2E8F0))
                    .padding(6.dp),
                contentAlignment = Alignment.Center
            ) {
                val bmp = pageBitmap
                if (bmp == null) {
                    CircularProgressIndicator()
                } else {
                    val pageElements = elements.filter { it.pageIndex == currentPage }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .onSizeChanged { canvasSize = it }
                            .background(Color.White)
                            .pointerInput(activeTool, currentPage, canvasSize, activeColorArgb) {
                                detectTapGestures { offset ->
                                    if (canvasSize.width <= 1 || canvasSize.height <= 1) return@detectTapGestures
                                    val nx = (offset.x / canvasSize.width).coerceIn(0.02f, 0.92f)
                                    val ny = (offset.y / canvasSize.height).coerceIn(0.04f, 0.94f)
                                    when (activeTool) {
                                        EditorTool.ADD_TEXT -> {
                                            pendingTapNorm = nx to ny
                                            textDialogIsReplace = false
                                            showTextDialog = true
                                        }
                                        EditorTool.REPLACE_TEXT -> {
                                            pendingTapNorm = nx to ny
                                            textDialogIsReplace = true
                                            showTextDialog = true
                                        }
                                        EditorTool.STICKY_NOTE -> {
                                            pendingTapNorm = nx to ny
                                            showNoteDialog = true
                                        }
                                        else -> selectedElementId = null
                                    }
                                }
                            }
                            .pointerInput(activeTool, currentPage, canvasSize, activeColorArgb) {
                                detectDragGestures(
                                    onDragStart = { start ->
                                        if (canvasSize.width <= 1 || canvasSize.height <= 1) return@detectDragGestures
                                        val pt = (start.x / canvasSize.width).coerceIn(0f, 1f) to
                                            (start.y / canvasSize.height).coerceIn(0f, 1f)
                                        when (activeTool) {
                                            EditorTool.FREEHAND -> activeFreehandPoints = listOf(pt)
                                            EditorTool.HIGHLIGHT, EditorTool.UNDERLINE, EditorTool.STRIKETHROUGH,
                                            EditorTool.SHAPE_RECT, EditorTool.SHAPE_CIRCLE, EditorTool.SHAPE_ARROW -> {
                                                activeDragStart = pt
                                                activeDragEnd = pt
                                            }
                                            else -> Unit
                                        }
                                    },
                                    onDragEnd = {
                                        when (activeTool) {
                                            EditorTool.FREEHAND -> {
                                                if (activeFreehandPoints.size > 1) {
                                                    pushMutation(
                                                        elements + FreehandElement(
                                                            pageIndex = currentPage,
                                                            points = activeFreehandPoints,
                                                            colorArgb = activeColorArgb
                                                        )
                                                    )
                                                }
                                                activeFreehandPoints = emptyList()
                                            }
                                            EditorTool.HIGHLIGHT, EditorTool.UNDERLINE, EditorTool.STRIKETHROUGH -> {
                                                val s = activeDragStart
                                                val e = activeDragEnd
                                                if (s != null && e != null) {
                                                    val style = when (activeTool) {
                                                        EditorTool.HIGHLIGHT -> MarkupStyle.HIGHLIGHT
                                                        EditorTool.UNDERLINE -> MarkupStyle.UNDERLINE
                                                        else -> MarkupStyle.STRIKETHROUGH
                                                    }
                                                    val color = if (style == MarkupStyle.HIGHLIGHT) 0xFFFACC15.toInt() else activeColorArgb
                                                    val w = kotlin.math.abs(e.first - s.first).coerceAtLeast(0.06f)
                                                    val h = kotlin.math.abs(e.second - s.second).coerceAtLeast(0.025f)
                                                    pushMutation(
                                                        elements + MarkupElement(
                                                            pageIndex = currentPage,
                                                            xNorm = min(s.first, e.first),
                                                            yNorm = min(s.second, e.second),
                                                            widthNorm = w,
                                                            heightNorm = h,
                                                            style = style,
                                                            colorArgb = color
                                                        )
                                                    )
                                                }
                                                activeDragStart = null
                                                activeDragEnd = null
                                            }
                                            EditorTool.SHAPE_RECT, EditorTool.SHAPE_CIRCLE, EditorTool.SHAPE_ARROW -> {
                                                val s = activeDragStart
                                                val e = activeDragEnd
                                                if (s != null && e != null) {
                                                    val kind = when (activeTool) {
                                                        EditorTool.SHAPE_RECT -> ShapeKind.RECTANGLE
                                                        EditorTool.SHAPE_CIRCLE -> ShapeKind.CIRCLE
                                                        else -> ShapeKind.ARROW
                                                    }
                                                    pushMutation(
                                                        elements + ShapeElement(
                                                            pageIndex = currentPage,
                                                            kind = kind,
                                                            startX = s.first,
                                                            startY = s.second,
                                                            endX = e.first,
                                                            endY = e.second,
                                                            colorArgb = activeColorArgb
                                                        )
                                                    )
                                                }
                                                activeDragStart = null
                                                activeDragEnd = null
                                            }
                                            else -> Unit
                                        }
                                    },
                                    onDrag = { change, _ ->
                                        if (activeTool == EditorTool.SELECT) return@detectDragGestures
                                        change.consume()
                                        val pt = (change.position.x / canvasSize.width).coerceIn(0f, 1f) to
                                            (change.position.y / canvasSize.height).coerceIn(0f, 1f)
                                        if (activeTool == EditorTool.FREEHAND) {
                                            activeFreehandPoints = activeFreehandPoints + pt
                                        } else if (activeDragStart != null) {
                                            activeDragEnd = pt
                                        }
                                    }
                                )
                            }
                    ) {
                        // Underlying PDF page render
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Editable PDF page",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.FillBounds
                        )

                        // Vector Overlay Canvas (Markups, Freehand, Shapes)
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            pageElements.forEach { el ->
                                when (el) {
                                    is MarkupElement -> {
                                        val x = el.xNorm * size.width
                                        val y = el.yNorm * size.height
                                        val w = el.widthNorm * size.width
                                        val h = el.heightNorm * size.height
                                        when (el.style) {
                                            MarkupStyle.HIGHLIGHT -> drawRect(
                                                color = Color(el.colorArgb).copy(alpha = 0.36f),
                                                topLeft = Offset(x, y),
                                                size = Size(w, h)
                                            )
                                            MarkupStyle.UNDERLINE -> drawLine(
                                                color = Color(el.colorArgb),
                                                start = Offset(x, y + h),
                                                end = Offset(x + w, y + h),
                                                strokeWidth = 4f
                                            )
                                            MarkupStyle.STRIKETHROUGH -> drawLine(
                                                color = Color(el.colorArgb),
                                                start = Offset(x, y + h / 2f),
                                                end = Offset(x + w, y + h / 2f),
                                                strokeWidth = 4f
                                            )
                                        }
                                    }
                                    is FreehandElement -> {
                                        if (el.points.size > 1) {
                                            val p = Path().apply {
                                                moveTo(el.points.first().first * size.width, el.points.first().second * size.height)
                                                for (i in 1 until el.points.size) {
                                                    lineTo(el.points[i].first * size.width, el.points[i].second * size.height)
                                                }
                                            }
                                            drawPath(
                                                p,
                                                Color(el.colorArgb),
                                                style = Stroke(width = el.strokeWidthPt * 2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                                            )
                                        }
                                    }
                                    is ShapeElement -> {
                                        drawLiveShape(
                                            kind = el.kind,
                                            start = Offset(el.startX * size.width, el.startY * size.height),
                                            end = Offset(el.endX * size.width, el.endY * size.height),
                                            color = Color(el.colorArgb)
                                        )
                                    }
                                    else -> Unit
                                }
                            }

                            // Active in-progress stroke / drag preview
                            if (activeFreehandPoints.size > 1) {
                                val p = Path().apply {
                                    moveTo(activeFreehandPoints.first().first * size.width, activeFreehandPoints.first().second * size.height)
                                    for (i in 1 until activeFreehandPoints.size) {
                                        lineTo(activeFreehandPoints[i].first * size.width, activeFreehandPoints[i].second * size.height)
                                    }
                                }
                                drawPath(p, Color(activeColorArgb), style = Stroke(width = 5f, cap = StrokeCap.Round))
                            }
                            val ds = activeDragStart
                            val de = activeDragEnd
                            if (ds != null && de != null) {
                                val startPx = Offset(ds.first * size.width, ds.second * size.height)
                                val endPx = Offset(de.first * size.width, de.second * size.height)
                                when (activeTool) {
                                    EditorTool.SHAPE_RECT -> drawLiveShape(ShapeKind.RECTANGLE, startPx, endPx, Color(activeColorArgb))
                                    EditorTool.SHAPE_CIRCLE -> drawLiveShape(ShapeKind.CIRCLE, startPx, endPx, Color(activeColorArgb))
                                    EditorTool.SHAPE_ARROW -> drawLiveShape(ShapeKind.ARROW, startPx, endPx, Color(activeColorArgb))
                                    else -> drawRect(
                                        color = Color(0x55FACC15),
                                        topLeft = Offset(min(startPx.x, endPx.x), min(startPx.y, endPx.y)),
                                        size = Size(kotlin.math.abs(endPx.x - startPx.x), kotlin.math.abs(endPx.y - startPx.y))
                                    )
                                }
                            }
                        }

                        // Draggable Movable Objects (Text, Images, Signatures, Sticky Notes)
                        pageElements.forEach { el ->
                            when (el) {
                                is TextElement -> {
                                    val isSelected = el.id == selectedElementId
                                    val xPx = (el.xNorm * canvasSize.width).roundToInt()
                                    val yPx = (el.yNorm * canvasSize.height).roundToInt()
                                    Box(
                                        modifier = Modifier
                                            .offset { IntOffset(xPx, yPx) }
                                            .rotate(el.rotationDeg)
                                            .background(if (el.coverBackgroundWhite) Color.White else Color.Transparent)
                                            .border(
                                                width = if (isSelected) 1.5.dp else 0.dp,
                                                color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                                shape = RoundedCornerShape(4.dp)
                                            )
                                            .padding(horizontal = 4.dp, vertical = 2.dp)
                                            .pointerInput(el.id, canvasSize) {
                                                detectDragGestures(
                                                    onDragStart = { selectedElementId = el.id },
                                                    onDrag = { change, drag ->
                                                        change.consume()
                                                        val dx = drag.x / canvasSize.width.coerceAtLeast(1)
                                                        val dy = drag.y / canvasSize.height.coerceAtLeast(1)
                                                        elements = elements.map { item ->
                                                            if (item.id == el.id && item is TextElement) {
                                                                item.copy(
                                                                    xNorm = (item.xNorm + dx).coerceIn(0f, 0.92f),
                                                                    yNorm = (item.yNorm + dy).coerceIn(0f, 0.94f)
                                                                )
                                                            } else item
                                                        }
                                                    }
                                                )
                                            }
                                            .clickable { selectedElementId = el.id }
                                    ) {
                                        Text(
                                            text = el.text,
                                            color = Color(el.colorArgb),
                                            fontSize = (el.fontSizePt * 0.9f).sp
                                        )
                                    }
                                }
                                is ImageElement -> {
                                    val isSelected = el.id == selectedElementId
                                    val imgBmp = remember(el.imagePath) { BitmapFactory.decodeFile(el.imagePath) }
                                    val xPx = (el.xNorm * canvasSize.width).roundToInt()
                                    val yPx = (el.yNorm * canvasSize.height).roundToInt()
                                    val wDp = with(density) { (el.widthNorm * canvasSize.width).toDp() }
                                    val hDp = with(density) { (el.heightNorm * canvasSize.height).toDp() }
                                    if (imgBmp != null) {
                                        Box(
                                            modifier = Modifier
                                                .offset { IntOffset(xPx, yPx) }
                                                .size(wDp.coerceAtLeast(36.dp), hDp.coerceAtLeast(24.dp))
                                                .rotate(el.rotationDeg)
                                                .border(
                                                    width = if (isSelected) 2.dp else 0.dp,
                                                    color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                                    shape = RoundedCornerShape(4.dp)
                                                )
                                                .pointerInput(el.id, canvasSize) {
                                                    detectDragGestures(
                                                        onDragStart = { selectedElementId = el.id },
                                                        onDrag = { change, drag ->
                                                            change.consume()
                                                            val dx = drag.x / canvasSize.width.coerceAtLeast(1)
                                                            val dy = drag.y / canvasSize.height.coerceAtLeast(1)
                                                            elements = elements.map { item ->
                                                                if (item.id == el.id && item is ImageElement) {
                                                                    item.copy(
                                                                        xNorm = (item.xNorm + dx).coerceIn(0f, 0.9f),
                                                                        yNorm = (item.yNorm + dy).coerceIn(0f, 0.9f)
                                                                    )
                                                                } else item
                                                            }
                                                        }
                                                    )
                                                }
                                                .clickable { selectedElementId = el.id }
                                        ) {
                                            Image(
                                                bitmap = imgBmp.asImageBitmap(),
                                                contentDescription = if (el.isSignature) "Signature" else "Embedded image",
                                                modifier = Modifier.fillMaxSize(),
                                                contentScale = ContentScale.FillBounds
                                            )
                                        }
                                    }
                                }
                                is StickyNoteElement -> {
                                    val isSelected = el.id == selectedElementId
                                    val xPx = (el.xNorm * canvasSize.width).roundToInt()
                                    val yPx = (el.yNorm * canvasSize.height).roundToInt()
                                    Surface(
                                        modifier = Modifier
                                            .offset { IntOffset(xPx, yPx) }
                                            .width(120.dp)
                                            .pointerInput(el.id, canvasSize) {
                                                detectDragGestures(
                                                    onDragStart = { selectedElementId = el.id },
                                                    onDrag = { change, drag ->
                                                        change.consume()
                                                        val dx = drag.x / canvasSize.width.coerceAtLeast(1)
                                                        val dy = drag.y / canvasSize.height.coerceAtLeast(1)
                                                        elements = elements.map { item ->
                                                            if (item.id == el.id && item is StickyNoteElement) {
                                                                item.copy(
                                                                    xNorm = (item.xNorm + dx).coerceIn(0f, 0.85f),
                                                                    yNorm = (item.yNorm + dy).coerceIn(0f, 0.88f)
                                                                )
                                                            } else item
                                                        }
                                                    }
                                                )
                                            }
                                            .clickable { selectedElementId = el.id },
                                        shape = RoundedCornerShape(8.dp),
                                        color = Color(0xFFFEF3C7),
                                        border = BorderStroke(if (isSelected) 2.dp else 1.dp, Color(0xFFD97706))
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(6.dp),
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            verticalAlignment = Alignment.Top
                                        ) {
                                            Icon(
                                                Icons.Filled.StickyNote2,
                                                contentDescription = "Note",
                                                tint = Color(0xFFD97706),
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = el.comment,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = Color(0xFF0F172A),
                                                maxLines = 2
                                            )
                                        }
                                    }
                                }
                                else -> Unit
                            }
                        }
                    }
                }
                if (isSaving) {
                    CircularProgressIndicator()
                }
            }
        }
    }

    if (showTextDialog) {
        var textInput by remember { mutableStateOf("") }
        var sizeInput by remember { mutableFloatStateOf(activeFontSize) }
        AlertDialog(
            onDismissRequest = { showTextDialog = false },
            title = { Text(if (textDialogIsReplace) "Replace / Cover Text" else "Add Text to PDF") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (textDialogIsReplace) {
                        Text(
                            text = if (textLayerReport?.hasExtractableText == true) {
                                "Detected page text: \"${textLayerReport?.sampleSnippet?.take(80)}…\". Replacement covers the selected region cleanly."
                            } else {
                                "This page is a flattened/scanned image. An opaque white mask will cover the target area before placing your replacement text."
                            },
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    OutlinedTextField(
                        value = textInput,
                        onValueChange = { textInput = it },
                        label = { Text("Text content") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("editor_text_input")
                    )
                    Text("Font Size: ${sizeInput.toInt()} pt", style = MaterialTheme.typography.labelMedium)
                    Slider(value = sizeInput, onValueChange = { sizeInput = it }, valueRange = 8f..42f)
                }
            },
            confirmButton = {
                Button(
                    enabled = textInput.isNotBlank(),
                    onClick = {
                        activeFontSize = sizeInput
                        val el = TextElement(
                            pageIndex = currentPage,
                            xNorm = pendingTapNorm.first,
                            yNorm = pendingTapNorm.second,
                            text = textInput,
                            fontSizePt = sizeInput,
                            colorArgb = activeColorArgb,
                            coverBackgroundWhite = textDialogIsReplace
                        )
                        pushMutation(elements + el)
                        selectedElementId = el.id
                        activeTool = EditorTool.SELECT
                        showTextDialog = false
                    },
                    modifier = Modifier.testTag("editor_text_confirm")
                ) { Text("Place Text") }
            },
            dismissButton = {
                TextButton(onClick = { showTextDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showNoteDialog) {
        var noteTitle by remember { mutableStateOf("Comment") }
        var noteBody by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNoteDialog = false },
            title = { Text("Add Sticky Note / Comment") },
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
                        val el = StickyNoteElement(
                            pageIndex = currentPage,
                            xNorm = pendingTapNorm.first,
                            yNorm = pendingTapNorm.second,
                            author = noteTitle.ifBlank { "Note" },
                            comment = noteBody
                        )
                        pushMutation(elements + el)
                        selectedElementId = el.id
                        activeTool = EditorTool.SELECT
                        showNoteDialog = false
                    }
                ) { Text("Add Note") }
            },
            dismissButton = {
                TextButton(onClick = { showNoteDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showSignatureDialog) {
        SignatureStudioDialog(
            container = container,
            onDismiss = {
                showSignatureDialog = false
                activeTool = EditorTool.SELECT
            },
            onSignatureSelected = { sigFile ->
                val sigEl = ImageElement(
                    pageIndex = currentPage,
                    xNorm = 0.52f,
                    yNorm = 0.72f,
                    widthNorm = 0.34f,
                    heightNorm = 0.14f,
                    imagePath = sigFile.absolutePath,
                    isSignature = true
                )
                pushMutation(elements + sigEl)
                selectedElementId = sigEl.id
                showSignatureDialog = false
                activeTool = EditorTool.SELECT
                statusBanner = "Electronic signature placed — drag to move, use +/-/rotate to adjust"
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
                                onSavedOpenReader(saved.id)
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
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawLiveShape(
    kind: ShapeKind,
    start: Offset,
    end: Offset,
    color: Color
) {
    val stroke = Stroke(width = 4.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val left = min(start.x, end.x)
    val top = min(start.y, end.y)
    val w = kotlin.math.abs(end.x - start.x)
    val h = kotlin.math.abs(end.y - start.y)

    when (kind) {
        ShapeKind.RECTANGLE -> drawRect(color, topLeft = Offset(left, top), size = Size(w, h), style = stroke)
        ShapeKind.CIRCLE -> drawOval(color, topLeft = Offset(left, top), size = Size(w, h), style = stroke)
        ShapeKind.ARROW -> {
            drawLine(color, start, end, strokeWidth = 4.5f, cap = StrokeCap.Round)
            val angle = atan2((end.y - start.y).toDouble(), (end.x - start.x).toDouble())
            val headLen = 28.0
            val p1 = Offset(
                (end.x - headLen * cos(angle - PI / 6.0)).toFloat(),
                (end.y - headLen * sin(angle - PI / 6.0)).toFloat()
            )
            val p2 = Offset(
                (end.x - headLen * cos(angle + PI / 6.0)).toFloat(),
                (end.y - headLen * sin(angle + PI / 6.0)).toFloat()
            )
            drawLine(color, end, p1, strokeWidth = 4.5f, cap = StrokeCap.Round)
            drawLine(color, end, p2, strokeWidth = 4.5f, cap = StrokeCap.Round)
        }
    }
}
