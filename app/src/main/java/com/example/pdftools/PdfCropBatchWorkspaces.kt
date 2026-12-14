package com.example.pdftools

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.FolderOpen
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
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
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
import kotlinx.coroutines.launch
import java.io.File

private data class CropPresetOption(
    val label: String,
    val rect: NormalizedRect
)

private val PdfCropPresets = listOf(
    CropPresetOption("Full", NormalizedRect(0f, 0f, 1f, 1f)),
    CropPresetOption("Trim 5%", NormalizedRect(0.05f, 0.05f, 0.95f, 0.95f)),
    CropPresetOption("Trim 10%", NormalizedRect(0.10f, 0.10f, 0.90f, 0.90f)),
    CropPresetOption("Top Half", NormalizedRect(0.02f, 0.02f, 0.98f, 0.50f)),
    CropPresetOption("Bottom Half", NormalizedRect(0.02f, 0.50f, 0.98f, 0.98f)),
    CropPresetOption("1:1 Center", NormalizedRect(0.08f, 0.18f, 0.92f, 0.82f)),
    CropPresetOption("4:3 Center", NormalizedRect(0.04f, 0.14f, 0.96f, 0.86f))
)

// =========================================================================
// 3. PDF PAGE CROP WORKSPACE
// =========================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfPageCropScreen(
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

    var cropLeft by remember { mutableFloatStateOf(0.05f) }
    var cropTop by remember { mutableFloatStateOf(0.05f) }
    var cropRight by remember { mutableFloatStateOf(0.95f) }
    var cropBottom by remember { mutableFloatStateOf(0.95f) }
    var applyToAllPages by remember { mutableStateOf(true) }

    var isProcessing by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var exportSource by remember { mutableStateOf<ExportSource?>(null) }

    LaunchedEffect(initialDocumentId) {
        currentDoc = container.repository.getDocumentById(initialDocumentId)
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
                    .onSuccess { currentDoc = it; pageIndex = 0 }
                    .onFailure { errorMessage = it.localizedMessage }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("PDF Page Crop", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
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
                    IconButton(onClick = onBack, modifier = Modifier.testTag("crop_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { changePdfPicker.launch(arrayOf("application/pdf")) },
                        modifier = Modifier.testTag("crop_change_file")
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

            // Preset Ratios
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(PdfCropPresets) { preset ->
                    FilterChip(
                        selected = kotlin.math.abs(cropLeft - preset.rect.left) < 0.01f &&
                            kotlin.math.abs(cropTop - preset.rect.top) < 0.01f &&
                            kotlin.math.abs(cropRight - preset.rect.right) < 0.01f &&
                            kotlin.math.abs(cropBottom - preset.rect.bottom) < 0.01f,
                        onClick = {
                            cropLeft = preset.rect.left
                            cropTop = preset.rect.top
                            cropRight = preset.rect.right
                            cropBottom = preset.rect.bottom
                        },
                        label = { Text(preset.label) }
                    )
                }
            }

            // Live Page Preview with Crop Bounding Box Overlay
            Box(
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
                    Surface(shape = RoundedCornerShape(6.dp), modifier = Modifier.aspectRatio(aspect)) {
                        Box(Modifier.fillMaxSize()) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Page preview for crop",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.FillBounds
                            )
                            Canvas(Modifier.fillMaxSize()) {
                                val l = cropLeft * size.width
                                val t = cropTop * size.height
                                val r = cropRight * size.width
                                val b = cropBottom * size.height
                                val shade = Color.Black.copy(alpha = 0.52f)
                                drawRect(shade, Offset(0f, 0f), Size(size.width, t))
                                drawRect(shade, Offset(0f, b), Size(size.width, size.height - b))
                                drawRect(shade, Offset(0f, t), Size(l, b - t))
                                drawRect(shade, Offset(r, t), Size(size.width - r, b - t))
                                drawRect(
                                    color = Color(0xFF7C3AED),
                                    topLeft = Offset(l, t),
                                    size = Size((r - l).coerceAtLeast(1f), (b - t).coerceAtLeast(1f)),
                                    style = Stroke(width = 2.5.dp.toPx())
                                )
                            }
                        }
                    }
                } else {
                    CircularProgressIndicator()
                }
            }

            // Fine Bounding Box Controls + Scope Toggle
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { if (pageIndex > 0) pageIndex-- }, enabled = pageIndex > 0, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Filled.ChevronLeft, contentDescription = "Prev")
                        }
                        Text("Page ${pageIndex + 1}/$totalPages", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        IconButton(onClick = { if (pageIndex < totalPages - 1) pageIndex++ }, enabled = pageIndex < totalPages - 1, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Filled.ChevronRight, contentDescription = "Next")
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(if (applyToAllPages) "All Pages" else "This Page Only", style = MaterialTheme.typography.labelMedium)
                        Switch(checked = applyToAllPages, onCheckedChange = { applyToAllPages = it })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text("Left ${(cropLeft * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
                        Slider(value = cropLeft, onValueChange = { cropLeft = it.coerceAtMost(cropRight - 0.12f) }, valueRange = 0f..0.75f)
                    }
                    Column(Modifier.weight(1f)) {
                        Text("Right ${((1f - cropRight) * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
                        Slider(value = cropRight, onValueChange = { cropRight = it.coerceAtLeast(cropLeft + 0.12f) }, valueRange = 0.25f..1f)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text("Top ${(cropTop * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
                        Slider(value = cropTop, onValueChange = { cropTop = it.coerceAtMost(cropBottom - 0.12f) }, valueRange = 0f..0.75f)
                    }
                    Column(Modifier.weight(1f)) {
                        Text("Bottom ${((1f - cropBottom) * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
                        Slider(value = cropBottom, onValueChange = { cropBottom = it.coerceAtLeast(cropTop + 0.12f) }, valueRange = 0.25f..1f)
                    }
                }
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
                                "${doc.name.substringBeforeLast('.')}_Cropped",
                                "pdf"
                            )
                            val pages = PdfProEngine.cropPdfPages(
                                inputFile = File(doc.filePath),
                                cropRect = NormalizedRect(cropLeft, cropTop, cropRight, cropBottom),
                                applyToAllPages = applyToAllPages,
                                targetPageIndices0Based = setOf(pageIndex),
                                outputFile = dest
                            )
                            val saved = container.repository.registerLocalFile(
                                file = dest,
                                displayName = dest.name,
                                mimeType = "application/pdf",
                                pageCount = pages,
                                activityAction = "Cropped"
                            )
                            exportSource = ExportSource(
                                title = "Cropped PDF Ready",
                                summary = "${saved.name} • ${if (applyToAllPages) "All $pages page(s)" else "Page ${pageIndex + 1}"} cropped",
                                baseName = dest.nameWithoutExtension,
                                files = listOf(dest),
                                sourceKind = ExportSourceKind.PDF,
                                defaultFormat = ExportOutputFormat.PDF,
                                savedDocumentId = saved.id,
                                pageCount = pages
                            )
                        } catch (e: Exception) {
                            errorMessage = e.localizedMessage ?: "Crop failed."
                        } finally {
                            isProcessing = false
                        }
                    }
                },
                enabled = !isProcessing && currentDoc != null,
                modifier = Modifier.fillMaxWidth().testTag("crop_apply_btn")
            ) {
                if (isProcessing) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                } else {
                    Icon(Icons.Filled.Crop, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Apply Crop & Save")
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
// 4. BATCH PDF PROCESSING DIALOG (Merge, Compress, Rotate, Watermark, Rename)
// =========================================================================

@Composable
fun BatchPdfProcessorDialog(
    docs: List<DocumentEntity>,
    container: SfEditorContainer,
    onAddMorePdfs: () -> Unit,
    onReplacePdfs: () -> Unit,
    onDismiss: () -> Unit,
    onCompleted: (ExportSource, String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var selectedOp by remember { mutableStateOf(BatchPdfOperation.COMPRESS) }
    var compressLevel by remember { mutableStateOf(CompressionLevel.MEDIUM) }
    var rotateDegrees by remember { mutableIntStateOf(90) }
    var watermarkText by remember { mutableStateOf("CONFIDENTIAL") }
    var renamePrefix by remember { mutableStateOf("SF_Document") }
    var isRunning by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isRunning) onDismiss() },
        title = { Text("Batch PDF Processing (${docs.size} Files)") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                errorText?.let { SfStatusBanner(message = it, isError = true, onDismiss = { errorText = null }) }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onAddMorePdfs, enabled = !isRunning, modifier = Modifier.weight(1f)) {
                        Text("+ Add PDFs")
                    }
                    OutlinedButton(onClick = onReplacePdfs, enabled = !isRunning, modifier = Modifier.weight(1f)) {
                        Text("Change Files")
                    }
                }

                // Selected files compact summary
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                ) {
                    Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        docs.take(5).forEachIndexed { idx, d ->
                            Text("${idx + 1}. ${d.name}", style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (docs.size > 5) {
                            Text("+ ${docs.size - 5} more PDF(s)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }

                Text("Choose Batch Operation", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(BatchPdfOperation.entries) { op ->
                        FilterChip(
                            selected = selectedOp == op,
                            onClick = { selectedOp = op },
                            label = { Text(op.label.removePrefix("Batch ")) }
                        )
                    }
                }
                Text(selectedOp.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                when (selectedOp) {
                    BatchPdfOperation.COMPRESS -> {
                        CompressionLevel.entries.forEach { lvl ->
                            FilterChip(
                                selected = compressLevel == lvl,
                                onClick = { compressLevel = lvl },
                                label = { Text(lvl.label) }
                            )
                        }
                    }
                    BatchPdfOperation.ROTATE -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(90, 180, 270).forEach { deg ->
                                FilterChip(
                                    selected = rotateDegrees == deg,
                                    onClick = { rotateDegrees = deg },
                                    label = { Text("$deg°") }
                                )
                            }
                        }
                    }
                    BatchPdfOperation.WATERMARK -> {
                        OutlinedTextField(
                            value = watermarkText,
                            onValueChange = { watermarkText = it },
                            label = { Text("Watermark Text") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    BatchPdfOperation.RENAME -> {
                        OutlinedTextField(
                            value = renamePrefix,
                            onValueChange = { renamePrefix = it },
                            label = { Text("Filename Prefix (e.g. Exam_Form)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    BatchPdfOperation.MERGE -> Unit
                }

                if (isRunning) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text("Processing ${docs.size} PDF(s) offline…", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isRunning && docs.isNotEmpty() && (selectedOp != BatchPdfOperation.MERGE || docs.size >= 2),
                onClick = {
                    scope.launch {
                        isRunning = true
                        errorText = null
                        try {
                            val outFiles = mutableListOf<File>()
                            var firstSavedId: Long? = null
                            when (selectedOp) {
                                BatchPdfOperation.MERGE -> {
                                    val dest = container.fileManager.createUniqueFile(container.fileManager.documentsDir, "Batch_Merged", "pdf")
                                    val pages = PdfToolkitEngine.mergePdfs(docs.map { File(it.filePath) }, dest)
                                    val saved = container.repository.registerLocalFile(dest, dest.name, "application/pdf", pages, activityAction = "Batch Merged")
                                    outFiles.add(dest)
                                    firstSavedId = saved.id
                                }
                                BatchPdfOperation.COMPRESS -> {
                                    docs.forEach { d ->
                                        val dest = container.fileManager.createUniqueFile(container.fileManager.documentsDir, "${d.name.substringBeforeLast('.')}_Compressed", "pdf")
                                        PdfToolkitEngine.compressPdf(File(d.filePath), dest, compressLevel)
                                        val saved = container.repository.registerLocalFile(dest, dest.name, "application/pdf", d.pageCount, activityAction = "Batch Compressed")
                                        outFiles.add(dest)
                                        if (firstSavedId == null) firstSavedId = saved.id
                                    }
                                }
                                BatchPdfOperation.ROTATE -> {
                                    docs.forEach { d ->
                                        val dest = container.fileManager.createUniqueFile(container.fileManager.documentsDir, "${d.name.substringBeforeLast('.')}_Rot$rotateDegrees", "pdf")
                                        val pages = PdfToolkitEngine.rotatePdf(File(d.filePath), rotateDegrees, dest)
                                        val saved = container.repository.registerLocalFile(dest, dest.name, "application/pdf", pages, activityAction = "Batch Rotated")
                                        outFiles.add(dest)
                                        if (firstSavedId == null) firstSavedId = saved.id
                                    }
                                }
                                BatchPdfOperation.WATERMARK -> {
                                    val wm = watermarkText.ifBlank { "CONFIDENTIAL" }
                                    docs.forEach { d ->
                                        val dest = container.fileManager.createUniqueFile(container.fileManager.documentsDir, "${d.name.substringBeforeLast('.')}_Watermarked", "pdf")
                                        val pages = PdfToolkitEngine.addWatermark(inputFile = File(d.filePath), watermarkText = wm, outputFile = dest)
                                        val saved = container.repository.registerLocalFile(dest, dest.name, "application/pdf", pages, activityAction = "Batch Watermarked")
                                        outFiles.add(dest)
                                        if (firstSavedId == null) firstSavedId = saved.id
                                    }
                                }
                                BatchPdfOperation.RENAME -> {
                                    val prefix = container.fileManager.sanitizeFileName(renamePrefix.ifBlank { "SF_Document" })
                                    docs.forEachIndexed { idx, d ->
                                        val newBase = "${prefix}_${String.format("%02d", idx + 1)}"
                                        val dest = container.fileManager.createUniqueFile(container.fileManager.documentsDir, newBase, "pdf")
                                        File(d.filePath).copyTo(dest, overwrite = true)
                                        val saved = container.repository.registerLocalFile(dest, dest.name, "application/pdf", d.pageCount, activityAction = "Batch Renamed")
                                        outFiles.add(dest)
                                        if (firstSavedId == null) firstSavedId = saved.id
                                    }
                                }
                            }
                            val summary = "${selectedOp.label}: ${outFiles.size} output PDF(s) created"
                            val src = ExportSource(
                                title = "${selectedOp.label} Complete",
                                summary = summary,
                                baseName = outFiles.first().nameWithoutExtension,
                                files = outFiles,
                                sourceKind = if (outFiles.size == 1) ExportSourceKind.PDF else ExportSourceKind.OTHER_FILE,
                                defaultFormat = ExportOutputFormat.PDF,
                                savedDocumentId = firstSavedId,
                                pageCount = outFiles.size
                            )
                            onCompleted(src, summary)
                        } catch (e: Exception) {
                            errorText = e.localizedMessage ?: "Batch operation failed."
                        } finally {
                            isRunning = false
                        }
                    }
                },
                modifier = Modifier.testTag("batch_pdf_run_btn")
            ) {
                Text("Run Batch")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isRunning) { Text("Cancel") }
        }
    )
}
