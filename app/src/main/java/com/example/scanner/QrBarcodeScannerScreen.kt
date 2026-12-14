package com.example.scanner

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.core.SfEditorContainer
import com.example.core.storage.ExportOutputFormat
import com.example.core.storage.ExportSource
import com.example.core.storage.ExportSourceKind
import com.example.core.ui.InSectionResultExportSheet
import com.example.core.ui.SfStatusBanner
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

data class ScannedCodeItem(
    val rawValue: String,
    val formatLabel: String,
    val typeLabel: String,
    val isUrl: Boolean,
    val timestamp: Long = System.currentTimeMillis()
)

@Composable
fun QrBarcodeScannerScreen(
    container: SfEditorContainer,
    onBack: () -> Unit,
    onOpenDocument: (Long) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    var flashEnabled by remember { mutableStateOf(false) }
    var isScanningActive by remember { mutableStateOf(true) }
    var activeResult by remember { mutableStateOf<ScannedCodeItem?>(null) }
    var history by remember { mutableStateOf<List<ScannedCodeItem>>(emptyList()) }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var errorBanner by remember { mutableStateOf<String?>(null) }
    var exportSource by remember { mutableStateOf<ExportSource?>(null) }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> hasCameraPermission = granted }

    fun handleDetectedBarcode(barcode: Barcode) {
        val raw = barcode.rawValue?.trim().orEmpty()
        if (raw.isEmpty()) return
        val item = ScannedCodeItem(
            rawValue = raw,
            formatLabel = barcodeFormatLabel(barcode.format),
            typeLabel = barcodeTypeLabel(barcode.valueType, raw),
            isUrl = barcode.valueType == Barcode.TYPE_URL ||
                raw.startsWith("http://", true) ||
                raw.startsWith("https://", true) ||
                raw.startsWith("upi://", true) ||
                raw.startsWith("tel:", true) ||
                raw.startsWith("mailto:", true)
        )
        activeResult = item
        isScanningActive = false
        history = (listOf(item) + history.filterNot { it.rawValue == item.rawValue }).take(20)
    }

    val galleryPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val image = InputImage.fromFilePath(context, uri)
                    val scanner = BarcodeScanning.getClient()
                    val barcodes = scanner.process(image).await()
                    scanner.close()
                    val first = barcodes.firstOrNull { !it.rawValue.isNullOrBlank() }
                    if (first != null) {
                        handleDetectedBarcode(first)
                    } else {
                        errorBanner = "No QR code or barcode detected in selected image."
                    }
                } catch (e: Exception) {
                    errorBanner = e.localizedMessage ?: "Failed to scan selected image."
                }
            }
        }
    }

    fun copyToClipboard(text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("Scanned QR/Barcode", text))
        statusBanner = "Copied to clipboard"
    }

    fun openLink(raw: String) {
        runCatching {
            val uri = Uri.parse(raw)
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure {
            errorBanner = "No app available to open this link."
        }
    }

    fun saveResultAsText(item: ScannedCodeItem) {
        scope.launch {
            try {
                val dateTag = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                val dest = container.fileManager.createUniqueFile(
                    container.fileManager.documentsDir,
                    "QR_Scan_$dateTag",
                    "txt"
                )
                withContext(Dispatchers.IO) {
                    dest.writeText(
                        "Format: ${item.formatLabel}\nType: ${item.typeLabel}\nScanned: ${Date(item.timestamp)}\n\n${item.rawValue}"
                    )
                }
                val doc = container.repository.registerLocalFile(
                    file = dest,
                    displayName = dest.name,
                    mimeType = "text/plain",
                    pageCount = 1,
                    activityAction = "QR Scanned"
                )
                exportSource = ExportSource(
                    title = "QR Result Saved as Text",
                    summary = "${doc.name} • ${item.formatLabel}",
                    baseName = dest.nameWithoutExtension,
                    files = listOf(dest),
                    sourceKind = ExportSourceKind.OTHER_FILE,
                    defaultFormat = ExportOutputFormat.PDF,
                    savedDocumentId = doc.id,
                    pageCount = 1
                )
            } catch (e: Exception) {
                errorBanner = e.localizedMessage ?: "Failed to save text file."
            }
        }
    }

    fun saveResultAsPdf(item: ScannedCodeItem) {
        scope.launch {
            try {
                val dateTag = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                val dest = container.fileManager.createUniqueFile(
                    container.fileManager.documentsDir,
                    "QR_Scan_$dateTag",
                    "pdf"
                )
                withContext(Dispatchers.IO) {
                    writeTextReportToPdf(
                        title = "SF PDF Tools — QR & Barcode Scan",
                        meta = "Format: ${item.formatLabel}  |  Type: ${item.typeLabel}  |  Date: $dateTag",
                        body = item.rawValue,
                        outputFile = dest
                    )
                }
                val doc = container.repository.registerLocalFile(
                    file = dest,
                    displayName = dest.name,
                    mimeType = "application/pdf",
                    pageCount = 1,
                    activityAction = "QR Scanned"
                )
                exportSource = ExportSource(
                    title = "QR Result Saved as PDF",
                    summary = "${doc.name} • 1 page",
                    baseName = dest.nameWithoutExtension,
                    files = listOf(dest),
                    sourceKind = ExportSourceKind.PDF,
                    defaultFormat = ExportOutputFormat.PDF,
                    savedDocumentId = doc.id,
                    pageCount = 1
                )
            } catch (e: Exception) {
                errorBanner = e.localizedMessage ?: "Failed to save PDF."
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0E0D16))
    ) {
        // Top Camera Section
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(if (activeResult == null) 1.35f else 0.78f)
        ) {
            if (hasCameraPermission) {
                val previewView = remember {
                    PreviewView(context).apply {
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                    }
                }

                DisposableEffect(lifecycleOwner, flashEnabled, isScanningActive) {
                    val executor = Executors.newSingleThreadExecutor()
                    val scanner = BarcodeScanning.getClient()
                    val providerFuture = ProcessCameraProvider.getInstance(context)
                    val mainExecutor = ContextCompat.getMainExecutor(context)
                    var cameraProvider: ProcessCameraProvider? = null

                    providerFuture.addListener({
                        runCatching {
                            val provider = providerFuture.get()
                            cameraProvider = provider
                            val preview = Preview.Builder().build().also {
                                it.surfaceProvider = previewView.surfaceProvider
                            }
                            val analysis = ImageAnalysis.Builder()
                                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                .build()
                                .also { imageAnalysis ->
                                    imageAnalysis.setAnalyzer(executor) { imageProxy ->
                                        if (!isScanningActive) {
                                            imageProxy.close()
                                            return@setAnalyzer
                                        }
                                        @OptIn(ExperimentalGetImage::class)
                                        val mediaImage = imageProxy.image
                                        if (mediaImage != null) {
                                            val inputImage = InputImage.fromMediaImage(
                                                mediaImage,
                                                imageProxy.imageInfo.rotationDegrees
                                            )
                                            scanner.process(inputImage)
                                                .addOnSuccessListener { list ->
                                                    val hit = list.firstOrNull { !it.rawValue.isNullOrBlank() }
                                                    if (hit != null && isScanningActive) {
                                                        mainExecutor.execute { handleDetectedBarcode(hit) }
                                                    }
                                                }
                                                .addOnCompleteListener { imageProxy.close() }
                                        } else {
                                            imageProxy.close()
                                        }
                                    }
                                }
                            provider.unbindAll()
                            val camera = provider.bindToLifecycle(
                                lifecycleOwner,
                                CameraSelector.DEFAULT_BACK_CAMERA,
                                preview,
                                analysis
                            )
                            camera.cameraControl.enableTorch(flashEnabled)
                        }.onFailure { Log.e("QrBarcodeScanner", "Camera bind error", it) }
                    }, mainExecutor)

                    onDispose {
                        runCatching { cameraProvider?.unbindAll() }
                        runCatching { scanner.close() }
                        runCatching { executor.shutdown() }
                    }
                }

                AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())

                // Center QR Reticle
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(210.dp)
                        .border(
                            width = 2.5.dp,
                            color = if (isScanningActive) Color(0xFFA78BFA) else Color(0xFF10B981),
                            shape = RoundedCornerShape(22.dp)
                        )
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Filled.QrCodeScanner,
                        contentDescription = null,
                        tint = Color(0xFFA78BFA),
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "Camera permission needed for live QR & Barcode scanning",
                        color = Color.White,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
                            modifier = Modifier.testTag("qr_request_camera_btn")
                        ) {
                            Icon(Icons.Filled.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Enable Camera")
                        }
                        OutlinedButton(
                            onClick = {
                                galleryPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                        ) {
                            Text("From Gallery", color = Color.White)
                        }
                    }
                }
            }

            // Overlay Top Controls
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.55f)) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("qr_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                }
                Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.6f)) {
                    Text(
                        text = "QR & Barcode Scanner",
                        color = Color.White,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.55f)) {
                        IconButton(
                            onClick = {
                                galleryPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier.testTag("qr_gallery_btn")
                        ) {
                            Icon(Icons.Filled.PhotoLibrary, contentDescription = "Scan from Gallery", tint = Color.White)
                        }
                    }
                    Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.55f)) {
                        IconButton(
                            onClick = { flashEnabled = !flashEnabled },
                            modifier = Modifier.testTag("qr_flash_btn")
                        ) {
                            Icon(
                                imageVector = if (flashEnabled) Icons.Filled.FlashOn else Icons.Filled.FlashOff,
                                contentDescription = "Toggle flash",
                                tint = if (flashEnabled) Color(0xFFFBBF24) else Color.White
                            )
                        }
                    }
                }
            }
        }

        // Bottom Result & History Panel
        Surface(
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                errorBanner?.let { msg ->
                    item { SfStatusBanner(message = msg, isError = true, onDismiss = { errorBanner = null }) }
                }
                statusBanner?.let { msg ->
                    item { SfStatusBanner(message = msg, isError = false, onDismiss = { statusBanner = null }) }
                }

                val current = activeResult
                if (current != null) {
                    item {
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${current.formatLabel} • ${current.typeLabel}",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    OutlinedButton(
                                        onClick = { isScanningActive = true },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        modifier = Modifier.testTag("qr_rescan_btn")
                                    ) {
                                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Scan Again", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                                Text(
                                    text = current.rawValue,
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = { copyToClipboard(current.rawValue) },
                                        modifier = Modifier.weight(1f).testTag("qr_copy_btn")
                                    ) {
                                        Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Copy")
                                    }
                                    if (current.isUrl) {
                                        Button(
                                            onClick = { openLink(current.rawValue) },
                                            modifier = Modifier.weight(1f).testTag("qr_open_link_btn")
                                        ) {
                                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Open Link")
                                        }
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { saveResultAsPdf(current) },
                                        modifier = Modifier.weight(1f).testTag("qr_save_pdf_btn")
                                    ) {
                                        Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Save PDF")
                                    }
                                    OutlinedButton(
                                        onClick = { saveResultAsText(current) },
                                        modifier = Modifier.weight(1f).testTag("qr_save_txt_btn")
                                    ) {
                                        Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Save Text")
                                    }
                                }
                            }
                        }
                    }
                } else {
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(Icons.Filled.QrCodeScanner, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Column {
                                    Text("Point at any QR Code or Barcode", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text(
                                        "100% offline scanning for links, UPI, Wi-Fi, certificates, Aadhaar QR, and product barcodes.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                if (history.isNotEmpty()) {
                    item {
                        Text(
                            text = "Recent Scans (${history.size})",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    items(history, key = { "${it.timestamp}_${it.rawValue}" }) { item ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    activeResult = item
                                    isScanningActive = false
                                }
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "${item.formatLabel} • ${item.typeLabel}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = item.rawValue,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    exportSource?.let { source ->
        InSectionResultExportSheet(
            source = source,
            container = container,
            onDismiss = { exportSource = null },
            onOpenInViewer = { docId ->
                exportSource = null
                onOpenDocument(docId)
            }
        )
    }
}

private fun barcodeFormatLabel(format: Int): String = when (format) {
    Barcode.FORMAT_QR_CODE -> "QR Code"
    Barcode.FORMAT_EAN_13 -> "EAN-13"
    Barcode.FORMAT_EAN_8 -> "EAN-8"
    Barcode.FORMAT_UPC_A -> "UPC-A"
    Barcode.FORMAT_UPC_E -> "UPC-E"
    Barcode.FORMAT_CODE_128 -> "Code 128"
    Barcode.FORMAT_CODE_39 -> "Code 39"
    Barcode.FORMAT_PDF417 -> "PDF417"
    Barcode.FORMAT_AZTEC -> "Aztec"
    Barcode.FORMAT_DATA_MATRIX -> "Data Matrix"
    else -> "Barcode"
}

private fun barcodeTypeLabel(type: Int, raw: String): String = when {
    raw.startsWith("upi://", true) -> "UPI Payment"
    type == Barcode.TYPE_URL || raw.startsWith("http", true) -> "Web Link"
    type == Barcode.TYPE_WIFI -> "Wi-Fi"
    type == Barcode.TYPE_EMAIL -> "Email"
    type == Barcode.TYPE_PHONE -> "Phone"
    type == Barcode.TYPE_CONTACT_INFO -> "Contact"
    type == Barcode.TYPE_PRODUCT -> "Product"
    else -> "Text"
}

private fun writeTextReportToPdf(title: String, meta: String, body: String, outputFile: File) {
    val sanitizedTitle = title.replace(Regex("[^\\x20-\\x7E]"), " ")
    val sanitizedMeta = meta.replace(Regex("[^\\x20-\\x7E]"), " ")
    val sanitizedBody = body.replace(Regex("[^\\x20-\\x7E\\n]"), " ")
    PDDocument().use { doc ->
        val page = PDPage(PDRectangle.A4)
        doc.addPage(page)
        PDPageContentStream(doc, page).use { cs ->
            var y = PDRectangle.A4.height - 56f
            cs.beginText()
            cs.setFont(PDType1Font.HELVETICA_BOLD, 16f)
            cs.newLineAtOffset(48f, y)
            cs.showText(sanitizedTitle)
            cs.endText()

            y -= 24f
            cs.beginText()
            cs.setFont(PDType1Font.HELVETICA, 10f)
            cs.newLineAtOffset(48f, y)
            cs.showText(sanitizedMeta)
            cs.endText()

            y -= 28f
            val lines = mutableListOf<String>()
            for (para in sanitizedBody.split("\n")) {
                var remaining = para
                while (remaining.length > 78) {
                    lines.add(remaining.substring(0, 78))
                    remaining = remaining.substring(78)
                }
                lines.add(remaining)
            }
            for (line in lines.take(45)) {
                cs.beginText()
                cs.setFont(PDType1Font.COURIER, 11f)
                cs.newLineAtOffset(48f, y)
                cs.showText(line)
                cs.endText()
                y -= 16f
            }
        }
        doc.save(outputFile)
    }
}
