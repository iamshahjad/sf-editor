package com.example.scanner

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.net.Uri
import android.provider.ContactsContract
import android.provider.Settings
import android.util.Log
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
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
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.exifinterface.media.ExifInterface
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.core.SfEditorContainer
import com.example.core.storage.ExportOutputFormat
import com.example.core.storage.ExportSource
import com.example.core.storage.ExportSourceKind
import com.example.core.ui.InSectionResultExportSheet
import com.example.core.ui.SfStatusBanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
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
import java.util.EnumMap
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

data class ScannedCodeItem(
    val rawValue: String,
    val formatLabel: String,
    val typeLabel: String,
    val isUrl: Boolean,
    val aadhaarDetails: AadhaarQrDetails? = null,
    val smartResult: SmartQrResult? = null,
    val timestamp: Long = System.currentTimeMillis()
)

private data class DecodedBarcodePayload(
    val rawValue: String,
    val formatLabel: String,
    val valueType: Int = Barcode.TYPE_UNKNOWN,
    val ocrText: String? = null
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
    var permissionDeniedOnce by remember { mutableStateOf(false) }
    var hasAutoRequestedPermission by remember { mutableStateOf(false) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var cameraRetryNonce by remember { mutableIntStateOf(0) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var activeCameraLabel by remember { mutableStateOf<String?>(null) }
    var flashEnabled by remember { mutableStateOf(false) }
    var isScanningActive by remember { mutableStateOf(true) }
    var isDecodingGallery by remember { mutableStateOf(false) }
    var activeResult by remember { mutableStateOf<ScannedCodeItem?>(null) }
    var history by remember { mutableStateOf<List<ScannedCodeItem>>(emptyList()) }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var errorBanner by remember { mutableStateOf<String?>(null) }
    var exportSource by remember { mutableStateOf<ExportSource?>(null) }

    val scanningActiveRef = remember { AtomicBoolean(true) }
    scanningActiveRef.set(isScanningActive)

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (granted) {
            permissionDeniedOnce = false
            cameraError = null
            cameraRetryNonce++
        } else {
            permissionDeniedOnce = true
        }
    }

    // Automatically request rear camera permission cleanly on first entry
    LaunchedEffect(Unit) {
        if (!hasCameraPermission && !hasAutoRequestedPermission) {
            hasAutoRequestedPermission = true
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    // Refresh camera permission if user returns from Android App Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val grantedNow = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.CAMERA
                ) == PackageManager.PERMISSION_GRANTED
                if (grantedNow && !hasCameraPermission) {
                    hasCameraPermission = true
                    permissionDeniedOnce = false
                    cameraError = null
                    cameraRetryNonce++
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Toggle torch cleanly on the active bound camera without tearing down CameraX
    LaunchedEffect(boundCamera, flashEnabled) {
        val cam = boundCamera ?: return@LaunchedEffect
        if (cam.cameraInfo.hasFlashUnit()) {
            runCatching { cam.cameraControl.enableTorch(flashEnabled) }
        } else if (flashEnabled) {
            flashEnabled = false
        }
    }

    fun handleDetectedPayload(payload: DecodedBarcodePayload) {
        val raw = payload.rawValue.trim()
        if (raw.isEmpty()) return

        // 1. Preserve working Aadhaar Secure QR & XML decoder first (100% untouched)
        val aadhaar = AadhaarSecureQrParser.parse(raw)
            ?: QrSmartDocumentParser.parseAadhaarXmlIfMatched(raw)

        val smart = if (aadhaar == null) {
            QrSmartDocumentParser.parseNonAadhaar(
                rawValue = raw,
                formatLabel = payload.formatLabel,
                valueType = payload.valueType,
                ocrText = payload.ocrText
            )
        } else null

        val item = ScannedCodeItem(
            rawValue = raw,
            formatLabel = payload.formatLabel,
            typeLabel = when {
                aadhaar != null -> "Aadhaar Secure QR"
                smart != null -> smart.typeLabel
                else -> barcodeTypeLabel(payload.valueType, raw)
            },
            isUrl = when {
                aadhaar != null -> false
                smart != null -> smart.primaryActionUri != null
                else -> isActionableLink(payload.valueType, raw)
            },
            aadhaarDetails = aadhaar,
            smartResult = smart
        )
        errorBanner = null
        activeResult = item
        isScanningActive = false
        scanningActiveRef.set(false)
        history = (listOf(item) + history.filterNot { it.rawValue == item.rawValue }).take(20)
    }

    val galleryPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isDecodingGallery = true
                errorBanner = null
                statusBanner = null
                try {
                    val decoded = decodeBarcodeFromGalleryUri(context, uri)
                    if (decoded != null) {
                        handleDetectedPayload(decoded)
                        statusBanner = "Decoded ${decoded.formatLabel} from gallery image"
                    } else {
                        errorBanner = "No QR code or barcode detected in the selected image. Try a clearer or closer photo."
                    }
                } catch (e: Exception) {
                    Log.e("QrBarcodeScanner", "Gallery decode error", e)
                    errorBanner = e.localizedMessage ?: "Failed to decode selected image."
                } finally {
                    isDecodingGallery = false
                }
            }
        }
    }

    fun openGalleryPicker() {
        galleryPicker.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    fun openAppSettings() {
        runCatching {
            val intent = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", context.packageName, null)
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure {
            errorBanner = "Unable to open App Settings automatically."
        }
    }

    fun copyToClipboard(text: String, confirmation: String = "Copied to clipboard") {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("Scanned QR/Barcode", text))
        statusBanner = confirmation
    }

    fun openLink(raw: String) {
        runCatching {
            val normalized = normalizeLinkUri(raw)
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(normalized)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure {
            errorBanner = "No app available to open this link."
        }
    }

    fun openContactInsert(contact: ContactInsertPayload) {
        runCatching {
            val intent = Intent(Intent.ACTION_INSERT).apply {
                type = ContactsContract.Contacts.CONTENT_TYPE
                if (contact.name.isNotBlank()) putExtra(ContactsContract.Intents.Insert.NAME, contact.name)
                if (contact.phone.isNotBlank()) putExtra(ContactsContract.Intents.Insert.PHONE, contact.phone)
                if (contact.email.isNotBlank()) putExtra(ContactsContract.Intents.Insert.EMAIL, contact.email)
                if (contact.organization.isNotBlank()) putExtra(ContactsContract.Intents.Insert.COMPANY, contact.organization)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure {
            errorBanner = "No Contacts app available to save this contact."
        }
    }

    fun saveResultAsText(item: ScannedCodeItem) {
        scope.launch {
            try {
                val dateTag = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                val aadhaar = item.aadhaarDetails
                val smart = item.smartResult
                val filePrefix = when {
                    aadhaar != null -> "Aadhaar_QR_$dateTag"
                    smart != null -> "${smart.filePrefix}_$dateTag"
                    else -> "QR_Scan_$dateTag"
                }
                val dest = container.fileManager.createUniqueFile(
                    container.fileManager.documentsDir,
                    filePrefix,
                    "txt"
                )
                val contentBody = when {
                    aadhaar != null -> aadhaar.toFormattedText()
                    smart != null && smart.kind != SmartQrKind.PLAIN_TEXT -> smart.toFormattedText()
                    else -> item.rawValue
                }
                withContext(Dispatchers.IO) {
                    dest.writeText(
                        "Format: ${item.formatLabel}\nType: ${item.typeLabel}\nScanned: ${Date(item.timestamp)}\n\n$contentBody"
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
                val aadhaar = item.aadhaarDetails
                val smart = item.smartResult
                val filePrefix = when {
                    aadhaar != null -> "Aadhaar_QR_$dateTag"
                    smart != null -> "${smart.filePrefix}_$dateTag"
                    else -> "QR_Scan_$dateTag"
                }
                val dest = container.fileManager.createUniqueFile(
                    container.fileManager.documentsDir,
                    filePrefix,
                    "pdf"
                )
                val pdfTitle = when {
                    aadhaar != null -> "SF PDF Tools - Aadhaar Secure QR Details"
                    smart != null -> smart.pdfTitle
                    else -> "SF PDF Tools — QR & Barcode Scan"
                }
                val pdfBody = when {
                    aadhaar != null -> aadhaar.toFormattedText()
                    smart != null && smart.kind != SmartQrKind.PLAIN_TEXT -> smart.toFormattedText()
                    else -> item.rawValue
                }
                withContext(Dispatchers.IO) {
                    writeTextReportToPdf(
                        title = pdfTitle,
                        meta = "Format: ${item.formatLabel}  |  Type: ${item.typeLabel}  |  Date: $dateTag",
                        body = pdfBody,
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
                    title = when {
                        aadhaar != null -> "Aadhaar QR Saved as PDF"
                        smart != null && smart.kind != SmartQrKind.PLAIN_TEXT -> "${smart.typeLabel} Saved as PDF"
                        else -> "QR Result Saved as PDF"
                    },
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
            if (hasCameraPermission && cameraError == null) {
                val previewView = remember {
                    PreviewView(context).apply {
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                    }
                }

                // Bind CameraX once per lifecycle/retry (never rebind on flash toggle or pause/resume)
                DisposableEffect(lifecycleOwner, cameraRetryNonce) {
                    val disposed = AtomicBoolean(false)
                    val frameCounter = AtomicInteger(0)
                    val executor = Executors.newSingleThreadExecutor()
                    val scannerOptions = BarcodeScannerOptions.Builder()
                        .setBarcodeFormats(Barcode.FORMAT_ALL_FORMATS)
                        .build()
                    val scanner = BarcodeScanning.getClient(scannerOptions)
                    val textRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                    val zxingReader = createZxingReader()
                    val providerFuture = ProcessCameraProvider.getInstance(context)
                    val mainExecutor = ContextCompat.getMainExecutor(context)
                    var cameraProvider: ProcessCameraProvider? = null

                    fun dispatchCameraDetection(
                        payload: DecodedBarcodePayload,
                        inputImage: InputImage,
                        imageProxy: ImageProxy
                    ) {
                        scanningActiveRef.set(false)
                        val isEncryptedPan = AadhaarSecureQrParser.parse(payload.rawValue) == null &&
                            QrSmartDocumentParser.isEncryptedPanCandidate(payload.rawValue)
                        if (isEncryptedPan) {
                            // Automatically run on-device ML Kit OCR on the captured camera frame
                            textRecognizer.process(inputImage)
                                .addOnSuccessListener { visionText ->
                                    if (!disposed.get()) {
                                        mainExecutor.execute {
                                            handleDetectedPayload(payload.copy(ocrText = visionText.text))
                                        }
                                    }
                                }
                                .addOnFailureListener {
                                    if (!disposed.get()) {
                                        mainExecutor.execute { handleDetectedPayload(payload) }
                                    }
                                }
                                .addOnCompleteListener {
                                    imageProxy.close()
                                }
                        } else {
                            imageProxy.close()
                            mainExecutor.execute { handleDetectedPayload(payload) }
                        }
                    }

                    providerFuture.addListener({
                        if (disposed.get()) return@addListener
                        try {
                            val provider = providerFuture.get()
                            cameraProvider = provider

                            val preview = Preview.Builder().build().also {
                                it.surfaceProvider = previewView.surfaceProvider
                            }

                            val resolutionSelector = ResolutionSelector.Builder()
                                .setResolutionStrategy(
                                    ResolutionStrategy(
                                        Size(1280, 720),
                                        ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                                    )
                                )
                                .build()

                            val analysis = ImageAnalysis.Builder()
                                .setResolutionSelector(resolutionSelector)
                                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                .build()
                                .also { imageAnalysis ->
                                    imageAnalysis.setAnalyzer(executor) { imageProxy ->
                                        if (disposed.get() || !scanningActiveRef.get()) {
                                            imageProxy.close()
                                            return@setAnalyzer
                                        }
                                        val frameIdx = frameCounter.incrementAndGet()
                                        @OptIn(ExperimentalGetImage::class)
                                        val mediaImage = imageProxy.image
                                        if (mediaImage != null) {
                                            val inputImage = InputImage.fromMediaImage(
                                                mediaImage,
                                                imageProxy.imageInfo.rotationDegrees
                                            )
                                            scanner.process(inputImage)
                                                .addOnSuccessListener { list ->
                                                    if (disposed.get() || !scanningActiveRef.get()) {
                                                        imageProxy.close()
                                                        return@addOnSuccessListener
                                                    }
                                                    val hit = list.firstOrNull { !it.rawValue.isNullOrBlank() }
                                                    if (hit != null) {
                                                        val payload = DecodedBarcodePayload(
                                                            rawValue = hit.rawValue.orEmpty(),
                                                            formatLabel = barcodeFormatLabel(hit.format),
                                                            valueType = hit.valueType
                                                        )
                                                        dispatchCameraDetection(payload, inputImage, imageProxy)
                                                    } else if (frameIdx % 3 == 0) {
                                                        // Pure-Java ZXing fallback every 3rd frame for tricky/quiet-zone-less QR codes
                                                        val fallbackHit = decodeYuvFrameWithZxing(imageProxy, zxingReader)
                                                        if (fallbackHit != null && scanningActiveRef.get()) {
                                                            dispatchCameraDetection(fallbackHit, inputImage, imageProxy)
                                                        } else {
                                                            imageProxy.close()
                                                        }
                                                    } else {
                                                        imageProxy.close()
                                                    }
                                                }
                                                .addOnFailureListener {
                                                    if (!disposed.get() && scanningActiveRef.get()) {
                                                        val fallbackHit = decodeYuvFrameWithZxing(imageProxy, zxingReader)
                                                        if (fallbackHit != null && scanningActiveRef.get()) {
                                                            dispatchCameraDetection(fallbackHit, inputImage, imageProxy)
                                                        } else {
                                                            imageProxy.close()
                                                        }
                                                    } else {
                                                        imageProxy.close()
                                                    }
                                                }
                                        } else {
                                            imageProxy.close()
                                        }
                                    }
                                }

                            provider.unbindAll()

                            // Prefer rear camera (environment), with clean automatic fallback to front/any camera
                            val candidateSelectors = buildList {
                                if (runCatching { provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) }.getOrDefault(false)) {
                                    add("Rear Camera" to CameraSelector.DEFAULT_BACK_CAMERA)
                                }
                                if (runCatching { provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) }.getOrDefault(false)) {
                                    add("Front Camera" to CameraSelector.DEFAULT_FRONT_CAMERA)
                                }
                                add("Device Camera" to CameraSelector.Builder().build())
                            }

                            var bound: Camera? = null
                            var boundLabel: String? = null
                            var lastError: Throwable? = null
                            for ((label, selector) in candidateSelectors) {
                                val attempt = runCatching {
                                    provider.unbindAll()
                                    provider.bindToLifecycle(lifecycleOwner, selector, preview, analysis)
                                }
                                if (attempt.isSuccess) {
                                    bound = attempt.getOrNull()
                                    boundLabel = label
                                    break
                                } else {
                                    lastError = attempt.exceptionOrNull()
                                }
                            }

                            if (bound != null) {
                                boundCamera = bound
                                activeCameraLabel = boundLabel
                                cameraError = null
                                if (flashEnabled && bound.cameraInfo.hasFlashUnit()) {
                                    runCatching { bound.cameraControl.enableTorch(true) }
                                }
                            } else {
                                Log.e("QrBarcodeScanner", "Unable to bind any camera", lastError)
                                cameraError = "Camera could not be started on this device. Tap Retry Camera or upload a QR photo from your Gallery."
                            }
                        } catch (t: Throwable) {
                            Log.e("QrBarcodeScanner", "Camera provider error", t)
                            cameraError = "Camera is currently unavailable. Tap Retry Camera or upload a QR photo from your Gallery."
                        }
                    }, mainExecutor)

                    onDispose {
                        disposed.set(true)
                        boundCamera = null
                        runCatching { cameraProvider?.unbindAll() }
                        runCatching { scanner.close() }
                        runCatching { textRecognizer.close() }
                        runCatching { executor.shutdown() }
                    }
                }

                AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())

                // Center QR Reticle
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(216.dp)
                        .border(
                            width = 2.5.dp,
                            color = if (isScanningActive) Color(0xFFA78BFA) else Color(0xFF10B981),
                            shape = RoundedCornerShape(22.dp)
                        )
                )

                // Active camera mode chip at bottom of viewfinder
                activeCameraLabel?.let { camLabel ->
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.58f),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 12.dp)
                    ) {
                        Text(
                            text = if (isScanningActive) "$camLabel • Scanning Offline" else "Scan Captured",
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                }
            } else {
                // Camera Permission Blocked / Unavailable Fallback with Clear Retry & Gallery Option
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
                        modifier = Modifier.size(54.dp)
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = when {
                            cameraError != null -> cameraError!!
                            permissionDeniedOnce -> "Camera permission is blocked. Allow camera access to scan live QR codes, or upload a QR photo from your Gallery."
                            else -> "Camera permission is required for live QR & Barcode scanning."
                        },
                        color = Color.White,
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!hasCameraPermission) {
                            Button(
                                onClick = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
                                modifier = Modifier.testTag("qr_request_camera_btn")
                            ) {
                                Icon(Icons.Filled.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (permissionDeniedOnce) "Retry Permission" else "Enable Camera")
                            }
                            if (permissionDeniedOnce) {
                                OutlinedButton(
                                    onClick = { openAppSettings() },
                                    modifier = Modifier.testTag("qr_open_settings_btn")
                                ) {
                                    Icon(Icons.Filled.Settings, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("Settings", color = Color.White)
                                }
                            }
                        } else {
                            Button(
                                onClick = {
                                    cameraError = null
                                    cameraRetryNonce++
                                },
                                modifier = Modifier.testTag("qr_retry_camera_btn")
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Retry Camera")
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { openGalleryPicker() },
                        modifier = Modifier.testTag("qr_upload_gallery_fallback_btn")
                    ) {
                        Icon(Icons.Filled.PhotoLibrary, contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Upload QR Image from Gallery", color = Color.White)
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
                            onClick = { openGalleryPicker() },
                            modifier = Modifier.testTag("qr_gallery_btn")
                        ) {
                            Icon(Icons.Filled.PhotoLibrary, contentDescription = "Upload QR Image from Gallery", tint = Color.White)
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
                if (isDecodingGallery) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.2.dp
                                )
                                Text(
                                    text = "Decoding QR / Barcode from selected image...",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }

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
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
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
                                        onClick = {
                                            isScanningActive = true
                                            scanningActiveRef.set(true)
                                        },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        modifier = Modifier.testTag("qr_rescan_btn")
                                    ) {
                                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Scan Again", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                                val aadhaar = current.aadhaarDetails
                                if (aadhaar != null) {
                                    // Clean "Aadhaar Secure QR Verified" badge + structured readable fields
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = Color(0xFFDCFCE7),
                                        border = BorderStroke(1.dp, Color(0xFF16A34A).copy(alpha = 0.45f)),
                                        modifier = Modifier.testTag("qr_aadhaar_verified_badge")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.VerifiedUser,
                                                contentDescription = "Aadhaar Secure QR Verified",
                                                tint = Color(0xFF15803D),
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = "Aadhaar Secure QR Verified",
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                                color = Color(0xFF15803D)
                                            )
                                        }
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("qr_aadhaar_fields_card")
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            if (aadhaar.referenceIdMasked.isNotBlank()) {
                                                AadhaarFieldRow(label = "Reference ID", value = aadhaar.referenceIdMasked)
                                            }
                                            if (aadhaar.name.isNotBlank()) {
                                                AadhaarFieldRow(label = "Name", value = aadhaar.name)
                                            }
                                            if (aadhaar.dob.isNotBlank()) {
                                                AadhaarFieldRow(label = "DOB", value = aadhaar.dob)
                                            }
                                            if (aadhaar.gender.isNotBlank()) {
                                                AadhaarFieldRow(label = "Gender", value = aadhaar.gender)
                                            }
                                            if (aadhaar.careOf.isNotBlank()) {
                                                AadhaarFieldRow(label = "Care Of (C/O)", value = aadhaar.careOf)
                                            }
                                            if (aadhaar.fullAddress.isNotBlank()) {
                                                AadhaarFieldRow(label = "Address", value = aadhaar.fullAddress)
                                            }
                                            if (aadhaar.pinCode.isNotBlank()) {
                                                AadhaarFieldRow(label = "Pin Code", value = aadhaar.pinCode)
                                            }
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = {
                                                copyToClipboard(
                                                    text = aadhaar.toFormattedText(),
                                                    confirmation = "Aadhaar details copied to clipboard"
                                                )
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("qr_copy_details_btn")
                                        ) {
                                            Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Copy Details")
                                        }
                                        Button(
                                            onClick = { saveResultAsPdf(current) },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("qr_save_pdf_btn")
                                        ) {
                                            Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Save as PDF")
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = { saveResultAsText(current) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("qr_save_txt_btn")
                                    ) {
                                        Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Save Text")
                                    }
                                } else if (current.smartResult != null && current.smartResult.kind != SmartQrKind.PLAIN_TEXT) {
                                    val smart = current.smartResult
                                    val (badgeBg, badgeBorder, badgeFg, badgeIcon) = when (smart.kind) {
                                        SmartQrKind.PAN_ENCRYPTED, SmartQrKind.PAN_PLAIN -> QuadBadgeStyle(
                                            bg = Color(0xFFDCFCE7),
                                            border = Color(0xFF16A34A).copy(alpha = 0.45f),
                                            fg = Color(0xFF15803D),
                                            icon = Icons.Filled.Badge
                                        )
                                        SmartQrKind.GOVT_DOCUMENT -> QuadBadgeStyle(
                                            bg = Color(0xFFDBEAFE),
                                            border = Color(0xFF2563EB).copy(alpha = 0.45f),
                                            fg = Color(0xFF1D4ED8),
                                            icon = Icons.Filled.AccountBalance
                                        )
                                        SmartQrKind.UPI_PAYMENT -> QuadBadgeStyle(
                                            bg = Color(0xFFEDE9FE),
                                            border = Color(0xFF7C3AED).copy(alpha = 0.45f),
                                            fg = Color(0xFF5B21B6),
                                            icon = Icons.Filled.CreditCard
                                        )
                                        SmartQrKind.WIFI_CONFIG -> QuadBadgeStyle(
                                            bg = Color(0xFFCCFBF1),
                                            border = Color(0xFF0D9488).copy(alpha = 0.45f),
                                            fg = Color(0xFF0F766E),
                                            icon = Icons.Filled.Wifi
                                        )
                                        SmartQrKind.CONTACT_CARD -> QuadBadgeStyle(
                                            bg = Color(0xFFEDE9FE),
                                            border = Color(0xFF7C3AED).copy(alpha = 0.45f),
                                            fg = Color(0xFF5B21B6),
                                            icon = Icons.Filled.PersonAdd
                                        )
                                        else -> QuadBadgeStyle(
                                            bg = MaterialTheme.colorScheme.secondaryContainer,
                                            border = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                                            fg = MaterialTheme.colorScheme.primary,
                                            icon = Icons.Filled.QrCodeScanner
                                        )
                                    }

                                    // Clean category badge matching Aadhaar Verified card aesthetic
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = badgeBg,
                                        border = BorderStroke(1.dp, badgeBorder),
                                        modifier = Modifier.testTag("qr_smart_badge")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = badgeIcon,
                                                contentDescription = smart.badgeTitle,
                                                tint = badgeFg,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = smart.badgeTitle,
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                                color = badgeFg
                                            )
                                        }
                                    }

                                    smart.subtitleNote?.takeIf { it.isNotBlank() }?.let { note ->
                                        Text(
                                            text = note,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("qr_smart_fields_card")
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            smart.fields.forEach { field ->
                                                if (field.value.isNotBlank()) {
                                                    AadhaarFieldRow(label = field.label, value = field.value)
                                                }
                                            }
                                        }
                                    }

                                    // Primary portal / app / contact action button when applicable
                                    if (smart.contactInsertData != null) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Button(
                                                onClick = { openContactInsert(smart.contactInsertData) },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("qr_save_contact_btn")
                                            ) {
                                                Icon(Icons.Filled.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Save Contact")
                                            }
                                            if (smart.primaryActionUri != null && smart.primaryActionLabel != null) {
                                                OutlinedButton(
                                                    onClick = { openLink(smart.primaryActionUri) },
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .testTag("qr_primary_action_btn")
                                                ) {
                                                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text(smart.primaryActionLabel)
                                                }
                                            }
                                        }
                                    } else if (smart.primaryActionUri != null && smart.primaryActionLabel != null) {
                                        Button(
                                            onClick = { openLink(smart.primaryActionUri) },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("qr_primary_action_btn")
                                        ) {
                                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text(smart.primaryActionLabel)
                                        }
                                    } else if (smart.secondaryCopyValue != null && smart.secondaryCopyLabel != null) {
                                        Button(
                                            onClick = {
                                                copyToClipboard(
                                                    text = smart.secondaryCopyValue,
                                                    confirmation = "${smart.secondaryCopyLabel} copied to clipboard"
                                                )
                                            },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("qr_secondary_copy_btn")
                                        ) {
                                            Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text(smart.secondaryCopyLabel)
                                        }
                                    }

                                    // Standard Copy Details + Save as PDF + Save Text actions
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = {
                                                copyToClipboard(
                                                    text = smart.toFormattedText(),
                                                    confirmation = "${smart.typeLabel} details copied to clipboard"
                                                )
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("qr_copy_details_btn")
                                        ) {
                                            Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Copy Details")
                                        }
                                        Button(
                                            onClick = { saveResultAsPdf(current) },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("qr_save_pdf_btn")
                                        ) {
                                            Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Save as PDF")
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = { saveResultAsText(current) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("qr_save_txt_btn")
                                    ) {
                                        Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Save Text")
                                    }
                                } else {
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
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("qr_copy_btn")
                                        ) {
                                            Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Copy")
                                        }
                                        if (current.isUrl) {
                                            Button(
                                                onClick = { openLink(current.rawValue) },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("qr_open_link_btn")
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
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("qr_save_pdf_btn")
                                        ) {
                                            Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Save as PDF")
                                        }
                                        OutlinedButton(
                                            onClick = { saveResultAsText(current) },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("qr_save_txt_btn")
                                        ) {
                                            Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Save Text")
                                        }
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
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(Icons.Filled.QrCodeScanner, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Column {
                                        Text(
                                            text = "Point at any QR Code or Barcode",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "100% offline scanning for links, UPI, Wi-Fi, certificates, Aadhaar QR, and product barcodes.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                OutlinedButton(
                                    onClick = { openGalleryPicker() },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("qr_upload_gallery_btn")
                                ) {
                                    Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(17.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Upload QR Image from Gallery")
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
                                    scanningActiveRef.set(false)
                                }
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "${item.formatLabel} • ${item.typeLabel}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = item.aadhaarDetails?.let { details ->
                                        listOf(details.name, details.referenceIdMasked)
                                            .filter { it.isNotBlank() }
                                            .joinToString(" • ")
                                    } ?: item.smartResult?.takeIf { it.hideRawPayload || it.kind != SmartQrKind.PLAIN_TEXT }?.summaryLine()
                                        ?: item.rawValue,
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

@Composable
private fun AadhaarFieldRow(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Medium
        )
    }
}

private data class QuadBadgeStyle(
    val bg: Color,
    val border: Color,
    val fg: Color,
    val icon: androidx.compose.ui.graphics.vector.ImageVector
)

private fun createZxingReader(): MultiFormatReader {
    val hints = EnumMap<DecodeHintType, Any>(DecodeHintType::class.java).apply {
        put(
            DecodeHintType.POSSIBLE_FORMATS,
            listOf(
                BarcodeFormat.QR_CODE,
                BarcodeFormat.EAN_13,
                BarcodeFormat.EAN_8,
                BarcodeFormat.UPC_A,
                BarcodeFormat.UPC_E,
                BarcodeFormat.CODE_128,
                BarcodeFormat.CODE_39,
                BarcodeFormat.CODE_93,
                BarcodeFormat.ITF,
                BarcodeFormat.CODABAR,
                BarcodeFormat.PDF_417,
                BarcodeFormat.AZTEC,
                BarcodeFormat.DATA_MATRIX
            )
        )
        put(DecodeHintType.TRY_HARDER, true)
        put(DecodeHintType.ALSO_INVERTED, true)
    }
    return MultiFormatReader().apply { setHints(hints) }
}

private fun decodeYuvFrameWithZxing(
    imageProxy: ImageProxy,
    reader: MultiFormatReader
): DecodedBarcodePayload? = runCatching {
    val yPlane = imageProxy.planes.firstOrNull() ?: return null
    val width = imageProxy.width
    val height = imageProxy.height
    val rowStride = yPlane.rowStride
    val buffer = yPlane.buffer
    val data = ByteArray(width * height)

    if (rowStride == width) {
        buffer.rewind()
        buffer.get(data, 0, data.size)
    } else {
        val rowBuf = ByteArray(rowStride)
        buffer.rewind()
        for (row in 0 until height) {
            val remaining = buffer.remaining()
            if (remaining <= 0) break
            val toRead = minOf(rowStride, remaining)
            buffer.get(rowBuf, 0, toRead)
            System.arraycopy(rowBuf, 0, data, row * width, minOf(width, toRead))
        }
    }

    val source = PlanarYUVLuminanceSource(data, width, height, 0, 0, width, height, false)
    val result = runCatching {
        reader.decodeWithState(BinaryBitmap(HybridBinarizer(source)))
    }.getOrNull() ?: runCatching {
        reader.decodeWithState(BinaryBitmap(GlobalHistogramBinarizer(source)))
    }.getOrNull()
    reader.reset()

    result?.text?.takeIf { it.isNotBlank() }?.let { raw ->
        DecodedBarcodePayload(
            rawValue = raw,
            formatLabel = zxingFormatLabel(result.barcodeFormat)
        )
    }
}.getOrNull()

private suspend fun decodeBarcodeFromGalleryUri(
    context: Context,
    uri: Uri
): DecodedBarcodePayload? = withContext(Dispatchers.IO) {
    val decodedBitmap = loadOrientedBitmapFromUri(context, uri, maxDimension = 1800)
        ?: return@withContext null
    val paddedBitmap = addQuietZoneBorder(decodedBitmap)
    val scannerOptions = BarcodeScannerOptions.Builder()
        .setBarcodeFormats(Barcode.FORMAT_ALL_FORMATS)
        .build()
    val scanner = BarcodeScanning.getClient(scannerOptions)
    try {
        var found: DecodedBarcodePayload? = null

        // Pass 1: ML Kit on original oriented bitmap
        val mlDirect = runCatching {
            scanner.process(InputImage.fromBitmap(decodedBitmap, 0)).await()
                .firstOrNull { !it.rawValue.isNullOrBlank() }
        }.getOrNull()
        if (mlDirect != null) {
            found = DecodedBarcodePayload(
                rawValue = mlDirect.rawValue.orEmpty(),
                formatLabel = barcodeFormatLabel(mlDirect.format),
                valueType = mlDirect.valueType
            )
        }

        // Pass 2: ML Kit on white-bordered bitmap (fixes tightly cropped QR screenshots)
        if (found == null) {
            val mlPadded = runCatching {
                scanner.process(InputImage.fromBitmap(paddedBitmap, 0)).await()
                    .firstOrNull { !it.rawValue.isNullOrBlank() }
            }.getOrNull()
            if (mlPadded != null) {
                found = DecodedBarcodePayload(
                    rawValue = mlPadded.rawValue.orEmpty(),
                    formatLabel = barcodeFormatLabel(mlPadded.format),
                    valueType = mlPadded.valueType
                )
            }
        }

        // Pass 3: Pure-Java ZXing fallback (HybridBinarizer + GlobalHistogramBinarizer + ALSO_INVERTED)
        if (found == null) {
            val reader = createZxingReader()
            found = decodeBitmapWithZxing(decodedBitmap, reader)
                ?: decodeBitmapWithZxing(paddedBitmap, reader)
        }

        // Automatic on-device ML Kit OCR enrichment for Encrypted Official PAN Card QR photos
        if (found != null &&
            AadhaarSecureQrParser.parse(found.rawValue) == null &&
            QrSmartDocumentParser.isEncryptedPanCandidate(found.rawValue)
        ) {
            val textRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            val ocrText = try {
                runCatching {
                    textRecognizer.process(InputImage.fromBitmap(decodedBitmap, 0)).await().text
                }.getOrNull()
            } finally {
                runCatching { textRecognizer.close() }
            }
            found = found.copy(ocrText = ocrText)
        }

        found
    } finally {
        runCatching { scanner.close() }
        if (paddedBitmap !== decodedBitmap) paddedBitmap.recycle()
        decodedBitmap.recycle()
    }
}

private fun decodeBitmapWithZxing(
    bitmap: Bitmap,
    reader: MultiFormatReader
): DecodedBarcodePayload? = runCatching {
    // Keep ZXing pixel array comfortably sized for fast decoding
    val working = if (maxOf(bitmap.width, bitmap.height) > 1200) {
        val scale = 1200f / maxOf(bitmap.width, bitmap.height).toFloat()
        Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * scale).toInt().coerceAtLeast(1),
            (bitmap.height * scale).toInt().coerceAtLeast(1),
            true
        )
    } else {
        bitmap
    }
    try {
        val w = working.width
        val h = working.height
        val pixels = IntArray(w * h)
        working.getPixels(pixels, 0, w, 0, 0, w, h)
        val source = RGBLuminanceSource(w, h, pixels)
        val res = runCatching {
            reader.decodeWithState(BinaryBitmap(HybridBinarizer(source)))
        }.getOrNull() ?: runCatching {
            reader.decodeWithState(BinaryBitmap(GlobalHistogramBinarizer(source)))
        }.getOrNull()
        reader.reset()
        res?.text?.takeIf { it.isNotBlank() }?.let { raw ->
            DecodedBarcodePayload(
                rawValue = raw,
                formatLabel = zxingFormatLabel(res.barcodeFormat)
            )
        }
    } finally {
        if (working !== bitmap) working.recycle()
    }
}.getOrNull()

private fun loadOrientedBitmapFromUri(
    context: Context,
    uri: Uri,
    maxDimension: Int
): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, bounds)
    }
    val rawW = bounds.outWidth
    val rawH = bounds.outHeight
    if (rawW <= 0 || rawH <= 0) return null

    var sampleSize = 1
    while (maxOf(rawW / sampleSize, rawH / sampleSize) > maxDimension) {
        sampleSize *= 2
    }

    val decodeOpts = BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    val bitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, decodeOpts)
    } ?: return null

    val orientation = runCatching {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            ExifInterface(stream).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        } ?: ExifInterface.ORIENTATION_NORMAL
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

    val degrees = when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
        else -> 0f
    }
    if (degrees == 0f) return bitmap

    val matrix = Matrix().apply { postRotate(degrees) }
    val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    if (rotated !== bitmap) bitmap.recycle()
    return rotated
}

