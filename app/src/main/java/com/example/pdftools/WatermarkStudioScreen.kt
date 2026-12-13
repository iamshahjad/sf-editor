package com.example.pdftools

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.core.SfEditorContainer
import com.example.core.database.DocumentEntity
import com.example.core.storage.ExportOutputFormat
import com.example.core.storage.ExportSource
import com.example.core.storage.ExportSourceKind
import com.example.core.ui.InSectionResultExportSheet
import com.example.core.ui.SfStatusBanner
import com.example.core.ui.rememberSingleImagePicker
import com.example.core.ui.takePersistableReadPermissionSafe
import com.example.pdfeditor.PdfEditorEngine
import com.example.pdfreader.PdfRendererEngine
import com.example.ui.theme.BrandBorderLight
import com.example.ui.theme.ExamLavender100
import com.example.ui.theme.ExamPurple600
import com.example.ui.theme.ExamPurple700
import com.example.ui.theme.PureWhite
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Interactive Visual Watermark Studio supporting:
 * 1. Add Watermark Mode: Tap-to-place & drag directly on PDF page, Text or Image/Logo,
 *    opacity/color/angle/size controls, Single / Multiple Grid / Full Page Tiled, and Page Range selector.
 * 2. Remove Watermark Mode: Tap any watermark on the PDF page to remove ALL matching instances across
 *    all pages (or current page only) at the PDFBox content-stream / XObject / annotation level,
 *    plus 1-tap "Scan & Remove All Watermarks" and Undo support.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WatermarkStudioScreen(
    documentId: Long,
    container: SfEditorContainer,
    onBack: () -> Unit,
    onSavedOpenReader: (Long) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val rendererEngine = remember { PdfRendererEngine(container.fileManager.tempDir) }

    var docEntity by remember { mutableStateOf<DocumentEntity?>(null) }
    var workingFile by remember { mutableStateOf<File?>(null) }
    var workingUndoStack by remember { mutableStateOf<List<File>>(emptyList()) }
    var removalRevision by remember { mutableIntStateOf(0) }

    var pageCount by remember { mutableIntStateOf(1) }
    var currentPage by remember { mutableIntStateOf(0) }
    var pageBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var pageWidthPt by remember { mutableFloatStateOf(612f) }

    var activeMode by remember { mutableStateOf(WatermarkStudioMode.ADD) }
    var addConfig by remember { mutableStateOf(WatermarkAddConfig()) }
    var removeScope by remember { mutableStateOf(WatermarkRemoveScope.ALL_PAGES) }
    var detectedWatermarks by remember { mutableStateOf<List<DetectedWatermarkElement>>(emptyList()) }
    var highlightedWatermarkId by remember { mutableStateOf<String?>(null) }

    var zoomScale by remember { mutableFloatStateOf(1.0f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    var controlsExpanded by remember { mutableStateOf(true) }

    var isBusy by remember { mutableStateOf(false) }
    var removalBannerText by remember { mutableStateOf<String?>(null) }
    var errorBanner by remember { mutableStateOf<String?>(null) }
    var completedExportSource by remember { mutableStateOf<ExportSource?>(null) }

    val logoImagePicker = rememberSingleImagePicker { uri ->
        scope.launch {
            isBusy = true
            try {
                val bmp = container.fileManager.decodeSampledBitmapFromUri(uri, 1000)
                if (bmp != null) {
                    val dest = container.fileManager.createUniqueFile(
                        container.fileManager.tempDir,
                        "wm_logo_${System.nanoTime()}",
                        "png"
                    )
                    withContext(Dispatchers.IO) {
                        FileOutputStream(dest).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    }
                    bmp.recycle()
                    addConfig = addConfig.copy(
                        contentType = WatermarkContentType.IMAGE,
                        imagePath = dest.absolutePath
                    )
                }
            } catch (e: Exception) {
                errorBanner = e.localizedMessage ?: "Failed to load watermark image."
            } finally {
                isBusy = false
            }
        }
    }

    suspend fun reloadWorkingPdf(file: File, targetPage: Int) {
        rendererEngine.close()
        when (val res = rendererEngine.openPdf(file)) {
            is PdfRendererEngine.OpenResult.Opened -> {
                pageCount = res.pageCount
                val safePage = targetPage.coerceIn(0, (res.pageCount - 1).coerceAtLeast(0))
                currentPage = safePage
                pageBitmap = rendererEngine.renderPage(safePage, 1280)
                val report = PdfEditorEngine.inspectPageTextLayer(file, safePage)
                pageWidthPt = report.pageWidthPt
            }
            is PdfRendererEngine.OpenResult.PasswordRequired -> {
                errorBanner = "This PDF is password-protected. Unlock it via PDF Tools -> Unlock PDF first."
            }
            is PdfRendererEngine.OpenResult.Error -> {
                errorBanner = res.message
            }
        }
    }

    // Fresh Change File launcher
    val changeFileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            context.takePersistableReadPermissionSafe(uri)
            scope.launch {
                isBusy = true
                errorBanner = null
                removalBannerText = null
                completedExportSource = null
                try {
                    val freshDoc = container.repository.importFromSafUri(uri)
                    val freshFile = File(freshDoc.filePath)
                    docEntity = freshDoc
                    workingUndoStack = emptyList()
                    detectedWatermarks = emptyList()
                    workingFile = freshFile
                    reloadWorkingPdf(freshFile, 0)
                    removalRevision++
                } catch (e: Exception) {
                    errorBanner = e.localizedMessage ?: "Failed to load selected PDF."
                } finally {
                    isBusy = false
                }
            }
        }
    }

    // Initial load
    LaunchedEffect(documentId) {
        isBusy = true
        val entity = container.repository.getDocumentById(documentId)
        docEntity = entity
        val file = entity?.let { File(it.filePath) }
        if (file != null && file.exists()) {
            workingFile = file
            reloadWorkingPdf(file, 0)
        } else {
            errorBanner = "Selected PDF file could not be loaded."
        }
        isBusy = false
    }

    // Re-render when page switches
    LaunchedEffect(currentPage, workingFile, removalRevision) {
        val file = workingFile ?: return@LaunchedEffect
        pageBitmap = rendererEngine.renderPage(currentPage, 1280)
        val report = PdfEditorEngine.inspectPageTextLayer(file, currentPage)
        pageWidthPt = report.pageWidthPt
        zoomScale = 1.0f
        panOffset = Offset.Zero
    }

    // Detect watermarks whenever viewing Remove Watermark mode (single deduplicated pass)
    LaunchedEffect(activeMode, currentPage, workingFile, removalRevision) {
        val file = workingFile ?: return@LaunchedEffect
        if (activeMode == WatermarkStudioMode.REMOVE) {
            isBusy = true
            detectedWatermarks = WatermarkStudioEngine.detectPageWatermarkElements(file, currentPage)
            isBusy = false
        }
    }

    DisposableEffect(Unit) {
        onDispose { scope.launch { rendererEngine.close() } }
    }

    BackHandler(onBack = onBack)

    fun executeRemoveMatching(target: DetectedWatermarkElement) {
        val current = workingFile ?: return
        scope.launch {
            isBusy = true
            errorBanner = null
            highlightedWatermarkId = target.id
            try {
                val outTmp = container.fileManager.createUniqueFile(
                    container.fileManager.tempDir,
                    "wm_cleaned_${System.nanoTime()}",
                    "pdf"
                )
                val result = WatermarkStudioEngine.removeMatchingWatermarks(
                    sourceFile = current,
                    outputFile = outTmp,
                    target = target,
                    scope = removeScope,
                    currentPageBitmap = pageBitmap
                )
                if (result.removedCount > 0) {
                    workingUndoStack = (workingUndoStack + current).takeLast(12)
                    workingFile = result.workingFile
                    reloadWorkingPdf(result.workingFile, currentPage)
                    removalRevision++
                    val scopePhrase = if (removeScope == WatermarkRemoveScope.ALL_PAGES) {
                        if (result.affectedPages == 1) "across 1 page" else "across ${result.affectedPages} pages"
                    } else {
                        "on page ${currentPage + 1}"
                    }
                    removalBannerText = "Removed ${result.removedCount} matching watermark(s) $scopePhrase"
                } else {
                    removalBannerText = "No removable watermark matched \"${target.text.take(24)}\"."
                }
            } catch (e: Exception) {
                errorBanner = e.localizedMessage ?: "Failed to remove watermark."
            } finally {
                highlightedWatermarkId = null
                isBusy = false
            }
        }
    }

    fun executeScanAndRemoveAll() {
        val current = workingFile ?: return
        scope.launch {
            isBusy = true
            errorBanner = null
            try {
                val outTmp = container.fileManager.createUniqueFile(
                    container.fileManager.tempDir,
                    "wm_autoclean_${System.nanoTime()}",
                    "pdf"
                )
                val result = WatermarkStudioEngine.scanAndRemoveAllWatermarks(
                    sourceFile = current,
                    outputFile = outTmp,
                    scope = removeScope,
                    currentPageIndex = currentPage,
                    currentPageBitmap = pageBitmap
                )
                if (result.removedCount > 0) {
                    workingUndoStack = (workingUndoStack + current).takeLast(12)
                    workingFile = result.workingFile
                    reloadWorkingPdf(result.workingFile, currentPage)
                    removalRevision++
                    removalBannerText = "Removed ${result.removedCount} detected watermark(s) across ${result.affectedPages} page(s)"
                } else {
                    removalBannerText = "No repeated or diagonal watermarks found automatically. Tap any watermark on the page to remove it manually."
                }
            } catch (e: Exception) {
                errorBanner = e.localizedMessage ?: "Auto watermark scan failed."
            } finally {
                isBusy = false
            }
        }
    }

    fun undoLastRemoval() {
        if (workingUndoStack.isEmpty()) return
        val prev = workingUndoStack.last()
        workingUndoStack = workingUndoStack.dropLast(1)
        scope.launch {
            isBusy = true
            workingFile = prev
            reloadWorkingPdf(prev, currentPage)
            removalRevision++
            removalBannerText = "Undid last watermark removal"
            isBusy = false
        }
    }

    fun saveAndExport() {
        val current = workingFile ?: return
        scope.launch {
            isBusy = true
            errorBanner = null
            try {
                val stem = (docEntity?.name ?: "Document").substringBeforeLast('.')
                val suffix = if (activeMode == WatermarkStudioMode.ADD) "Watermarked" else "Watermark_Cleaned"
                val dest = container.fileManager.createUniqueFile(
                    container.fileManager.documentsDir,
                    "${stem}_$suffix",
                    "pdf"
                )
                val pages = if (activeMode == WatermarkStudioMode.ADD) {
                    WatermarkStudioEngine.applyAddWatermark(
                        sourceFile = current,
                        outputFile = dest,
                        config = addConfig,
                        currentPageIndex = currentPage
                    )
                } else {
                    withContext(Dispatchers.IO) {
                        current.copyTo(dest, overwrite = true)
                    }
                    pageCount
                }
                val saved = container.repository.registerLocalFile(
                    file = dest,
                    displayName = dest.name,
                    mimeType = "application/pdf",
                    pageCount = pages
                )
                isBusy = false
                completedExportSource = ExportSource(
                    title = if (activeMode == WatermarkStudioMode.ADD) "Watermark Applied" else "Watermark Removed",
                    summary = "${saved.name} • $pages page(s)",
                    baseName = dest.nameWithoutExtension,
                    files = listOf(dest),
                    sourceKind = ExportSourceKind.PDF,
                    defaultFormat = ExportOutputFormat.PDF,
                    savedDocumentId = saved.id,
                    pageCount = pages
                )
            } catch (e: Exception) {
                isBusy = false
                errorBanner = e.localizedMessage ?: "Failed to save PDF."
            }
        }
    }

    val placements = remember(addConfig) { computeWatermarkPlacements(addConfig) }
    val logoPreviewBitmap = remember(addConfig.imagePath) {
        addConfig.imagePath?.let { path ->
            val f = File(path)
            if (f.exists()) BitmapFactory.decodeFile(f.absolutePath) else null
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Watermark Studio",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                        Text(
                            text = "${docEntity?.name?.substringBeforeLast('.') ?: "PDF"} • Page ${currentPage + 1}/$pageCount",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("wm_studio_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { changeFileLauncher.launch(arrayOf("application/pdf")) },
                        enabled = !isBusy,
                        modifier = Modifier.testTag("wm_change_file_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.FolderOpen,
                            contentDescription = "Change File",
                            tint = ExamPurple700
                        )
                    }
                    Button(
                        onClick = ::saveAndExport,
                        enabled = !isBusy && workingFile != null &&
                            (activeMode == WatermarkStudioMode.REMOVE ||
                                (addConfig.contentType == WatermarkContentType.TEXT && addConfig.text.isNotBlank()) ||
                                (addConfig.contentType == WatermarkContentType.IMAGE && addConfig.imagePath != null)),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ExamPurple600,
                            contentColor = PureWhite
                        ),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .testTag("wm_save_export_btn")
                    ) {
                        Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Save & Export", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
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
            // Mode Switcher Tabs: Add Watermark | Remove Watermark
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    WatermarkStudioMode.entries.forEach { mode ->
                        val selected = activeMode == mode
                        Surface(
                            onClick = { activeMode = mode },
                            shape = RoundedCornerShape(11.dp),
                            color = if (selected) ExamPurple600 else Color.Transparent,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 42.dp)
                                .testTag("wm_mode_${mode.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (mode == WatermarkStudioMode.ADD) Icons.Filled.AddCircleOutline else Icons.Filled.AutoFixHigh,
                                    contentDescription = null,
                                    tint = if (selected) PureWhite else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (selected) PureWhite else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            errorBanner?.let { err ->
                Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp)) {
                    SfStatusBanner(message = err, isError = true, onDismiss = { errorBanner = null })
                }
            }

            // Removal confirmation banner with inline Undo action
            removalBannerText?.let { msg ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ExamLavender100,
                    border = BorderStroke(1.dp, ExamPurple600.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = ExamPurple700,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                        if (workingUndoStack.isNotEmpty()) {
                            TextButton(
                                onClick = ::undoLastRemoval,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Undo", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // Interactive Zoomable PDF Page Preview Viewport
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 14.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFFE2E8F0)),
                contentAlignment = Alignment.Center
            ) {
                val bmp = pageBitmap
                if (bmp == null) {
                    CircularProgressIndicator(color = ExamPurple600)
                } else {
                    WatermarkPreviewCanvas(
                        pageBitmap = bmp,
                        pageWidthPt = pageWidthPt,
                        activeMode = activeMode,
                        addConfig = addConfig,
                        placements = placements,
                        logoPreviewBitmap = logoPreviewBitmap,
                        detectedWatermarks = detectedWatermarks,
                        highlightedWatermarkId = highlightedWatermarkId,
                        zoomScale = zoomScale,
                        panOffset = panOffset,
                        onTransformChange = { z, p -> zoomScale = z; panOffset = p },
                        onTapOrDragAddPosition = { nx, ny ->
                            addConfig = addConfig.copy(
                                positionPreset = WatermarkPositionPreset.TAP_CUSTOM,
                                patternMode = WatermarkPatternMode.SINGLE,
                                tapXNorm = nx,
                                tapYNorm = ny
                            )
                        },
                        onTapWatermarkToRemove = { elem ->
                            if (!isBusy) executeRemoveMatching(elem)
                        },
                        onTapEmptyInRemoveMode = {
                            removalBannerText = "No watermark at that spot — tap directly on a watermark or use Scan & Remove All."
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // Floating Page Switcher Pill (< 1 / N >)
                if (pageCount > 1) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color(0xCC110E2E),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            IconButton(
                                onClick = { if (currentPage > 0) currentPage-- },
                                enabled = currentPage > 0,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(Icons.Filled.KeyboardArrowLeft, contentDescription = "Previous page", tint = PureWhite)
                            }
                            Text(
                                text = "${currentPage + 1} / $pageCount",
                                style = MaterialTheme.typography.labelMedium,
                                color = PureWhite,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 6.dp)
                            )
                            IconButton(
                                onClick = { if (currentPage < pageCount - 1) currentPage++ },
                                enabled = currentPage < pageCount - 1,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(Icons.Filled.KeyboardArrowRight, contentDescription = "Next page", tint = PureWhite)
                            }
                        }
                    }
                }

                if (isBusy) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xCC110E2E)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                color = PureWhite,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(20.dp)
                            )
                            Text("Processing PDF…", color = PureWhite, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }

            // Collapsible Bottom Controls Sheet
            Surface(
                tonalElevation = 3.dp,
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                border = BorderStroke(1.dp, BrandBorderLight),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Compact Drawer Toggle Header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (activeMode == WatermarkStudioMode.ADD) {
                                "Watermark Options (${placements.size} per page)"
                            } else {
                                "Remove Watermark Controls"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = ExamPurple700
                        )
                        IconButton(
                            onClick = { controlsExpanded = !controlsExpanded },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = if (controlsExpanded) Icons.Filled.ExpandMore else Icons.Filled.ExpandLess,
                                contentDescription = if (controlsExpanded) "Collapse controls" else "Expand controls"
                            )
                        }
                    }
                    HorizontalDivider(color = BrandBorderLight, thickness = 0.8.dp)

                    if (controlsExpanded) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 290.dp)
                                .verticalScroll(rememberScrollState())
                        ) {
                            when (activeMode) {
                                WatermarkStudioMode.ADD -> {
                                    AddWatermarkControlPanel(
                                        config = addConfig,
                                        onConfigChange = { addConfig = it },
                                        onPickLogoImage = logoImagePicker
                                    )
                                }
                                WatermarkStudioMode.REMOVE -> {
                                    RemoveWatermarkControlPanel(
                                        removeScope = removeScope,
                                        detectedElements = detectedWatermarks,
                                        canUndo = workingUndoStack.isNotEmpty(),
                                        isBusy = isBusy,
                                        onScopeChange = { removeScope = it },
                                        onTapDetectedGroup = ::executeRemoveMatching,
                                        onScanAndRemoveAll = ::executeScanAndRemoveAll,
                                        onUndo = ::undoLastRemoval
                                    )
                                }
                            }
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
            onOpenInViewer = onSavedOpenReader
        )
    }
}

