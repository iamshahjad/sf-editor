package com.example.student

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Save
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.SfEditorContainer
import com.example.core.storage.ExportOutputFormat
import com.example.core.storage.ExportSource
import com.example.core.storage.ExportSourceKind
import com.example.core.ui.InSectionResultExportSheet
import com.example.core.ui.SfStatusBanner
import com.example.core.ui.rememberSingleImagePicker
import com.example.core.ui.rememberSinglePdfPicker
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min

enum class ExamBoard(val label: String, val subtitle: String) {
    UPSC("UPSC", "CSE / NDA / CDS / CAPF"),
    BPSC("BPSC", "Combined / TRE / Bihar Exams"),
    SSC("SSC", "CGL / CHSL / MTS / GD"),
    IBPS("IBPS / SBI", "PO / Clerk / RRB Banking"),
    RAILWAY("Railway RRB", "NTPC / ALP / Group D"),
    NTA("NTA", "JEE / NEET / CUET / UGC NET")
}

enum class ExamAssetKind(val label: String) {
    PHOTO("Candidate Photo"),
    SIGNATURE("Signature"),
    CERTIFICATE("Certificate PDF")
}

data class ExamFormSpec(
    val board: ExamBoard,
    val kind: ExamAssetKind,
    val widthPx: Int,
    val heightPx: Int,
    val dpi: Int,
    val minKb: Int,
    val maxKb: Int,
    val outputFormatLabel: String,
    val tip: String
)

private val ExamFormPresets: List<ExamFormSpec> = listOf(
    // UPSC
    ExamFormSpec(ExamBoard.UPSC, ExamAssetKind.PHOTO, 550, 550, 300, 20, 300, "JPG", "Square 550×550 px (350–1000px allowed), 20–300 KB, white background"),
    ExamFormSpec(ExamBoard.UPSC, ExamAssetKind.SIGNATURE, 550, 350, 300, 20, 300, "JPG", "Black ink on plain white paper, 20–300 KB"),
    ExamFormSpec(ExamBoard.UPSC, ExamAssetKind.CERTIFICATE, 1240, 1754, 150, 20, 300, "PDF", "Photo ID / Caste / Degree PDF strictly under 300 KB"),
    // BPSC
    ExamFormSpec(ExamBoard.BPSC, ExamAssetKind.PHOTO, 250, 250, 200, 10, 25, "JPG", "250×250 px, strictly under 25 KB for BPSC OTR"),
    ExamFormSpec(ExamBoard.BPSC, ExamAssetKind.SIGNATURE, 220, 100, 200, 5, 15, "JPG", "220×100 px (English/Hindi signature), strictly under 15 KB"),
    ExamFormSpec(ExamBoard.BPSC, ExamAssetKind.CERTIFICATE, 1000, 1414, 150, 10, 100, "PDF", "Domicile / EWS / Marksheet PDF compressed under 100 KB"),
    // SSC
    ExamFormSpec(ExamBoard.SSC, ExamAssetKind.PHOTO, 276, 354, 200, 20, 50, "JPG", "3.5 × 4.5 cm at 200 DPI (276×354 px), 20–50 KB"),
    ExamFormSpec(ExamBoard.SSC, ExamAssetKind.SIGNATURE, 315, 157, 200, 10, 20, "JPG", "4.0 × 2.0 cm at 200 DPI (315×157 px), 10–20 KB"),
    ExamFormSpec(ExamBoard.SSC, ExamAssetKind.CERTIFICATE, 1240, 1754, 150, 20, 200, "PDF", "Supporting certificate PDF under 200 KB"),
    // IBPS / SBI
    ExamFormSpec(ExamBoard.IBPS, ExamAssetKind.PHOTO, 200, 230, 200, 20, 50, "JPG", "200×230 px at 200 DPI, 20–50 KB"),
    ExamFormSpec(ExamBoard.IBPS, ExamAssetKind.SIGNATURE, 140, 60, 200, 10, 20, "JPG", "140×60 px at 200 DPI, 10–20 KB (no ALL CAPS)"),
    ExamFormSpec(ExamBoard.IBPS, ExamAssetKind.CERTIFICATE, 1000, 1414, 150, 20, 200, "PDF", "Handwritten declaration / Thumb / Certificate under 200 KB"),
    // Railway RRB
    ExamFormSpec(ExamBoard.RAILWAY, ExamAssetKind.PHOTO, 320, 240, 200, 30, 70, "JPG", "35×45 mm photo, 30–70 KB, plain light background"),
    ExamFormSpec(ExamBoard.RAILWAY, ExamAssetKind.SIGNATURE, 300, 120, 200, 30, 49, "JPG", "Running hand signature, 30–49 KB"),
    ExamFormSpec(ExamBoard.RAILWAY, ExamAssetKind.CERTIFICATE, 1240, 1754, 150, 30, 300, "PDF", "SC/ST/OBC/EBC or Marksheet PDF under 300 KB"),
    // NTA (JEE / NEET / CUET / UGC NET)
    ExamFormSpec(ExamBoard.NTA, ExamAssetKind.PHOTO, 276, 354, 200, 10, 200, "JPG", "Passport photo (80% face visible), 10–200 KB"),
    ExamFormSpec(ExamBoard.NTA, ExamAssetKind.SIGNATURE, 280, 110, 200, 4, 30, "JPG", "Clear signature on white paper, 4–30 KB"),
    ExamFormSpec(ExamBoard.NTA, ExamAssetKind.CERTIFICATE, 1240, 1754, 150, 50, 300, "PDF", "Category / PwD / Class 10 Certificate PDF, 50–300 KB")
)