private fun addQuietZoneBorder(source: Bitmap): Bitmap {
    val pad = (minOf(source.width, source.height) * 0.12f).toInt().coerceIn(24, 96)
    val padded = Bitmap.createBitmap(
        source.width + pad * 2,
        source.height + pad * 2,
        Bitmap.Config.ARGB_8888
    )
    val canvas = Canvas(padded)
    canvas.drawColor(android.graphics.Color.WHITE)
    canvas.drawBitmap(source, pad.toFloat(), pad.toFloat(), null)
    return padded
}

private fun isActionableLink(type: Int, raw: String): Boolean {
    if (type == Barcode.TYPE_URL) return true
    val lower = raw.lowercase(Locale.US)
    return lower.startsWith("http://") ||
        lower.startsWith("https://") ||
        lower.startsWith("www.") ||
        lower.startsWith("upi://") ||
        lower.startsWith("tel:") ||
        lower.startsWith("mailto:") ||
        lower.startsWith("geo:") ||
        lower.startsWith("smsto:") ||
        Regex("^[a-z0-9.-]+\\.[a-z]{2,}(/.*)?$", RegexOption.IGNORE_CASE).matches(raw)
}

private fun normalizeLinkUri(raw: String): String {
    val trimmed = raw.trim()
    val lower = trimmed.lowercase(Locale.US)
    return when {
        lower.startsWith("http://") ||
            lower.startsWith("https://") ||
            lower.startsWith("upi://") ||
            lower.startsWith("tel:") ||
            lower.startsWith("mailto:") ||
            lower.startsWith("geo:") ||
            lower.startsWith("smsto:") -> trimmed
        else -> "https://$trimmed"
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
    Barcode.FORMAT_CODE_93 -> "Code 93"
    Barcode.FORMAT_ITF -> "ITF"
    Barcode.FORMAT_CODABAR -> "Codabar"
    Barcode.FORMAT_PDF417 -> "PDF417"
    Barcode.FORMAT_AZTEC -> "Aztec"
    Barcode.FORMAT_DATA_MATRIX -> "Data Matrix"
    else -> "Barcode"
}

private fun zxingFormatLabel(format: BarcodeFormat): String = when (format) {
    BarcodeFormat.QR_CODE -> "QR Code"
    BarcodeFormat.EAN_13 -> "EAN-13"
    BarcodeFormat.EAN_8 -> "EAN-8"
    BarcodeFormat.UPC_A -> "UPC-A"
    BarcodeFormat.UPC_E -> "UPC-E"
    BarcodeFormat.CODE_128 -> "Code 128"
    BarcodeFormat.CODE_39 -> "Code 39"
    BarcodeFormat.CODE_93 -> "Code 93"
    BarcodeFormat.ITF -> "ITF"
    BarcodeFormat.CODABAR -> "Codabar"
    BarcodeFormat.PDF_417 -> "PDF417"
    BarcodeFormat.AZTEC -> "Aztec"
    BarcodeFormat.DATA_MATRIX -> "Data Matrix"
    else -> "Barcode"
}

private fun barcodeTypeLabel(type: Int, raw: String): String = when {
    raw.startsWith("upi://", true) -> "UPI Payment"
    type == Barcode.TYPE_URL || isActionableLink(type, raw) && !raw.startsWith("tel:", true) && !raw.startsWith("mailto:", true) -> "Web Link"
    type == Barcode.TYPE_WIFI || raw.startsWith("WIFI:", true) -> "Wi-Fi"
    type == Barcode.TYPE_EMAIL || raw.startsWith("mailto:", true) -> "Email"
    type == Barcode.TYPE_PHONE || raw.startsWith("tel:", true) -> "Phone"
    type == Barcode.TYPE_CONTACT_INFO || raw.startsWith("BEGIN:VCARD", true) -> "Contact"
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
