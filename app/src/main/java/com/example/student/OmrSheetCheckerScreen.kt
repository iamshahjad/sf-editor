package com.example.student

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.core.SfEditorContainer
import com.example.core.storage.ExportOutputFormat
import com.example.core.storage.ExportSource
import com.example.core.storage.ExportSourceKind
import com.example.core.ui.InSectionResultExportSheet
import com.example.core.ui.SfStatusBanner
import com.example.core.ui.rememberSingleImagePicker
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.ceil

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OmrSheetCheckerScreen(
    container: SfEditorContainer,
    onBack: () -> Unit,
    onOpenReader: (Long) -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var omrBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var tempCameraFile by remember { mutableStateOf<File?>(null) }
    var questionCount by remember { mutableIntStateOf(20) }
    var optionsCount by remember { mutableIntStateOf(4) }
    var columnsCount by remember { mutableIntStateOf(1) }
    var leftNorm by remember { mutableFloatStateOf(0.14f) }
    var topNorm by remember { mutableFloatStateOf(0.16f) }
    var rightNorm by remember { mutableFloatStateOf(0.92f) }
    var bottomNorm by remember { mutableFloatStateOf(0.88f) }
    var showGridAdjust by remember { mutableStateOf(false) }

    var markedAnswers by remember { mutableStateOf<Map<Int, String?>>(emptyMap()) }
    var answerKeyText by remember { mutableStateOf("") }
    var examTitle by remember { mutableStateOf("Practice OMR Test") }
    var positiveMarksStr by remember { mutableStateOf("4.0") }
    var negativeMarksStr by remember { mutableStateOf("1.0") }

    var scorecard by remember { mutableStateOf<OmrScorecardResult?>(null) }
    var isScanning by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var exportSource by remember { mutableStateOf<ExportSource?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            omrBitmap?.let { if (!it.isRecycled) it.recycle() }
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        val file = tempCameraFile
        if (success && file != null && file.exists()) {
            runCatching {
                val bmp = BitmapFactory.decodeFile(file.absolutePath)
                if (bmp != null) {
                    omrBitmap?.let { if (!it.isRecycled) it.recycle() }
                    omrBitmap = bmp
                    markedAnswers = emptyMap()
                    scorecard = null
                    statusMsg = "OMR photo captured! Align the purple grid box and tap Scan Bubbles."
                }
            }.onFailure { errorMsg = it.localizedMessage ?: "Failed to load captured OMR image." }
        }
    }

    fun launchCameraCapture() {
        val out = File(container.fileManager.tempDir, "omr_capture_${System.currentTimeMillis()}.jpg")
        tempCameraFile = out
        val uri = container.fileManager.getFileProviderUri(out)
        takePictureLauncher.launch(uri)
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) launchCameraCapture() else errorMsg = "Camera permission is required to capture an OMR sheet."
    }

    val pickGalleryOmr = rememberSingleImagePicker { uri ->
        scope.launch {
            runCatching {
                val bmp = container.fileManager.decodeSampledBitmapFromUri(uri, 1800)
                    ?: throw IllegalStateException("Could not decode image.")
                omrBitmap?.let { if (!it.isRecycled) it.recycle() }
                omrBitmap = bmp
                markedAnswers = emptyMap()
                scorecard = null
                statusMsg = "OMR sheet loaded! Align grid if needed, then tap Scan Bubbles."
            }.onFailure { errorMsg = it.localizedMessage ?: "Unable to load OMR image." }
        }
    }

    val optionLetters = remember(optionsCount) {
        if (optionsCount == 5) listOf("A", "B", "C", "D", "E") else listOf("A", "B", "C", "D")
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("OMR Sheet Checker", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("omr_back")) {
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
            errorMsg?.let { item { SfStatusBanner(message = it, isError = true, onDismiss = { errorMsg = null }) } }
            statusMsg?.let { item { SfStatusBanner(message = it, isError = false, onDismiss = { statusMsg = null }) } }

            // Capture / Pick OMR Sheet Row
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                                PackageManager.PERMISSION_GRANTED
                            if (granted) launchCameraCapture() else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                        },
                        modifier = Modifier.weight(1f).testTag("omr_capture_camera")
                    ) {
                        Icon(Icons.Filled.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Scan Camera")
                    }
                    OutlinedButton(
                        onClick = pickGalleryOmr,
                        modifier = Modifier.weight(1f).testTag("omr_pick_gallery")
                    ) {
                        Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Pick Photo")
                    }
                }
            }

            // Grid Preset Controls
            item {
                Card(shape = RoundedCornerShape(14.dp)) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("OMR Sheet Layout", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            OutlinedButton(onClick = { showGridAdjust = !showGridAdjust }) {
                                Icon(Icons.Filled.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (showGridAdjust) "Hide Bounds" else "Align Grid")
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(10, 20, 30, 50, 100).forEach { q ->
                                FilterChip(
                                    selected = questionCount == q,
                                    onClick = {
                                        questionCount = q
                                        columnsCount = when {
                                            q >= 80 -> 4
                                            q >= 40 -> 2
                                            else -> 1
                                        }
                                    },
                                    label = { Text("${q}Q") }
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = optionsCount == 4, onClick = { optionsCount = 4 }, label = { Text("A–D (4)") })
                            FilterChip(selected = optionsCount == 5, onClick = { optionsCount = 5 }, label = { Text("A–E (5)") })
                            FilterChip(selected = columnsCount == 1, onClick = { columnsCount = 1 }, label = { Text("1 Col") })
                            FilterChip(selected = columnsCount == 2, onClick = { columnsCount = 2 }, label = { Text("2 Cols") })
                            FilterChip(selected = columnsCount == 4, onClick = { columnsCount = 4 }, label = { Text("4 Cols") })
                        }
                        if (showGridAdjust) {
                            Text("Left Margin (${(leftNorm * 100).toInt()}%) — Right (${(rightNorm * 100).toInt()}%)", style = MaterialTheme.typography.labelSmall)
                            Slider(value = leftNorm, onValueChange = { leftNorm = it.coerceAtMost(rightNorm - 0.15f) }, valueRange = 0.02f..0.60f)
                            Slider(value = rightNorm, onValueChange = { rightNorm = it.coerceAtLeast(leftNorm + 0.15f) }, valueRange = 0.40f..0.98f)
                            Text("Top Margin (${(topNorm * 100).toInt()}%) — Bottom (${(bottomNorm * 100).toInt()}%)", style = MaterialTheme.typography.labelSmall)
                            Slider(value = topNorm, onValueChange = { topNorm = it.coerceAtMost(bottomNorm - 0.15f) }, valueRange = 0.02f..0.60f)
                            Slider(value = bottomNorm, onValueChange = { bottomNorm = it.coerceAtLeast(topNorm + 0.15f) }, valueRange = 0.40f..0.98f)
                        }
                    }
                }
            }

            // OMR Preview with live grid overlay
            omrBitmap?.let { bmp ->
                item {
                    Card(shape = RoundedCornerShape(14.dp)) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio((bmp.width.toFloat() / bmp.height.coerceAtLeast(1)).coerceIn(0.6f, 1.4f))
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFF0F172A))
                            ) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "Captured OMR sheet",
                                    contentScale = ContentScale.FillBounds,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val rl = leftNorm * size.width
                                    val rt = topNorm * size.height
                                    val rr = rightNorm * size.width
                                    val rb = bottomNorm * size.height
                                    drawRect(
                                        color = Color(0xFF7C3AED),
                                        topLeft = Offset(rl, rt),
                                        size = Size(rr - rl, rb - rt),
                                        style = Stroke(width = 4f)
                                    )
                                    val colW = (rr - rl) / columnsCount
                                    val rows = ceil(questionCount.toDouble() / columnsCount).toInt().coerceAtLeast(1)
                                    val rowH = (rb - rt) / rows
                                    for (c in 1 until columnsCount) {
                                        val x = rl + c * colW
                                        drawLine(Color(0xAA7C3AED), Offset(x, rt), Offset(x, rb), strokeWidth = 2f)
                                    }
                                    for (r in 1 until rows.coerceAtMost(35)) {
                                        val y = rt + r * rowH
                                        drawLine(Color(0x557C3AED), Offset(rl, y), Offset(rr, y), strokeWidth = 1f)
                                    }
                                }
                            }
                            Button(
                                onClick = {
                                    scope.launch {
                                        isScanning = true
                                        errorMsg = null
                                        runCatching {
                                            val cfg = OmrGridConfig(
                                                questionCount = questionCount,
                                                optionsCount = optionsCount,
                                                columnsCount = columnsCount,
                                                leftNorm = leftNorm,
                                                topNorm = topNorm,
                                                rightNorm = rightNorm,
                                                bottomNorm = bottomNorm
                                            )
                                            val detected = OmrSheetCheckerEngine.detectMarkedBubbles(bmp, cfg)
                                            markedAnswers = detected.associate { it.questionNumber to it.detectedOption }
                                            val filledCount = detected.count { it.detectedOption != null }
                                            statusMsg = "Detected $filledCount marked bubble(s) out of $questionCount questions. Tap any row below to verify/edit."
                                        }.onFailure { errorMsg = it.localizedMessage ?: "Bubble detection failed." }
                                        isScanning = false
                                    }
                                },
                                enabled = !isScanning,
                                modifier = Modifier.fillMaxWidth().testTag("omr_scan_bubbles_btn")
                            ) {
                                if (isScanning) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Detecting Filled Bubbles...")
                                } else {
                                    Icon(Icons.Filled.FactCheck, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Scan OMR Bubbles Offline")
                                }
                            }
                        }
                    }
                }
            }

            // Answer Key & Marking Scheme Card
            item {
                Card(shape = RoundedCornerShape(14.dp)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Answer Key & Negative Marking", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        OutlinedTextField(
                            value = examTitle,
                            onValueChange = { examTitle = it },
                            label = { Text("Exam / Test Name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = answerKeyText,
                            onValueChange = { answerKeyText = it },
                            label = { Text("Official Answer Key") },
                            placeholder = { Text("Paste e.g. ABCDABCD... or 1:A, 2:C, 3:B, 4:D") },
                            minLines = 2,
                            maxLines = 4,
                            modifier = Modifier.fillMaxWidth().testTag("omr_answer_key_input")
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = positiveMarksStr,
                                onValueChange = { positiveMarksStr = it },
                                label = { Text("+Marks (Correct)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = negativeMarksStr,
                                onValueChange = { negativeMarksStr = it },
                                label = { Text("-Negative (Wrong)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Button(
                            onClick = {
                                val parsedKey = OmrSheetCheckerEngine.parseAnswerKey(answerKeyText, questionCount)
                                if (parsedKey.isEmpty()) {
                                    errorMsg = "Enter a valid Answer Key first (e.g., ABCD... or 1:A, 2:B)."
                                    return@Button
                                }
                                val pos = positiveMarksStr.toDoubleOrNull() ?: 4.0
                                val neg = negativeMarksStr.toDoubleOrNull() ?: 1.0
                                scorecard = OmrSheetCheckerEngine.evaluateOmr(
                                    markedAnswers = markedAnswers,
                                    answerKey = parsedKey,
                                    questionCount = questionCount,
                                    positiveMarks = pos,
                                    negativeMarks = neg
                                )
                                errorMsg = null
                            },
                            modifier = Modifier.fillMaxWidth().testTag("omr_evaluate_score_btn")
                        ) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Calculate OMR Score")
                        }
                    }
                }
            }

            // Scorecard Result Card
            scorecard?.let { res ->
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFF3E8FF))
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("OMR Evaluation Scorecard", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color(0xFF4C1D95))
                            Text(
                                "${String.format("%.2f", res.totalScore)} / ${String.format("%.2f", res.maxScore)}",
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF6D28D9)
                            )
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                OmrStatBox("Correct", "${res.correctCount}", Color(0xFF15803D))
                                OmrStatBox("Wrong", "${res.wrongCount}", Color(0xFFB91C1C))
                                OmrStatBox("Skipped", "${res.unattemptedCount}", Color(0xFF475569))
                                OmrStatBox("Accuracy", "${String.format("%.0f", res.accuracyPercent)}%", Color(0xFF6D28D9))
                            }
                            Button(
                                onClick = {
                                    scope.launch {
                                        runCatching {
                                            val out = container.fileManager.createUniqueFile(
                                                container.fileManager.documentsDir,
                                                "OMR_Scorecard",
                                                "pdf"
                                            )
                                            val pages = OmrSheetCheckerEngine.exportOmrScorecardPdf(res, examTitle, out)
                                            val doc = container.repository.registerLocalFile(out, out.name, "application/pdf", pages)
                                            exportSource = ExportSource(
                                                title = "OMR Scorecard Ready",
                                                summary = "Score ${String.format("%.2f", res.totalScore)}/${String.format("%.0f", res.maxScore)} • ${res.correctCount} Correct",
                                                baseName = out.nameWithoutExtension,
                                                files = listOf(out),
                                                sourceKind = ExportSourceKind.PDF,
                                                defaultFormat = ExportOutputFormat.PDF,
                                                savedDocumentId = doc.id,
                                                pageCount = pages
                                            )
                                        }.onFailure { errorMsg = it.localizedMessage ?: "Export failed." }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().testTag("omr_export_scorecard_btn")
                            ) {
                                Icon(Icons.Filled.PictureAsPdf, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Download & Share OMR Scorecard PDF")
                            }
                        }
                    }
                }
            }

            // Interactive Detected / Editable Responses List
            if (markedAnswers.isNotEmpty() || omrBitmap == null) {
                item {
                    Text(
                        "Verify / Edit Marked Responses (Q1–Q${questionCount.coerceAtMost(50)})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                items((1..questionCount.coerceAtMost(50)).toList()) { qNum ->
                    val current = markedAnswers[qNum]
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                "Q$qNum",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.width(36.dp)
                            )
                            optionLetters.forEach { opt ->
                                FilterChip(
                                    selected = current == opt,
                                    onClick = {
                                        val next = if (current == opt) null else opt
                                        markedAnswers = markedAnswers + (qNum to next)
                                    },
                                    label = { Text(opt) }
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
private fun OmrStatBox(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = color)
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color(0xFF475569))
    }
}