private data class ProcessedExamAsset(
    val file: File,
    val sizeKb: Double,
    val widthPx: Int,
    val heightPx: Int,
    val dpi: Int,
    val isPdf: Boolean,
    val previewBitmap: Bitmap?
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmartExamFormAssistantScreen(
    container: SfEditorContainer,
    onBack: () -> Unit,
    onOpenReader: (Long) -> Unit
) {
    BackHandler { onBack() }
    val scope = rememberCoroutineScope()

    var selectedBoard by remember { mutableStateOf(ExamBoard.UPSC) }
    var selectedKind by remember { mutableStateOf(ExamAssetKind.PHOTO) }
    var processed by remember { mutableStateOf<ProcessedExamAsset?>(null) }
    var isProcessing by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var exportSource by remember { mutableStateOf<ExportSource?>(null) }

    val activeSpec = remember(selectedBoard, selectedKind) {
        ExamFormPresets.first { it.board == selectedBoard && it.kind == selectedKind }
    }

    DisposableEffect(Unit) {
        onDispose {
            processed?.previewBitmap?.let { if (!it.isRecycled) it.recycle() }
        }
    }

    val pickImage = rememberSingleImagePicker { uri ->
        scope.launch {
            isProcessing = true
            errorMsg = null
            statusMsg = null
            runCatching {
                val bmp = container.fileManager.decodeSampledBitmapFromUri(uri, 2200)
                    ?: throw IllegalStateException("Unable to decode image.")
                val res = if (activeSpec.kind == ExamAssetKind.CERTIFICATE) {
                    buildCompliantCertificatePdfFromBitmap(bmp, activeSpec, container.fileManager.tempDir)
                } else {
                    buildCompliantExamJpeg(bmp, activeSpec, container.fileManager.tempDir)
                }
                bmp.recycle()
                processed?.previewBitmap?.let { if (!it.isRecycled) it.recycle() }
                processed = res
                statusMsg = "Ready! ${String.format("%.1f", res.sizeKb)} KB • ${res.widthPx}×${res.heightPx} px @ ${res.dpi} DPI"
            }.onFailure { errorMsg = it.localizedMessage ?: "Processing failed." }
            isProcessing = false
        }
    }

    val pickPdfForCert = rememberSinglePdfPicker(
        fileManager = container.fileManager,
        onPicked = { file ->
            scope.launch {
                isProcessing = true
                errorMsg = null
                statusMsg = null
                runCatching {
                    val res = compressCertificatePdfToExamSpec(file, activeSpec, container.fileManager.tempDir)
                    processed?.previewBitmap?.let { if (!it.isRecycled) it.recycle() }
                    processed = res
                    statusMsg = "Certificate PDF ready: ${String.format("%.1f", res.sizeKb)} KB (limit ${activeSpec.maxKb} KB)"
                }.onFailure { errorMsg = it.localizedMessage ?: "PDF compression failed." }
                isProcessing = false
            }
        },
        onError = { errorMsg = it }
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Smart Exam Form Assistant", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("exam_form_back")) {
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

            item {
                Text("1. Select Competitive Exam", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ExamBoard.entries) { board ->
                        FilterChip(
                            selected = selectedBoard == board,
                            onClick = {
                                selectedBoard = board
                                processed = null
                            },
                            label = { Text(board.label) },
                            modifier = Modifier.testTag("exam_board_${board.name.lowercase()}")
                        )
                    }
                }
            }

            item {
                Text("2. Select Form Document Type", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExamAssetKind.entries.forEach { kind ->
                        FilterChip(
                            selected = selectedKind == kind,
                            onClick = {
                                selectedKind = kind
                                processed = null
                            },
                            label = { Text(kind.label, maxLines = 1) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Spec Blueprint Card
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(
                                when (activeSpec.kind) {
                                    ExamAssetKind.PHOTO -> Icons.Filled.PhotoCamera
                                    ExamAssetKind.SIGNATURE -> Icons.Filled.Draw
                                    ExamAssetKind.CERTIFICATE -> Icons.Filled.Badge
                                },
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                "${activeSpec.board.label} • ${activeSpec.kind.label}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(activeSpec.board.subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            SpecBadge("Dimensions", "${activeSpec.widthPx}×${activeSpec.heightPx} px")
                            SpecBadge("DPI", "${activeSpec.dpi} DPI")
                            SpecBadge("Size Limit", "${activeSpec.minKb}–${activeSpec.maxKb} KB")
                            SpecBadge("Format", activeSpec.outputFormatLabel)
                        }
                        Text(activeSpec.tip, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            // Pick Input Buttons
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = pickImage,
                        enabled = !isProcessing,
                        modifier = Modifier.weight(1f).testTag("exam_form_pick_image")
                    ) {
                        Icon(Icons.Filled.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (activeSpec.kind == ExamAssetKind.CERTIFICATE) "Image → Cert PDF" else "Pick & Auto-Resize")
                    }
                    if (activeSpec.kind == ExamAssetKind.CERTIFICATE) {
                        OutlinedButton(
                            onClick = pickPdfForCert,
                            enabled = !isProcessing,
                            modifier = Modifier.weight(1f).testTag("exam_form_pick_pdf")
                        ) {
                            Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Compress PDF")
                        }
                    }
                }
            }

            if (isProcessing) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
            }

            processed?.let { res ->
                item {
                    val sizeOk = res.sizeKb <= activeSpec.maxKb + 0.5
                    Card(shape = RoundedCornerShape(16.dp)) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            res.previewBitmap?.let { bmp ->
                                if (!bmp.isRecycled) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "Processed exam asset preview",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(180.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(androidx.compose.ui.graphics.Color(0xFFF1F5F9))
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                ComplianceChip("Dimensions", "${res.widthPx}×${res.heightPx}", true)
                                ComplianceChip("DPI Header", "${res.dpi} DPI", true)
                                ComplianceChip("Size", "${String.format("%.1f", res.sizeKb)} KB", sizeOk)
                            }
                            Button(
                                onClick = {
                                    exportSource = ExportSource(
                                        title = "${activeSpec.board.label} ${activeSpec.kind.label} Ready",
                                        summary = "${String.format("%.1f", res.sizeKb)} KB • ${res.widthPx}×${res.heightPx} px @ ${res.dpi} DPI",
                                        baseName = "${activeSpec.board.name}_${activeSpec.kind.name}",
                                        files = listOf(res.file),
                                        sourceKind = if (res.isPdf) ExportSourceKind.PDF else ExportSourceKind.IMAGES,
                                        defaultFormat = if (res.isPdf) ExportOutputFormat.PDF else ExportOutputFormat.JPEG,
                                        pageCount = 1
                                    )
                                },
                                modifier = Modifier.fillMaxWidth().testTag("exam_form_save_share")
                            ) {
                                Icon(Icons.Filled.Save, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Save / Share Exam-Ready File")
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
private fun SpecBadge(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ComplianceChip(label: String, value: String, passed: Boolean) {
    val tint = if (passed) androidx.compose.ui.graphics.Color(0xFF15803D) else androidx.compose.ui.graphics.Color(0xFFD97706)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
        Column {
            Text(value, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = tint)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private suspend fun buildCompliantExamJpeg(
    src: Bitmap,
    spec: ExamFormSpec,
    tempDir: File
): ProcessedExamAsset = withContext(Dispatchers.IO) {
    val targetW = spec.widthPx
    val targetH = spec.heightPx
    val canvasBmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(canvasBmp)
    canvas.drawColor(Color.WHITE)

    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    if (spec.kind == ExamAssetKind.PHOTO) {
        // Center-crop fill for candidate portraits
        val srcAspect = src.width.toFloat() / src.height.coerceAtLeast(1)
        val dstAspect = targetW.toFloat() / targetH.coerceAtLeast(1)
        val srcRect = if (srcAspect > dstAspect) {
            val cropW = (src.height * dstAspect).toInt()
            val left = (src.width - cropW) / 2
            Rect(left, 0, left + cropW, src.height)
        } else {
            val cropH = (src.width / dstAspect).toInt()
            val top = (src.height - cropH) / 2
            Rect(0, top, src.width, top + cropH)
        }
        canvas.drawBitmap(src, srcRect, RectF(0f, 0f, targetW.toFloat(), targetH.toFloat()), paint)
    } else {
        // Fit-inside on crisp white canvas for signatures so strokes never clip
        val scale = min(targetW.toFloat() / src.width.coerceAtLeast(1), targetH.toFloat() / src.height.coerceAtLeast(1))
        val drawW = src.width * scale
        val drawH = src.height * scale
        val dx = (targetW - drawW) / 2f
        val dy = (targetH - drawH) / 2f
        canvas.drawBitmap(src, null, RectF(dx, dy, dx + drawW, dy + drawH), paint)
    }

    val maxBytes = spec.maxKb * 1024
    val minBytes = spec.minKb * 1024
    var bestBytes: ByteArray = encodeJpegWithDpi(canvasBmp, 85, spec.dpi)
    var low = 12
    var high = 98
    while (low <= high) {
        val mid = (low + high) / 2
        val candidate = encodeJpegWithDpi(canvasBmp, mid, spec.dpi)
        if (candidate.size <= maxBytes) {
            bestBytes = candidate
            low = mid + 1
        } else {
            high = mid - 1
        }
    }
    if (bestBytes.size > maxBytes) {
        bestBytes = encodeJpegWithDpi(canvasBmp, 10, spec.dpi)
    }
    // If file is slightly below exam minimum KB, pad safely with a harmless JPEG COM (comment) marker
    if (bestBytes.size < minBytes) {
        bestBytes = padJpegToMinSize(bestBytes, minBytes)
    }

    val outFile = File(tempDir, "${spec.board.name}_${spec.kind.name}_${System.currentTimeMillis()}.jpg")
    FileOutputStream(outFile).use { it.write(bestBytes) }

    ProcessedExamAsset(
        file = outFile,
        sizeKb = outFile.length() / 1024.0,
        widthPx = targetW,
        heightPx = targetH,
        dpi = spec.dpi,
        isPdf = false,
        previewBitmap = canvasBmp
    )
}

/**
 * Encodes bitmap as JPEG and writes exact X/Y DPI density into the JFIF APP0 header so
 * government exam portals checking DPI metadata accept the file immediately.
 */
private fun encodeJpegWithDpi(bitmap: Bitmap, quality: Int, dpi: Int): ByteArray {
    val baos = ByteArrayOutputStream()
    bitmap.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(5, 100), baos)
    val bytes = baos.toByteArray()
    // Standard JFIF APP0 marker sits at bytes 2..19 (FF E0 <len> "JFIF\0" <ver> <units> <X> <Y>)
    if (bytes.size > 20 &&
        bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() &&
        bytes[2] == 0xFF.toByte() && bytes[3] == 0xE0.toByte() &&
        bytes[6] == 'J'.code.toByte() && bytes[7] == 'F'.code.toByte()
    ) {
        bytes[13] = 1 // units = dots per inch
        bytes[14] = ((dpi shr 8) and 0xFF).toByte()
        bytes[15] = (dpi and 0xFF).toByte()
        bytes[16] = ((dpi shr 8) and 0xFF).toByte()
        bytes[17] = (dpi and 0xFF).toByte()
    }
    return bytes
}

private fun padJpegToMinSize(jpegBytes: ByteArray, minBytes: Int): ByteArray {
    val deficit = minBytes - jpegBytes.size
    if (deficit <= 0 || jpegBytes.size < 4) return jpegBytes
    // Insert valid JPEG COM (0xFFFE) comment segments right before EOI (0xFFD9)
    val eoiIndex = jpegBytes.size - 2
    if (jpegBytes[eoiIndex] != 0xFF.toByte() || jpegBytes[eoiIndex + 1] != 0xD9.toByte()) return jpegBytes
    val out = ByteArrayOutputStream(minBytes + 32)
    out.write(jpegBytes, 0, eoiIndex)
    var remaining = deficit
    while (remaining > 0) {
        val payloadLen = min(remaining, 30_000)
        val segLen = payloadLen + 2
        out.write(0xFF)
        out.write(0xFE)
        out.write((segLen shr 8) and 0xFF)
        out.write(segLen and 0xFF)
        out.write(ByteArray(payloadLen) { ' '.code.toByte() })
        remaining -= (payloadLen + 4)
    }
    out.write(0xFF)
    out.write(0xD9)
    return out.toByteArray()
}

private suspend fun buildCompliantCertificatePdfFromBitmap(
    src: Bitmap,
    spec: ExamFormSpec,
    tempDir: File
): ProcessedExamAsset = withContext(Dispatchers.IO) {
    val outFile = File(tempDir, "${spec.board.name}_Certificate_${System.currentTimeMillis()}.pdf")
    val maxBytes = spec.maxKb * 1024L
    var quality = 0.82f
    var maxDim = 1400
    var preview: Bitmap? = null

    repeat(5) {
        val scale = min(maxDim.toFloat() / max(src.width, src.height).coerceAtLeast(1), 1f)
        val scaled = Bitmap.createScaledBitmap(
            src,
            (src.width * scale).toInt().coerceAtLeast(100),
            (src.height * scale).toInt().coerceAtLeast(100),
            true
        )
        PDDocument().use { doc ->
            val page = PDPage(PDRectangle.A4)
            doc.addPage(page)
            val pdImg = JPEGFactory.createFromImage(doc, scaled, quality)
            val fitScale = min((PDRectangle.A4.width - 32f) / scaled.width, (PDRectangle.A4.height - 32f) / scaled.height)
            val drawW = scaled.width * fitScale
            val drawH = scaled.height * fitScale
            val dx = (PDRectangle.A4.width - drawW) / 2f
            val dy = (PDRectangle.A4.height - drawH) / 2f
            PDPageContentStream(doc, page).use { cs ->
                cs.drawImage(pdImg, dx, dy, drawW, drawH)
            }
            doc.save(outFile)
        }
        preview?.let { if (!it.isRecycled) it.recycle() }
        preview = scaled
        if (outFile.length() <= maxBytes) return@repeat
        quality = (quality - 0.16f).coerceAtLeast(0.28f)
        maxDim = (maxDim * 0.78f).toInt().coerceAtLeast(520)
    }

    ProcessedExamAsset(
        file = outFile,
        sizeKb = outFile.length() / 1024.0,
        widthPx = preview?.width ?: spec.widthPx,
        heightPx = preview?.height ?: spec.heightPx,
        dpi = spec.dpi,
        isPdf = true,
        previewBitmap = preview
    )
}

private suspend fun compressCertificatePdfToExamSpec(
    inputPdf: File,
    spec: ExamFormSpec,
    tempDir: File
): ProcessedExamAsset = withContext(Dispatchers.IO) {
    val outFile = File(tempDir, "${spec.board.name}_Cert_${System.currentTimeMillis()}.pdf")
    val maxBytes = spec.maxKb * 1024L
    var quality = 0.72f
    var targetW = 1050
    var firstPreview: Bitmap? = null

    repeat(5) {
        val pfd = ParcelFileDescriptor.open(inputPdf, ParcelFileDescriptor.MODE_READ_ONLY)
        val renderer = PdfRenderer(pfd)
        try {
            PDDocument().use { doc ->
                val count = renderer.pageCount.coerceAtMost(10)
                for (i in 0 until count) {
                    renderer.openPage(i).use { p ->
                        val h = (targetW * (p.height.toFloat() / p.width.coerceAtLeast(1))).toInt().coerceAtLeast(150)
                        val bmp = Bitmap.createBitmap(targetW, h, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(Color.WHITE)
                        p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        val page = PDPage(PDRectangle.A4)
                        doc.addPage(page)
                        val pdImg = JPEGFactory.createFromImage(doc, bmp, quality)
                        val s = min(PDRectangle.A4.width / bmp.width, PDRectangle.A4.height / bmp.height)
                        val dw = bmp.width * s
                        val dh = bmp.height * s
                        PDPageContentStream(doc, page).use { cs ->
                            cs.drawImage(pdImg, (PDRectangle.A4.width - dw) / 2f, (PDRectangle.A4.height - dh) / 2f, dw, dh)
                        }
                        if (i == 0) {
                            firstPreview?.let { if (!it.isRecycled) it.recycle() }
                            firstPreview = bmp
                        } else {
                            bmp.recycle()
                        }
                    }
                }
                doc.save(outFile)
            }
        } finally {
            runCatching { renderer.close() }
            runCatching { pfd.close() }
        }
        if (outFile.length() <= maxBytes) return@repeat
        quality = (quality - 0.14f).coerceAtLeast(0.25f)
        targetW = (targetW * 0.78f).toInt().coerceAtLeast(480)
    }

    ProcessedExamAsset(
        file = outFile,
        sizeKb = outFile.length() / 1024.0,
        widthPx = firstPreview?.width ?: spec.widthPx,
        heightPx = firstPreview?.height ?: spec.heightPx,
        dpi = spec.dpi,
        isPdf = true,
        previewBitmap = firstPreview
    )
}