@Composable
private fun WatermarkPreviewCanvas(
    pageBitmap: Bitmap,
    pageWidthPt: Float,
    activeMode: WatermarkStudioMode,
    addConfig: WatermarkAddConfig,
    placements: List<WatermarkPlacementPoint>,
    logoPreviewBitmap: Bitmap?,
    detectedWatermarks: List<DetectedWatermarkElement>,
    highlightedWatermarkId: String?,
    zoomScale: Float,
    panOffset: Offset,
    onTransformChange: (Float, Offset) -> Unit,
    onTapOrDragAddPosition: (Float, Float) -> Unit,
    onTapWatermarkToRemove: (DetectedWatermarkElement) -> Unit,
    onTapEmptyInRemoveMode: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    var viewportSize by remember { mutableStateOf(IntSize(1, 1)) }

    val marginPx = with(density) { 8.dp.toPx() }
    val availW = (viewportSize.width - marginPx * 2f).coerceAtLeast(1f)
    val availH = (viewportSize.height - marginPx * 2f).coerceAtLeast(1f)
    val bmpW = pageBitmap.width.coerceAtLeast(1).toFloat()
    val bmpH = pageBitmap.height.coerceAtLeast(1).toFloat()
    val fitScale = min(availW / bmpW, availH / bmpH)
    val pageW = (bmpW * fitScale).coerceAtLeast(1f)
    val pageH = (bmpH * fitScale).coerceAtLeast(1f)
    val pageWDp = with(density) { pageW.toDp() }
    val pageHDp = with(density) { pageH.toDp() }

    val latestMode by rememberUpdatedState(activeMode)
    val latestZoom by rememberUpdatedState(zoomScale)
    val latestPan by rememberUpdatedState(panOffset)
    val latestAddConfig by rememberUpdatedState(addConfig)
    val latestPlacements by rememberUpdatedState(placements)
    val latestDetected by rememberUpdatedState(detectedWatermarks)

    fun clampPan(raw: Offset, scale: Float): Offset {
        val maxX = ((pageW * scale - viewportSize.width) / 2f).coerceAtLeast(0f) + pageW * 0.22f
        val maxY = ((pageH * scale - viewportSize.height) / 2f).coerceAtLeast(0f) + pageH * 0.22f
        return Offset(raw.x.coerceIn(-maxX, maxX), raw.y.coerceIn(-maxY, maxY))
    }

    fun viewportToPageNorm(pos: Offset, scale: Float, pan: Offset): Pair<Float, Float> {
        val cx = viewportSize.width / 2f
        val cy = viewportSize.height / 2f
        val localX = (pos.x - cx - pan.x) / scale + pageW / 2f
        val localY = (pos.y - cy - pan.y) / scale + pageH / 2f
        return (localX / pageW) to (localY / pageH)
    }

    Box(
        modifier = modifier
            .clipToBounds()
            .onSizeChanged { viewportSize = it }
            .testTag("wm_preview_canvas")
            .pointerInput(pageW, pageH, viewportSize) {
                val touchSlop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val downPos = down.position
                    val downNorm = viewportToPageNorm(downPos, latestZoom, latestPan)
                    var isMultiTouch = false
                    var hasDragged = false

                    val singlePt = latestPlacements.firstOrNull()
                    val draggingSingleWatermark = latestMode == WatermarkStudioMode.ADD &&
                        latestAddConfig.patternMode == WatermarkPatternMode.SINGLE &&
                        singlePt != null &&
                        abs(downNorm.first - singlePt.xNorm) < 0.24f &&
                        abs(downNorm.second - singlePt.yNorm) < 0.18f

                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.size >= 2) {
                            isMultiTouch = true
                            val zc = event.calculateZoom()
                            val pc = event.calculatePan()
                            val centroid = event.calculateCentroid(useCurrent = false)
                            val newScale = (latestZoom * zc).coerceIn(1.0f, 4.0f)
                            val ratio = newScale / latestZoom
                            val focal = centroid - Offset(viewportSize.width / 2f, viewportSize.height / 2f)
                            val nextPan = clampPan((latestPan - focal) * ratio + focal + pc, newScale)
                            onTransformChange(newScale, nextPan)
                            event.changes.forEach { it.consume() }
                        } else if (pressed.size == 1 && !isMultiTouch) {
                            val ch = pressed.first()
                            val delta = ch.positionChange()
                            if (!hasDragged && (ch.position - downPos).getDistance() > touchSlop) {
                                hasDragged = true
                            }
                            if (hasDragged) {
                                ch.consume()
                                if (draggingSingleWatermark) {
                                    val pt = viewportToPageNorm(ch.position, latestZoom, latestPan)
                                    onTapOrDragAddPosition(
                                        pt.first.coerceIn(0.06f, 0.94f),
                                        pt.second.coerceIn(0.06f, 0.94f)
                                    )
                                } else {
                                    onTransformChange(latestZoom, clampPan(latestPan + delta, latestZoom))
                                }
                            }
                        }
                        if (pressed.isEmpty()) break
                    }

                    if (!isMultiTouch && !hasDragged) {
                        val nx = downNorm.first.coerceIn(0.06f, 0.94f)
                        val ny = downNorm.second.coerceIn(0.06f, 0.94f)
                        when (latestMode) {
                            WatermarkStudioMode.ADD -> {
                                onTapOrDragAddPosition(nx, ny)
                            }
                            WatermarkStudioMode.REMOVE -> {
                                // Prefer likely watermarks first, then any detected text/image/stamp hit
                                val padX = 0.025f
                                val padY = 0.020f
                                val hitLikely = latestDetected
                                    .filter { it.isLikelyWatermark }
                                    .firstOrNull { w ->
                                        nx >= (w.leftNorm - padX) && nx <= (w.rightNorm + padX) &&
                                            ny >= (w.topNorm - padY) && ny <= (w.bottomNorm + padY)
                                    }
                                val hitAny = hitLikely ?: latestDetected.firstOrNull { w ->
                                    nx >= (w.leftNorm - padX) && nx <= (w.rightNorm + padX) &&
                                        ny >= (w.topNorm - padY) && ny <= (w.bottomNorm + padY)
                                }
                                if (hitAny != null) {
                                    onTapWatermarkToRemove(hitAny)
                                } else {
                                    onTapEmptyInRemoveMode()
                                }
                            }
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(pageWDp, pageHDp)
                .graphicsLayer {
                    scaleX = zoomScale
                    scaleY = zoomScale
                    translationX = panOffset.x
                    translationY = panOffset.y
                }
                .background(Color.White)
        ) {
            // PDF Page Bitmap
            Image(
                bitmap = pageBitmap.asImageBitmap(),
                contentDescription = "PDF preview page",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.FillBounds
            )

            // Mode-Specific Interactive Overlay
            if (activeMode == WatermarkStudioMode.ADD) {
                val ptToPx = pageW / pageWidthPt.coerceAtLeast(100f)
                val fontSp = with(density) { (addConfig.fontSizePt * ptToPx).toSp() }
                val logoW = (addConfig.imageSizeNorm * pageW).coerceAtLeast(24f)
                val logoAspect = if (logoPreviewBitmap != null && logoPreviewBitmap.width > 0) {
                    logoPreviewBitmap.height.toFloat() / logoPreviewBitmap.width.toFloat()
                } else 0.5f
                val logoH = (logoW * logoAspect).coerceAtLeast(16f)
                val logoWDp = with(density) { logoW.toDp() }
                val logoHDp = with(density) { logoH.toDp() }

                placements.forEach { pt ->
                    val cxPx = pt.xNorm * pageW
                    val cyPx = pt.yNorm * pageH
                    when (addConfig.contentType) {
                        WatermarkContentType.TEXT -> {
                            val label = addConfig.text.ifBlank { "CONFIDENTIAL" }
                            val estW = (label.length * addConfig.fontSizePt * 0.62f * ptToPx)
                                .coerceIn(48f, pageW * 0.96f)
                            val estH = (addConfig.fontSizePt * 1.45f * ptToPx).coerceAtLeast(24f)
                            Box(
                                modifier = Modifier
                                    .offset {
                                        IntOffset(
                                            (cxPx - estW / 2f).roundToInt(),
                                            (cyPx - estH / 2f).roundToInt()
                                        )
                                    }
                                    .size(
                                        width = with(density) { estW.toDp() },
                                        height = with(density) { estH.toDp() }
                                    )
                                    .rotate(pt.angleDeg)
                                    .alpha(addConfig.opacity.coerceIn(0.10f, 1.0f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    color = Color(addConfig.colorArgb),
                                    fontSize = fontSp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2
                                )
                            }
                        }

                        WatermarkContentType.IMAGE -> {
                            if (logoPreviewBitmap != null) {
                                Box(
                                    modifier = Modifier
                                        .offset {
                                            IntOffset(
                                                (cxPx - logoW / 2f).roundToInt(),
                                                (cyPx - logoH / 2f).roundToInt()
                                            )
                                        }
                                        .size(logoWDp, logoHDp)
                                        .rotate(pt.angleDeg)
                                        .alpha(addConfig.opacity.coerceIn(0.10f, 1.0f))
                                ) {
                                    Image(
                                        bitmap = logoPreviewBitmap.asImageBitmap(),
                                        contentDescription = "Watermark logo preview",
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Fit
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                // Remove Watermark Mode: subtle dashed outlines over likely watermark elements
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val dash = Stroke(
                        width = (1.5f / zoomScale).coerceAtLeast(0.5f),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(7f / zoomScale, 4f / zoomScale))
                    )
                    detectedWatermarks.filter { it.isLikelyWatermark || it.id == highlightedWatermarkId }.forEach { wm ->
                        val isHl = wm.id == highlightedWatermarkId
                        val l = wm.leftNorm * size.width
                        val t = wm.topNorm * size.height
                        val w = wm.widthNorm * size.width
                        val h = wm.heightNorm * size.height
                        drawRect(
                            color = if (isHl) ExamPurple600.copy(alpha = 0.25f) else ExamPurple600.copy(alpha = 0.08f),
                            topLeft = Offset(l, t),
                            size = Size(w, h)
                        )
                        drawRect(
                            color = if (isHl) ExamPurple700 else ExamPurple600.copy(alpha = 0.65f),
                            topLeft = Offset(l, t),
                            size = Size(w, h),
                            style = dash
                        )
                    }
                }
            }
        }

        // Zoom Reset Pill
        if (zoomScale > 1.05f || abs(panOffset.x) > 12f || abs(panOffset.y) > 12f) {
            Surface(
                onClick = { onTransformChange(1.0f, Offset.Zero) },
                shape = RoundedCornerShape(16.dp),
                color = Color(0xCC110E2E),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
            ) {
                Text(
                    text = String.format(Locale.US, "%.1fx • Reset", zoomScale),
                    style = MaterialTheme.typography.labelSmall,
                    color = PureWhite,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }
    }
}
