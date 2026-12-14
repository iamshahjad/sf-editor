package com.example.pdftools

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Numbers
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.SfEditorContainer
import com.example.core.storage.ExportOutputFormat
import com.example.core.storage.ExportSource
import com.example.core.storage.ExportSourceKind
import com.example.core.ui.InSectionResultExportSheet
import com.example.core.ui.SfStatusBanner
import com.example.core.ui.rememberSinglePdfPicker
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.max

/**
 * Full-screen Side-by-Side PDF Comparison workspace with visual page thumbnails,
 * LCS line-level diff highlighting, and PDF report export.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfCompareScreen(
    container: SfEditorContainer,
    onBack: () -> Unit,
    onOpenReader: (Long) -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var fileA by remember { mutableStateOf<File?>(null) }
    var fileB by remember { mutableStateOf<File?>(null) }
    var report by remember { mutableStateOf<PdfComparisonReport?>(null) }
    var selectedPage by remember { mutableIntStateOf(1) }
    var showOnlyDiffs by remember { mutableStateOf(false) }
    var isComparing by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var thumbA by remember { mutableStateOf<Bitmap?>(null) }
    var thumbB by remember { mutableStateOf<Bitmap?>(null) }
    var exportSource by remember { mutableStateOf<ExportSource?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            thumbA?.recycle()
            thumbB?.recycle()
        }
    }

    val pickPdfA = rememberSinglePdfPicker(
        fileManager = container.fileManager,
        onPicked = { picked ->
            fileA = picked
            report = null
            errorMsg = null
        },
        onError = { errorMsg = it }
    )

    val pickPdfB = rememberSinglePdfPicker(
        fileManager = container.fileManager,
        onPicked = { picked ->
            fileB = picked
            report = null
            errorMsg = null
        },
        onError = { errorMsg = it }
    )

    LaunchedEffect(fileA, fileB, selectedPage, report) {
        val pageIdx = (selectedPage - 1).coerceAtLeast(0)
        thumbA?.recycle()
        thumbB?.recycle()
        thumbA = fileA?.let { f ->
            runCatching { PdfProEngine.renderPdfPagePreview(f, pageIdx, 420).first }.getOrNull()
        }
        thumbB = fileB?.let { f ->
            runCatching { PdfProEngine.renderPdfPagePreview(f, pageIdx, 420).first }.getOrNull()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Compare PDFs", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("pdf_compare_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (report != null) {
                        IconButton(
                            onClick = {
                                val r = report ?: return@IconButton
                                scope.launch {
                                    runCatching {
                                        val out = File(
                                            container.fileManager.tempDir,
                                            "PDF_Compare_Report_${System.currentTimeMillis()}.pdf"
                                        )
                                        val pages = PdfPhase2Engine.exportComparisonReportPdf(r, out)
                                        exportSource = ExportSource(
                                            title = "PDF Comparison Report",
                                            summary = "${r.changedPages} changed page(s) • +${r.totalAddedLines} / -${r.totalRemovedLines} lines",
                                            baseName = "PDF_Compare_Report",
                                            files = listOf(out),
                                            sourceKind = ExportSourceKind.PDF,
                                            defaultFormat = ExportOutputFormat.PDF,
                                            pageCount = pages
                                        )
                                    }.onFailure { errorMsg = it.message ?: "Failed to export report" }
                                }
                            },
                            modifier = Modifier.testTag("pdf_compare_export_btn")
                        ) {
                            Icon(Icons.Filled.Save, contentDescription = "Export Diff Report")
                        }
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            errorMsg?.let { msg ->
                item { SfStatusBanner(message = msg, isError = true, onDismiss = { errorMsg = null }) }
            }

            // Dual File Selector Row
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CompareFileSlotCard(
                        label = "Document A (Original)",
                        fileName = fileA?.name,
                        accent = Color(0xFF6D28D9),
                        modifier = Modifier.weight(1f).testTag("compare_pick_a"),
                        onClick = pickPdfA
                    )
                    CompareFileSlotCard(
                        label = "Document B (Revised)",
                        fileName = fileB?.name,
                        accent = Color(0xFF0EA5E9),
                        modifier = Modifier.weight(1f).testTag("compare_pick_b"),
                        onClick = pickPdfB
                    )
                }
            }

            item {
                Button(
                    onClick = {
                        val a = fileA
                        val b = fileB
                        if (a == null || b == null) {
                            errorMsg = "Please select both Document A and Document B first."
                            return@Button
                        }
                        scope.launch {
                            isComparing = true
                            errorMsg = null
                            runCatching {
                                val res = PdfPhase2Engine.comparePdfs(a, b)
                                report = res
                                selectedPage = res.pageDiffs.firstOrNull { it.hasDifferences }?.pageNumber ?: 1
                            }.onFailure { errorMsg = it.message ?: "Comparison failed" }
                            isComparing = false
                        }
                    },
                    enabled = !isComparing && fileA != null && fileB != null,
                    modifier = Modifier.fillMaxWidth().testTag("compare_run_button")
                ) {
                    if (isComparing) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Comparing Documents...")
                    } else {
                        Icon(Icons.Filled.Compare, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Compare Side-by-Side")
                    }
                }
            }

            report?.let { rep ->
                // Summary Strip
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f))
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            CompareStatPill("Changed Pages", "${rep.changedPages}/${max(rep.pageCountA, rep.pageCountB)}", Color(0xFF6D28D9))
                            CompareStatPill("Added Lines", "+${rep.totalAddedLines}", Color(0xFF15803D))
                            CompareStatPill("Removed Lines", "-${rep.totalRemovedLines}", Color(0xFFB91C1C))
                        }
                    }
                }

                // Page selector strip
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(rep.pageDiffs) { pd ->
                            FilterChip(
                                selected = selectedPage == pd.pageNumber,
                                onClick = { selectedPage = pd.pageNumber },
                                label = {
                                    Text(
                                        if (pd.hasDifferences) "P${pd.pageNumber} • Diff" else "P${pd.pageNumber} • Same",
                                        fontWeight = if (pd.hasDifferences) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                }
                            )
                        }
                    }
                }

                // Side-by-side rendered page preview
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SideBySideThumbBox("Doc A • Page $selectedPage", thumbA, Modifier.weight(1f))
                        SideBySideThumbBox("Doc B • Page $selectedPage", thumbB, Modifier.weight(1f))
                    }
                }

                // Filter toggle
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "Page $selectedPage Text Differences",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Only changes", style = MaterialTheme.typography.labelMedium)
                            Spacer(Modifier.width(6.dp))
                            Switch(checked = showOnlyDiffs, onCheckedChange = { showOnlyDiffs = it })
                        }
                    }
                }

                val currentDiff = rep.pageDiffs.firstOrNull { it.pageNumber == selectedPage }
                val visibleLines = currentDiff?.lines?.filter {
                    !showOnlyDiffs || it.kind != DiffLineKind.EQUAL
                }.orEmpty()

                if (visibleLines.isEmpty()) {
                    item {
                        Card(shape = RoundedCornerShape(14.dp)) {
                            Text(
                                if (currentDiff?.hasDifferences == false) {
                                    "No text differences detected on Page $selectedPage."
                                } else {
                                    "No selectable text on this page (may be scanned images)."
                                },
                                modifier = Modifier.padding(16.dp),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    items(visibleLines.take(250)) { line ->
                        val bg = when (line.kind) {
                            DiffLineKind.ADDED -> Color(0xFFDCFCE7)
                            DiffLineKind.REMOVED -> Color(0xFFFEE2E2)
                            DiffLineKind.EQUAL -> MaterialTheme.colorScheme.surface
                        }
                        val fg = when (line.kind) {
                            DiffLineKind.ADDED -> Color(0xFF14532D)
                            DiffLineKind.REMOVED -> Color(0xFF7F1D1D)
                            DiffLineKind.EQUAL -> MaterialTheme.colorScheme.onSurface
                        }
                        val marker = when (line.kind) {
                            DiffLineKind.ADDED -> "+"
                            DiffLineKind.REMOVED -> "-"
                            DiffLineKind.EQUAL -> " "
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = bg,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    marker,
                                    color = fg,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    line.text,
                                    color = fg,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f)
                                )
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
            onOpenInViewer = { docId ->
                exportSource = null
                onOpenReader(docId)
            }
        )
    }
}

@Composable
private fun CompareFileSlotCard(
    label: String,
    fileName: String?,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Filled.FolderOpen, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                Text(label, style = MaterialTheme.typography.labelMedium, color = accent, fontWeight = FontWeight.SemiBold)
            }
            Text(
                fileName ?: "Tap to select PDF",
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                color = if (fileName != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun CompareStatPill(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = color)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SideBySideThumbBox(label: String, bitmap: Bitmap?, modifier: Modifier = Modifier) {
    Card(modifier = modifier, shape = RoundedCornerShape(12.dp)) {
        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.74f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFFF1F5F9)),
                contentAlignment = Alignment.Center
            ) {
                if (bitmap != null && !bitmap.isRecycled) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = label,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Text("No page", style = MaterialTheme.typography.labelSmall, color = Color(0xFF64748B))
                }
            }
        }
    }
}

/**
 * Full-screen PDF Accessibility Checker workspace with score report, checklist,
 * 1-tap Metadata/Language Auto-Fix, and direct OCR trigger.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfAccessibilityScreen(
    container: SfEditorContainer,
    onBack: () -> Unit,
    onOpenOcr: () -> Unit,
    onOpenReader: (Long) -> Unit
) {
    BackHandler { onBack() }
    val scope = rememberCoroutineScope()

    var selectedFile by remember { mutableStateOf<File?>(null) }
    var report by remember { mutableStateOf<PdfAccessibilityReport?>(null) }
    var isScanning by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var showFixDialog by remember { mutableStateOf(false) }
    var exportSource by remember { mutableStateOf<ExportSource?>(null) }

    val pickPdf = rememberSinglePdfPicker(
        fileManager = container.fileManager,
        onPicked = { picked ->
            selectedFile = picked
            errorMsg = null
            scope.launch {
                isScanning = true
                runCatching {
                    report = PdfPhase2Engine.checkPdfAccessibility(picked)
                }.onFailure { errorMsg = it.message ?: "Accessibility scan failed" }
                isScanning = false
            }
        },
        onError = { errorMsg = it }
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("PDF Accessibility Checker", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("accessibility_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            errorMsg?.let { msg ->
                item { SfStatusBanner(message = msg, isError = true, onDismiss = { errorMsg = null }) }
            }

            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFFF3E8FF)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.AccessibilityNew, contentDescription = null, tint = Color(0xFF6D28D9))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                selectedFile?.name ?: "No PDF selected",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "Audits text layer, title, language tag, structure tree, and readability",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(onClick = pickPdf, modifier = Modifier.testTag("accessibility_pick_pdf")) {
                            Text(if (selectedFile == null) "Select PDF" else "Change")
                        }
                    }
                }
            }

            if (isScanning) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
            }

            report?.let { rep ->
                val scoreColor = when {
                    rep.scorePercent >= 80 -> Color(0xFF15803D)
                    rep.scorePercent >= 50 -> Color(0xFFD97706)
                    else -> Color(0xFFB91C1C)
                }
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = scoreColor.copy(alpha = 0.09f))
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("Accessibility Score", style = MaterialTheme.typography.labelLarge, color = scoreColor)
                                    Text(
                                        "${rep.scorePercent} / 100",
                                        style = MaterialTheme.typography.headlineMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = scoreColor
                                    )
                                }
                                Text(
                                    "${rep.pageCount} pages",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            LinearProgressIndicator(
                                progress = { rep.scorePercent / 100f },
                                modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
                                color = scoreColor
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { showFixDialog = true },
                                    modifier = Modifier.weight(1f).testTag("accessibility_autofix_btn")
                                ) {
                                    Icon(Icons.Filled.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Fix Metadata")
                                }
                                if (rep.scannedPageCount > 0 || !rep.hasTextLayer) {
                                    OutlinedButton(
                                        onClick = onOpenOcr,
                                        modifier = Modifier.weight(1f).testTag("accessibility_run_ocr_btn")
                                    ) {
                                        Icon(Icons.Filled.DocumentScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Run OCR")
                                    }
                                }
                            }
                        }
                    }
                }

                items(rep.checks) { item ->
                    val (icon, tint) = when (item.status) {
                        AccessibilityStatus.PASS -> Icons.Filled.CheckCircle to Color(0xFF15803D)
                        AccessibilityStatus.WARNING -> Icons.Filled.Warning to Color(0xFFD97706)
                        AccessibilityStatus.FAIL -> Icons.Filled.Error to Color(0xFFB91C1C)
                    }
                    Card(shape = RoundedCornerShape(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(icon, contentDescription = item.status.name, tint = tint)
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(item.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(item.detail, style = MaterialTheme.typography.bodySmall)
                                Text(
                                    "Recommendation: ${item.recommendation}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showFixDialog && selectedFile != null && report != null) {
        val current = report!!
        var titleInput by remember { mutableStateOf(current.currentTitle.ifBlank { selectedFile!!.nameWithoutExtension }) }
        var authorInput by remember { mutableStateOf(current.currentAuthor) }
        var langInput by remember { mutableStateOf(current.currentLanguage.ifBlank { "en-US" }) }

        AlertDialog(
            onDismissRequest = { showFixDialog = false },
            title = { Text("Fix Accessibility Metadata") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = titleInput,
                        onValueChange = { titleInput = it },
                        label = { Text("Document Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = authorInput,
                        onValueChange = { authorInput = it },
                        label = { Text("Author / Publisher") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = langInput,
                        onValueChange = { langInput = it },
                        label = { Text("Language Code (e.g., en-US, hi-IN)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val src = selectedFile ?: return@Button
                    showFixDialog = false
                    scope.launch {
                        runCatching {
                            val out = File(
                                container.fileManager.tempDir,
                                "${src.nameWithoutExtension}_Accessible_${System.currentTimeMillis()}.pdf"
                            )
                            val pages = PdfPhase2Engine.fixPdfAccessibilityMetadata(src, out, titleInput, authorInput, langInput)
                            selectedFile = out
                            report = PdfPhase2Engine.checkPdfAccessibility(out)
                            exportSource = ExportSource(
                                title = "Accessibility-Fixed PDF",
                                summary = "Updated Title, Language & DisplayDocTitle • $pages page(s)",
                                baseName = "${src.nameWithoutExtension}_Accessible",
                                files = listOf(out),
                                sourceKind = ExportSourceKind.PDF,
                                defaultFormat = ExportOutputFormat.PDF,
                                pageCount = pages
                            )
                        }.onFailure { errorMsg = it.message ?: "Failed to update metadata" }
                    }
                }) {
                    Text("Apply & Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showFixDialog = false }) { Text("Cancel") }
            }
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

/**
 * Reusable Bates Numbering configuration dialog supporting single or multi-PDF sequential stamping.
 */
