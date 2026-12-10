package com.example.scanner

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.graphics.PointF
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.SfEditorContainer
import com.example.core.ui.SfStatusBanner
import com.example.ui.theme.Cobalt500
import com.example.ui.theme.DeepNavy950
import com.example.ui.theme.PureWhite
import java.io.File
import kotlin.math.hypot

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScannerScreen(
    container: SfEditorContainer,
    onNavigateBack: () -> Unit,
    onOpenDocument: (Long) -> Unit
) {
    val vm: ScannerViewModel = viewModel(factory = ScannerViewModel.Factory(container))
    val state by vm.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> hasCameraPermission = granted }

    val galleryPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(maxItems = 20)
    ) { uris -> vm.onImportImages(uris) }

    var showSaveDialog by remember { mutableStateOf(false) }
    var saveAsJpg by remember { mutableStateOf(false) }
    var saveFileName by remember { mutableStateOf("") }

    LaunchedEffect(state.lastSavedDocument) {
        val saved = state.lastSavedDocument
        if (saved != null && saved.mimeType == "application/pdf") {
            vm.clearSavedDocumentEvent()
            onOpenDocument(saved.id)
        }
    }

    BackHandler {
        when (state.stage) {
            ScannerStage.CROP_ADJUST -> vm.openReviewStudio()
            ScannerStage.REVIEW_AND_EDIT -> onNavigateBack()
            ScannerStage.CAMERA_CAPTURE -> {
                if (state.pages.isNotEmpty()) vm.openReviewStudio() else onNavigateBack()
            }
        }
    }

    when (state.stage) {
        ScannerStage.CAMERA_CAPTURE -> {
            CameraCaptureStage(
                state = state,
                hasCameraPermission = hasCameraPermission,
                onRequestPermission = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
                onImportGallery = {
                    galleryPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onModeSelected = vm::setMode,
                onToggleFlash = vm::toggleFlash,
                onPhotoCaptured = vm::onCapturedFile,
                onOpenReview = vm::openReviewStudio,
                onBack = onNavigateBack,
                tempDir = container.fileManager.tempDir
            )
        }

        ScannerStage.CROP_ADJUST -> {
            CropAdjustmentStage(
                state = state,
                onCornerDrag = vm::updateQuadCorner,
                onAutoDetect = vm::autoDetectCurrentQuad,
                onFullFrame = vm::resetCurrentQuadFullFrame,
                onApplyCrop = vm::applyCropAndProceedToReview,
                onBack = { vm.openReviewStudio() }
            )
        }

        ScannerStage.REVIEW_AND_EDIT -> {
            ReviewAndEditStage(
                state = state,
                onBack = onNavigateBack,
                onSelectPage = vm::selectPage,
                onAddMoreCamera = vm::openCameraForMorePages,
                onAddMoreGallery = {
                    galleryPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onEditCrop = { vm.openCropEditor(state.selectedPageIndex) },
                onRotate = vm::rotateCurrentPage,
                onRetake = { vm.startRetakePage(state.selectedPageIndex) },
                onDeletePage = { vm.deletePage(state.selectedPageIndex) },
                onMovePageLeft = { vm.movePage(state.selectedPageIndex, -1) },
                onMovePageRight = { vm.movePage(state.selectedPageIndex, 1) },
                onFilterChange = { filter -> vm.updateCurrentAdjustments { it.copy(filter = filter) } },
                onBrightnessChange = { b -> vm.updateCurrentAdjustments { it.copy(brightness = b) } },
                onContrastChange = { c -> vm.updateCurrentAdjustments { it.copy(contrast = c) } },
                onSharpnessChange = { sh -> vm.updateCurrentAdjustments { it.copy(sharpness = sh) } },
                onDismissBanner = vm::clearBanner,
                onSavePdfClick = {
                    saveAsJpg = false
                    saveFileName = ""
                    showSaveDialog = true
                },
                onSaveJpgClick = {
                    saveAsJpg = true
                    saveFileName = ""
                    showSaveDialog = true
                }
            )
        }
    }

    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text(if (saveAsJpg) "Save Scans as JPG" else "Save Document as PDF") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (saveAsJpg) {
                            "Saves ${state.pages.size} enhanced page(s) as high-quality JPG files in your local Documents folder."
                        } else {
                            "Creates a local multi-page PDF (${state.pages.size} page(s)) offline with no cloud upload."
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OutlinedTextField(
                        value = saveFileName,
                        onValueChange = { saveFileName = it },
                        label = { Text("Document Name (optional)") },
                        placeholder = { Text("e.g., Invoice_Dec2026") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("scanner_save_name_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showSaveDialog = false
                        if (saveAsJpg) vm.saveScanAsJpg(saveFileName) else vm.saveScanAsPdf(saveFileName)
                    },
                    modifier = Modifier.testTag("scanner_confirm_save")
                ) {
                    Text(if (saveAsJpg) "Save JPG" else "Save PDF")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun CameraCaptureStage(
    state: ScannerUiState,
    hasCameraPermission: Boolean,
    onRequestPermission: () -> Unit,
    onImportGallery: () -> Unit,
    onModeSelected: (ScanMode) -> Unit,
    onToggleFlash: () -> Unit,
    onPhotoCaptured: (File) -> Unit,
    onOpenReview: () -> Unit,
    onBack: () -> Unit,
    tempDir: File
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DeepNavy950)
    ) {
        if (hasCameraPermission) {
            val previewView = remember { PreviewView(context) }

            DisposableEffect(lifecycleOwner, state.flashEnabled) {
                val providerFuture = ProcessCameraProvider.getInstance(context)
                val executor = ContextCompat.getMainExecutor(context)
                var cameraProvider: ProcessCameraProvider? = null
                providerFuture.addListener({
                    runCatching {
                        val provider = providerFuture.get()
                        cameraProvider = provider
                        val preview = Preview.Builder().build().also {
                            it.surfaceProvider = previewView.surfaceProvider
                        }
                        val capture = ImageCapture.Builder()
                            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                            .setFlashMode(
                                if (state.flashEnabled) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF
                            )
                            .build()
                        imageCapture = capture
                        provider.unbindAll()
                        provider.bindToLifecycle(
                            lifecycleOwner,
                            CameraSelector.DEFAULT_BACK_CAMERA,
                            preview,
                            capture
                        )
                    }.onFailure { Log.e("ScannerScreen", "CameraX bind error", it) }
                }, executor)
                onDispose {
                    runCatching { cameraProvider?.unbindAll() }
                }
            }

            AndroidView(
                factory = { previewView },
                modifier = Modifier.fillMaxSize()
            )

            // Subtle Document Auto-Edge Alignment Frame Overlay
            Canvas(modifier = Modifier.fillMaxSize()) {
                val marginX = size.width * 0.1f
                val marginY = size.height * 0.18f
                val rectW = size.width - marginX * 2
                val rectH = size.height * 0.56f
                val cornerLen = 36.dp.toPx()
                val stroke = 3.dp.toPx()
                val accent = Color(0xFFC4B5FD)

                // Top-left bracket
                drawLine(accent, Offset(marginX, marginY), Offset(marginX + cornerLen, marginY), stroke)
                drawLine(accent, Offset(marginX, marginY), Offset(marginX, marginY + cornerLen), stroke)
                // Top-right bracket
                drawLine(accent, Offset(marginX + rectW, marginY), Offset(marginX + rectW - cornerLen, marginY), stroke)
                drawLine(accent, Offset(marginX + rectW, marginY), Offset(marginX + rectW, marginY + cornerLen), stroke)
                // Bottom-left bracket
                drawLine(accent, Offset(marginX, marginY + rectH), Offset(marginX + cornerLen, marginY + rectH), stroke)
                drawLine(accent, Offset(marginX, marginY + rectH), Offset(marginX, marginY + rectH - cornerLen), stroke)
                // Bottom-right bracket
                drawLine(accent, Offset(marginX + rectW, marginY + rectH), Offset(marginX + rectW - cornerLen, marginY + rectH), stroke)
                drawLine(accent, Offset(marginX + rectW, marginY + rectH), Offset(marginX + rectW, marginY + rectH - cornerLen), stroke)
            }
        } else {
            // Permission / Gallery Fallback Card
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Filled.CameraAlt,
                    contentDescription = "Camera access",
                    tint = Cobalt500,
                    modifier = Modifier.size(64.dp)
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    text = "Camera Permission for Live Scanning",
                    style = MaterialTheme.typography.headlineSmall,
                    color = PureWhite
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Grant camera access to scan paper documents offline, or import existing photos from your gallery with automatic edge detection.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.78f)
                )
                Spacer(Modifier.height(24.dp))
                Button(
                    onClick = onRequestPermission,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("scanner_grant_camera_btn")
                ) {
                    Text("Enable Camera Scanner")
                }
                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    onClick = onImportGallery,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("scanner_import_gallery_fallback_btn")
                ) {
                    Icon(Icons.Filled.PhotoLibrary, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Import Photos to Scan", color = PureWhite)
                }
            }
        }

        // Top Bar Controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f))
                    .testTag("scanner_back_btn")
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = PureWhite)
            }
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.55f)
            ) {
                Text(
                    text = "${state.mode.label} • ${state.pages.size} pg",
                    style = MaterialTheme.typography.labelLarge,
                    color = PureWhite,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
            IconButton(
                onClick = onToggleFlash,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f))
                    .testTag("scanner_flash_btn")
            ) {
                Icon(
                    imageVector = if (state.flashEnabled) Icons.Filled.FlashOn else Icons.Filled.FlashOff,
                    contentDescription = "Toggle flash",
                    tint = if (state.flashEnabled) Color(0xFFFBBF24) else PureWhite
                )
            }
        }

        // Bottom Controls Overlay
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.72f))
                .navigationBarsPadding()
                .padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(ScanMode.entries) { mode ->
                    val active = state.mode == mode
                    Surface(
                        shape = CircleShape,
                        color = if (active) Cobalt500 else Color.White.copy(alpha = 0.14f),
                        modifier = Modifier
                            .testTag("scan_mode_${mode.name.lowercase()}")
                            .clickable { onModeSelected(mode) }
                    ) {
                        Text(
                            text = mode.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = PureWhite,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = state.statusMessage ?: state.mode.hint,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.8f)
            )
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = onImportGallery,
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.16f))
                        .testTag("scanner_gallery_btn")
                ) {
                    Icon(Icons.Filled.PhotoLibrary, contentDescription = "Import photos", tint = PureWhite)
                }

                // Shutter button
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .border(4.dp, PureWhite, CircleShape)
                        .padding(6.dp)
                        .clip(CircleShape)
                        .background(if (hasCameraPermission) PureWhite else Color.Gray)
                        .testTag("scanner_shutter_btn")
                        .clickable(enabled = hasCameraPermission && !state.isProcessing) {
                            val capture = imageCapture ?: return@clickable
                            val outFile = File(tempDir, "cap_${System.currentTimeMillis()}.jpg")
                            val options = ImageCapture.OutputFileOptions.Builder(outFile).build()
                            capture.takePicture(
                                options,
                                ContextCompat.getMainExecutor(context),
                                object : ImageCapture.OnImageSavedCallback {
                                    override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                        onPhotoCaptured(outFile)
                                    }

                                    override fun onError(exception: ImageCaptureException) {
                                        Log.e("ScannerScreen", "Capture failed", exception)
                                    }
                                }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (state.isProcessing) {
                        CircularProgressIndicator(modifier = Modifier.size(26.dp), strokeWidth = 2.5.dp)
                    }
                }

                // Done / Pages count pill
                if (state.pages.isNotEmpty()) {
                    Button(
                        onClick = onOpenReview,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.testTag("scanner_done_btn")
                    ) {
                        Text("Edit (${state.pages.size})")
                    }
                } else {
                    Spacer(Modifier.width(52.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CropAdjustmentStage(
    state: ScannerUiState,
    onCornerDrag: (Int, PointF) -> Unit,
    onAutoDetect: () -> Unit,
    onFullFrame: () -> Unit,
    onApplyCrop: () -> Unit,
    onBack: () -> Unit
) {
    val page = state.pages.getOrNull(state.selectedPageIndex) ?: return
    val rawBitmap = remember(page.rawFilePath) {
        BitmapFactory.decodeFile(page.rawFilePath)
    }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    var activeCorner by remember { mutableIntStateOf(-1) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Adjust Document Edges") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    TextButton(onClick = onAutoDetect, modifier = Modifier.testTag("crop_auto_btn")) {
                        Text("Auto")
                    }
                    TextButton(onClick = onFullFrame, modifier = Modifier.testTag("crop_full_btn")) {
                        Text("Full")
                    }
                }
            )
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onAutoDetect,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.AutoFixHigh, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Auto Detect")
                    }
                    Button(
                        onClick = onApplyCrop,
                        enabled = !state.isProcessing,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("crop_apply_btn")
                    ) {
                        Icon(Icons.Filled.Check, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Apply Crop")
                    }
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(DeepNavy950)
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            if (rawBitmap != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .onSizeChanged { boxSize = it }
                        .pointerInput(page.id, boxSize) {
                            detectDragGestures(
                                onDragStart = { start ->
                                    if (boxSize.width == 0 || boxSize.height == 0) return@detectDragGestures
                                    val corners = page.quad.asList().map {
                                        Offset(it.x * boxSize.width, it.y * boxSize.height)
                                    }
                                    activeCorner = corners.indices.minByOrNull { idx ->
                                        hypot((corners[idx].x - start.x).toDouble(), (corners[idx].y - start.y).toDouble())
                                    } ?: -1
                                },
                                onDragEnd = { activeCorner = -1 },
                                onDragCancel = { activeCorner = -1 },
                                onDrag = { change, _ ->
                                    change.consume()
                                    if (activeCorner in 0..3 && boxSize.width > 0 && boxSize.height > 0) {
                                        val nx = (change.position.x / boxSize.width).coerceIn(0.01f, 0.99f)
                                        val ny = (change.position.y / boxSize.height).coerceIn(0.01f, 0.99f)
                                        onCornerDrag(activeCorner, PointF(nx, ny))
                                    }
                                }
                            )
                        }
                ) {
                    Image(
                        bitmap = rawBitmap.asImageBitmap(),
                        contentDescription = "Captured page for edge crop",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.FillBounds
                    )
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val pts = page.quad.asList().map { Offset(it.x * size.width, it.y * size.height) }
                        val path = Path().apply {
                            moveTo(pts[0].x, pts[0].y)
                            lineTo(pts[1].x, pts[1].y)
                            lineTo(pts[2].x, pts[2].y)
                            lineTo(pts[3].x, pts[3].y)
                            close()
                        }
                        drawPath(path, Color(0x338B5CF6))
                        drawPath(path, Color(0xFF8B5CF6), style = Stroke(width = 3.dp.toPx()))
                        pts.forEach { p ->
                            drawCircle(PureWhite, radius = 12.dp.toPx(), center = p)
                            drawCircle(Cobalt500, radius = 8.dp.toPx(), center = p)
                        }
                    }
                }
            }
            if (state.isProcessing) {
                CircularProgressIndicator(color = PureWhite)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReviewAndEditStage(
    state: ScannerUiState,
    onBack: () -> Unit,
    onSelectPage: (Int) -> Unit,
    onAddMoreCamera: () -> Unit,
    onAddMoreGallery: () -> Unit,
    onEditCrop: () -> Unit,
    onRotate: () -> Unit,
    onRetake: () -> Unit,
    onDeletePage: () -> Unit,
    onMovePageLeft: () -> Unit,
    onMovePageRight: () -> Unit,
    onFilterChange: (ScanFilterType) -> Unit,
    onBrightnessChange: (Float) -> Unit,
    onContrastChange: (Float) -> Unit,
    onSharpnessChange: (Float) -> Unit,
    onDismissBanner: () -> Unit,
    onSavePdfClick: () -> Unit,
    onSaveJpgClick: () -> Unit
) {
    val currentPage = state.pages.getOrNull(state.selectedPageIndex)
    val previewBitmap = remember(currentPage?.processedFilePath, state.previewRevision) {
        currentPage?.let { BitmapFactory.decodeFile(it.processedFilePath) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Scan Studio (${state.pages.size} pg)") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = onAddMoreCamera, modifier = Modifier.testTag("review_add_camera_btn")) {
                        Icon(Icons.Filled.AddAPhoto, contentDescription = "Scan another page")
                    }
                    IconButton(onClick = onAddMoreGallery, modifier = Modifier.testTag("review_add_gallery_btn")) {
                        Icon(Icons.Filled.PhotoLibrary, contentDescription = "Add from gallery")
                    }
                }
            )
        },
        bottomBar = {
            Surface(tonalElevation = 4.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onSaveJpgClick,
                        enabled = state.pages.isNotEmpty() && !state.isProcessing,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("scanner_save_jpg_btn")
                    ) {
                        Icon(Icons.Filled.Image, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Save JPG")
                    }
                    Button(
                        onClick = onSavePdfClick,
                        enabled = state.pages.isNotEmpty() && !state.isProcessing,
                        modifier = Modifier
                            .weight(1.3f)
                            .testTag("scanner_save_pdf_btn")
                    ) {
                        Icon(Icons.Filled.PictureAsPdf, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Save PDF")
                    }
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            state.errorMessage?.let {
                SfStatusBanner(message = it, isError = true, onDismiss = onDismissBanner)
            }
            state.statusMessage?.let {
                SfStatusBanner(message = it, isError = false, onDismiss = onDismissBanner)
            }

            // Document Preview Frame
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(310.dp),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (previewBitmap != null) {
                        Image(
                            bitmap = previewBitmap.asImageBitmap(),
                            contentDescription = "Scanned page preview",
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(8.dp),
                            contentScale = ContentScale.Fit
                        )
                    }
                    if (state.isProcessing) {
                        CircularProgressIndicator()
                    }
                }
            }

            // Page Manipulation Toolbar (Crop, Rotate, Retake, Reorder, Delete)
            if (currentPage != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onEditCrop, modifier = Modifier.testTag("scan_crop_btn")) {
                        Icon(Icons.Filled.Crop, contentDescription = "Adjust Crop")
                    }
                    IconButton(onClick = onRotate, modifier = Modifier.testTag("scan_rotate_btn")) {
                        Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = "Rotate 90 degrees")
                    }
                    IconButton(onClick = onRetake, modifier = Modifier.testTag("scan_retake_btn")) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Retake page")
                    }
                    IconButton(
                        onClick = onMovePageLeft,
                        enabled = state.selectedPageIndex > 0
                    ) {
                        Icon(Icons.Filled.KeyboardArrowLeft, contentDescription = "Move page earlier")
                    }
                    IconButton(
                        onClick = onMovePageRight,
                        enabled = state.selectedPageIndex < state.pages.lastIndex
                    ) {
                        Icon(Icons.Filled.KeyboardArrowRight, contentDescription = "Move page later")
                    }
                    IconButton(onClick = onDeletePage, modifier = Modifier.testTag("scan_delete_btn")) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete page", tint = MaterialTheme.colorScheme.error)
                    }
                }

                // Multi-page thumbnail strip
                if (state.pages.size > 1) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        itemsIndexed(state.pages) { idx, _ ->
                            val selected = idx == state.selectedPageIndex
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.clickable { onSelectPage(idx) }
                            ) {
                                Text(
                                    text = "Page ${idx + 1}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }

                // Filter selector
                Text("Enhancement Filter", style = MaterialTheme.typography.titleMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ScanFilterType.entries) { filter ->
                        FilterChip(
                            selected = currentPage.adjustments.filter == filter,
                            onClick = { onFilterChange(filter) },
                            label = { Text(filter.label) },
                            modifier = Modifier.testTag("scan_filter_${filter.name.lowercase()}")
                        )
                    }
                }

                // Fine adjustment sliders (Brightness, Contrast, Sharpness)
                var brightnessSlider by remember(currentPage.id) { mutableStateOf(currentPage.adjustments.brightness) }
                var contrastSlider by remember(currentPage.id) { mutableStateOf(currentPage.adjustments.contrast) }
                var sharpnessSlider by remember(currentPage.id) { mutableStateOf(currentPage.adjustments.sharpness) }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "Brightness (${brightnessSlider.toInt()})",
                        style = MaterialTheme.typography.labelMedium
                    )
                    Slider(
                        value = brightnessSlider,
                        onValueChange = { brightnessSlider = it },
                        onValueChangeFinished = { onBrightnessChange(brightnessSlider) },
                        valueRange = -50f..50f
                    )
                    Text(
                        "Contrast (${String.format("%.2f", contrastSlider)}x)",
                        style = MaterialTheme.typography.labelMedium
                    )
                    Slider(
                        value = contrastSlider,
                        onValueChange = { contrastSlider = it },
                        onValueChangeFinished = { onContrastChange(contrastSlider) },
                        valueRange = 0.6f..1.8f
                    )
                    Text(
                        "Sharpness (${(sharpnessSlider * 100).toInt()}%)",
                        style = MaterialTheme.typography.labelMedium
                    )
                    Slider(
                        value = sharpnessSlider,
                        onValueChange = { sharpnessSlider = it },
                        onValueChangeFinished = { onSharpnessChange(sharpnessSlider) },
                        valueRange = 0f..1f
                    )
                }
            }
        }
    }
}