@Composable
fun BatesNumberingDialog(
    fileNames: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (BatesConfig, Boolean) -> Unit
) {
    var prefix by remember { mutableStateOf("CASE-2026-") }
    var suffix by remember { mutableStateOf("") }
    var startStr by remember { mutableStateOf("1") }
    var digitsStr by remember { mutableStateOf("6") }
    var position by remember { mutableStateOf(BatesPosition.BOTTOM_RIGHT) }
    var mergeMulti by remember { mutableStateOf(fileNames.size > 1) }

    val startNum = startStr.toIntOrNull()?.coerceAtLeast(1) ?: 1
    val digits = digitsStr.toIntOrNull()?.coerceIn(3, 9) ?: 6
    val preview = PdfPhase2Engine.formatBatesStamp(prefix, startNum, digits, suffix)

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.Numbers, contentDescription = null) },
        title = { Text("Bates Numbering") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "${fileNames.size} PDF file(s) selected: ${fileNames.joinToString(", ").take(90)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFF3E8FF),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Live Bates Stamp Preview", style = MaterialTheme.typography.labelSmall, color = Color(0xFF6D28D9))
                        Text(preview, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, color = Color(0xFF1E1B4B))
                    }
                }
                OutlinedTextField(
                    value = prefix,
                    onValueChange = { prefix = it },
                    label = { Text("Prefix (e.g., EXH-, CASE-)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = suffix,
                    onValueChange = { suffix = it },
                    label = { Text("Suffix (Optional, e.g., -CONF)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = startStr,
                        onValueChange = { startStr = it.filter(Char::isDigit) },
                        label = { Text("Start #") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = digitsStr,
                        onValueChange = { digitsStr = it.filter(Char::isDigit) },
                        label = { Text("Digits (3–9)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Text("Stamp Position", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(BatesPosition.entries) { pos ->
                        FilterChip(
                            selected = position == pos,
                            onClick = { position = pos },
                            label = { Text(pos.label) }
                        )
                    }
                }
                if (fileNames.size > 1) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Combine into 1 sequential PDF", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = mergeMulti, onCheckedChange = { mergeMulti = it })
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        BatesConfig(
                            prefix = prefix,
                            suffix = suffix,
                            startNumber = startNum,
                            digits = digits,
                            position = position
                        ),
                        mergeMulti
                    )
                },
                modifier = Modifier.testTag("bates_confirm_button")
            ) {
                Text("Apply Bates")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

/**
 * Reusable PDF Booklet Imposition dialog showing exact two-up saddle-stitch spread mapping.
 */
@Composable
fun BookletCreatorDialog(
    fileName: String,
    pageCount: Int,
    onDismiss: () -> Unit,
    onConfirm: (showFoldGuide: Boolean) -> Unit
) {
    var showFoldGuide by remember { mutableStateOf(true) }
    val spreads = remember(pageCount) { PdfPhase2Engine.previewBookletSpreads(pageCount) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.MenuBook, contentDescription = null) },
        title = { Text("Create Printable PDF Booklet") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "$fileName • $pageCount page(s) → ${spreads.size} two-up Landscape A4 sheet sides (print double-sided, flip on short edge, and fold in half).",
                    style = MaterialTheme.typography.bodySmall
                )
                HorizontalDivider()
                Text("Imposition Sheet Order", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                spreads.take(8).forEach { sp ->
                    val side = if (sp.isFront) "Front" else "Back"
                    val leftLabel = sp.leftPage?.let { "P$it" } ?: "Blank"
                    val rightLabel = sp.rightPage?.let { "P$it" } ?: "Blank"
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFFF8FAFC))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Sheet ${sp.sheetNumber} ($side)", style = MaterialTheme.typography.labelSmall)
                        Text("[ $leftLabel  |  $rightLabel ]", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    }
                }
                if (spreads.size > 8) {
                    Text("+ ${spreads.size - 8} more spreads...", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Include dashed center fold guide", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = showFoldGuide, onCheckedChange = { showFoldGuide = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(showFoldGuide) },
                modifier = Modifier.testTag("booklet_confirm_button")
            ) {
                Text("Generate Booklet")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
