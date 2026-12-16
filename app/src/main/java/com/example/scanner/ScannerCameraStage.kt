package com.example.scanner

import android.util.Log
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.theme.DeepNavy950
import com.example.ui.theme.PureWhite
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.max

private val ScannerPurple = Color(0xFF7C3AED)
private val ScannerLavender = Color(0xFFC4B5FD)

@Composable
internal fun ScannerCameraStage(
    state: ScannerUiState,
    hasCameraPermission: Boolean,
    onRequestPermission: () -> Unit,
    onImportGallery: () -> Unit,
    onModeSelected: (ScanMode) -> Unit,
    onToggleFlash: () -> Unit,
    onToggleAutoCapture: () -> Unit,
    onPhotoCaptured: (File) -> Unit,
    onOpenReview: () -> Unit,
    onLaunchSmartScanner: (() -> Unit)? = null,
    onBack: () -> Unit,
    tempDir: File
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var isCapturingPhoto by remember { mutableStateOf(false) }
    var detectionState by remember { mutableStateOf(LiveDetectionState()) }
    var lastHandledAutoTrigger by remember { mutableLongStateOf(0L) }

    val latestAutoCaptureEnabled by rememberUpdatedState(state.autoCaptureEnabled)
    val latestBusy by rememberUpdatedState(state.isProcessing || isCapturingPhoto)

    fun triggerCapture() {
        val capture = imageCapture ?: return
        if (isCapturingPhoto || state.isProcessing) return
        isCapturingPhoto = true
        val outFile = File(tempDir, "cap_${System.currentTimeMillis()}.jpg")
        val options = ImageCapture.OutputFileOptions.Builder(outFile).build()
        capture.takePicture(
            options,
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    isCapturingPhoto = false
                    onPhotoCaptured(outFile)
                }

                override fun onError(exception: ImageCaptureException) {
                    isCapturingPhoto = false
                    Log.e("ScannerCameraStage", "Capture failed", exception)
                }
            }
        )
    }

    // Trigger hands-free auto-capture when 1.2s stability threshold completes
    LaunchedEffect(detectionState.autoCaptureTriggerId) {
        val triggerId = detectionState.autoCaptureTriggerId
        if (triggerId > 0L && triggerId != lastHandledAutoTrigger) {
            lastHandledAutoTrigger = triggerId
            if (state.autoCaptureEnabled && hasCameraPermission && !state.isProcessing && !isCapturingPhoto) {
                triggerCapture()
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DeepNavy950)
    ) {
        if (hasCameraPermission) {
            val previewView = remember {
                PreviewView(context).apply {
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                    implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                }
            }

            DisposableEffect(lifecycleOwner, state.flashEnabled) {
                val analysisExecutor = Executors.newSingleThreadExecutor()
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
                        val capture = ImageCapture.Builder()
                            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                            .setFlashMode(
                                if (state.flashEnabled) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF
                            )
                            .build()

                        val analysis = ImageAnalysis.Builder()
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .build()
                            .also { imageAnalysis ->
                                imageAnalysis.setAnalyzer(
                                    analysisExecutor,
                                    LiveDocumentAnalyzer(
                                        isAutoCaptureEnabled = { latestAutoCaptureEnabled },
                                        isCaptureBusy = { latestBusy },
                                        onStateUpdate = { updated ->
                                            mainExecutor.execute {
                                                detectionState = updated
                                            }
                                        }
                                    )
                                )
                            }

                        imageCapture = capture
                        provider.unbindAll()
                        provider.bindToLifecycle(
                            lifecycleOwner,
                            CameraSelector.DEFAULT_BACK_CAMERA,
                            preview,
                            capture,
                            analysis
                        )
                    }.onFailure { Log.e("ScannerCameraStage", "CameraX bind error", it) }
                }, mainExecutor)

                onDispose {
                    runCatching { cameraProvider?.unbindAll() }
                    runCatching { analysisExecutor.shutdown() }
                }
            }

            AndroidView(
                factory = { previewView },
                modifier = Modifier.fillMaxSize()
            )

            // Live animated glowing purple quadrilateral overlay
            LiveDocumentQuadOverlay(
                detectionState = detectionState,
                modifier = Modifier.fillMaxSize()
            )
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
                    tint = ScannerLavender,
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
                    text = "Grant camera access to auto-detect document corners in real time, or import existing photos from your gallery.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.78f)
                )
                Spacer(Modifier.height(24.dp))
                Button(
                    onClick = onRequestPermission,
                    colors = ButtonDefaults.buttonColors(containerColor = ScannerPurple),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("scanner_grant_camera_btn")
                ) {
                    Text("Enable Camera Scanner")
                }
                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    onClick = onImportGallery,
                    border = BorderStroke(1.dp, ScannerLavender.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("scanner_import_gallery_fallback_btn")
                ) {
                    Icon(Icons.Filled.PhotoLibrary, contentDescription = null, tint = PureWhite)
                    Spacer(Modifier.width(8.dp))
                    Text("Import Photos to Scan", color = PureWhite)
                }
            }
        }

        // Top Bar Controls: Back | Auto-Capture Toggle Pill | Flash
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.50f))
                    .testTag("scanner_back_btn")
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = PureWhite)
            }

            // Auto-Capture Toggle Pill (ON by default)
            val pillBg by animateColorAsState(
                targetValue = if (state.autoCaptureEnabled) ScannerPurple.copy(alpha = 0.92f) else Color.Black.copy(alpha = 0.58f),
                animationSpec = tween(220),
                label = "autoCaptureBg"
            )
            Surface(
                shape = CircleShape,
                color = pillBg,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (state.autoCaptureEnabled) ScannerLavender else Color.White.copy(alpha = 0.35f)
                ),
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onToggleAutoCapture)
                    .testTag("scanner_auto_capture_toggle")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = "Auto-Capture toggle",
                        tint = if (state.autoCaptureEnabled) PureWhite else Color.White.copy(alpha = 0.7f),
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (state.autoCaptureEnabled) "Auto-Capture ON" else "Auto-Capture OFF",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = PureWhite
                    )
                }
            }

            IconButton(
                onClick = onToggleFlash,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.50f))
                    .testTag("scanner_flash_btn")
            ) {
                Icon(
                    imageVector = if (state.flashEnabled) Icons.Filled.FlashOn else Icons.Filled.FlashOff,
                    contentDescription = "Toggle flash",
                    tint = if (state.flashEnabled) Color(0xFFFBBF24) else PureWhite
                )
            }
        }

        // Bottom Controls Overlay + Floating Guidance Pill
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (hasCameraPermission) {
                val indicatorColor by animateColorAsState(
                    targetValue = when {
                        detectionState.stabilityProgress > 0.25f -> Color(0xFF22C55E)
                        detectionState.isDocumentDetected -> ScannerLavender
                        else -> Color.White.copy(alpha = 0.55f)
                    },
                    label = "guidanceDot"
                )
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.68f),
                    border = BorderStroke(
                        1.dp,
                        if (detectionState.isDocumentDetected) ScannerPurple.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.2f)
                    ),
                    modifier = Modifier
                        .padding(bottom = 12.dp)
                        .testTag("scanner_guidance_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(indicatorColor)
                        )
                        Text(
                            text = if (isCapturingPhoto || state.isProcessing) {
                                "Processing scan..."
                            } else {
                                detectionState.guidanceText
                            },
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                            color = PureWhite
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.78f))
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
                            color = if (active) ScannerPurple else Color.White.copy(alpha = 0.14f),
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
                    color = Color.White.copy(alpha = 0.78f)
                )
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 28.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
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
                        if (onLaunchSmartScanner != null) {
                            IconButton(
                                onClick = onLaunchSmartScanner,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(ScannerPurple.copy(alpha = 0.85f))
                                    .testTag("scanner_mlkit_btn")
                            ) {
                                Icon(Icons.Filled.AutoAwesome, contentDescription = "Smart Document Scanner", tint = PureWhite, modifier = Modifier.size(20.dp))
                            }
                        }
                    }

                    // Shutter Button with Animated Auto-Capture Progress Ring
                    val animatedProgress by animateFloatAsState(
                        targetValue = if (state.autoCaptureEnabled && !isCapturingPhoto && !state.isProcessing) {
                            detectionState.stabilityProgress
                        } else {
                            0f
                        },
                        animationSpec = tween(durationMillis = 90),
                        label = "autoCaptureRing"
                    )

                    Box(
                        modifier = Modifier.size(84.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        // Circular progress ring around shutter
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val strokeW = 4.dp.toPx()
                            val inset = strokeW / 2f
                            val arcSize = Size(size.width - strokeW, size.height - strokeW)
                            drawArc(
                                color = Color.White.copy(alpha = 0.25f),
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                topLeft = Offset(inset, inset),
                                size = arcSize,
                                style = Stroke(width = strokeW)
                            )
                            if (animatedProgress > 0.01f) {
                                drawArc(
                                    color = ScannerPurple,
                                    startAngle = -90f,
                                    sweepAngle = 360f * animatedProgress,
                                    useCenter = false,
                                    topLeft = Offset(inset, inset),
                                    size = arcSize,
                                    style = Stroke(width = strokeW + 1.5.dp.toPx(), cap = StrokeCap.Round)
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .size(68.dp)
                                .clip(CircleShape)
                                .border(3.dp, PureWhite, CircleShape)
                                .padding(5.dp)
                                .clip(CircleShape)
                                .background(
                                    if (hasCameraPermission) {
                                        if (animatedProgress > 0.7f) ScannerLavender else PureWhite
                                    } else {
                                        Color.Gray
                                    }
                                )
                                .testTag("scanner_shutter_btn")
                                .clickable(enabled = hasCameraPermission && !state.isProcessing && !isCapturingPhoto) {
                                    triggerCapture()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (state.isProcessing || isCapturingPhoto) {
                                CircularProgressIndicator(
                                    color = ScannerPurple,
                                    modifier = Modifier.size(26.dp),
                                    strokeWidth = 2.5.dp
                                )
                            }
                        }
                    }

                    // Multi-page badge / Edit button
                    if (state.pages.isNotEmpty()) {
                        Button(
                            onClick = onOpenReview,
                            colors = ButtonDefaults.buttonColors(containerColor = ScannerPurple),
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
}

@Composable
private fun LiveDocumentQuadOverlay(
    detectionState: LiveDetectionState,
    modifier: Modifier = Modifier
) {
    val quad = detectionState.quad
    val alpha by animateFloatAsState(
        targetValue = if (quad != null) 1f else 0f,
        animationSpec = tween(220),
        label = "quadAlpha"
    )

    val target = quad ?: DocumentDetector.defaultInsetQuad()
    val animSpec = spring<Float>(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)

    val tlX by animateFloatAsState(target.topLeft.x, animSpec, label = "tlX")
    val tlY by animateFloatAsState(target.topLeft.y, animSpec, label = "tlY")
    val trX by animateFloatAsState(target.topRight.x, animSpec, label = "trX")
    val trY by animateFloatAsState(target.topRight.y, animSpec, label = "trY")
    val brX by animateFloatAsState(target.bottomRight.x, animSpec, label = "brX")
    val brY by animateFloatAsState(target.bottomRight.y, animSpec, label = "brY")
    val blX by animateFloatAsState(target.bottomLeft.x, animSpec, label = "blX")
    val blY by animateFloatAsState(target.bottomLeft.y, animSpec, label = "blY")

    Canvas(modifier = modifier) {
        if (alpha <= 0.02f) {
            // Subtle idle corner framing hints when looking for a document
            val marginX = size.width * 0.11f
            val marginY = size.height * 0.18f
            val rectW = size.width - marginX * 2f
            val rectH = size.height * 0.54f
            val len = 30.dp.toPx()
            val stroke = 2.5.dp.toPx()
            val guideColor = ScannerLavender.copy(alpha = 0.45f)

            drawLine(guideColor, Offset(marginX, marginY), Offset(marginX + len, marginY), stroke, StrokeCap.Round)
            drawLine(guideColor, Offset(marginX, marginY), Offset(marginX, marginY + len), stroke, StrokeCap.Round)

            drawLine(guideColor, Offset(marginX + rectW, marginY), Offset(marginX + rectW - len, marginY), stroke, StrokeCap.Round)
            drawLine(guideColor, Offset(marginX + rectW, marginY), Offset(marginX + rectW, marginY + len), stroke, StrokeCap.Round)

            drawLine(guideColor, Offset(marginX, marginY + rectH), Offset(marginX + len, marginY + rectH), stroke, StrokeCap.Round)
            drawLine(guideColor, Offset(marginX, marginY + rectH), Offset(marginX, marginY + rectH - len), stroke, StrokeCap.Round)

            drawLine(guideColor, Offset(marginX + rectW, marginY + rectH), Offset(marginX + rectW - len, marginY + rectH), stroke, StrokeCap.Round)
            drawLine(guideColor, Offset(marginX + rectW, marginY + rectH), Offset(marginX + rectW, marginY + rectH - len), stroke, StrokeCap.Round)
            return@Canvas
        }

        // Map normalized upright analyzer frame coords to PreviewView FILL_CENTER canvas coords
        val frameW = detectionState.uprightFrameWidth.coerceAtLeast(1).toFloat()
        val frameH = detectionState.uprightFrameHeight.coerceAtLeast(1).toFloat()
        val scale = max(size.width / frameW, size.height / frameH)
        val scaledW = frameW * scale
        val scaledH = frameH * scale
        val offsetX = (size.width - scaledW) / 2f
        val offsetY = (size.height - scaledH) / 2f

        fun mapPt(nx: Float, ny: Float): Offset = Offset(
            x = (offsetX + nx * scaledW).coerceIn(8f, size.width - 8f),
            y = (offsetY + ny * scaledH).coerceIn(8f, size.height - 8f)
        )

        val p0 = mapPt(tlX, tlY)
        val p1 = mapPt(trX, trY)
        val p2 = mapPt(brX, brY)
        val p3 = mapPt(blX, blY)

        val path = Path().apply {
            moveTo(p0.x, p0.y)
            lineTo(p1.x, p1.y)
            lineTo(p2.x, p2.y)
            lineTo(p3.x, p3.y)
            close()
        }

        // Translucent purple fill
        drawPath(
            path = path,
            color = ScannerPurple.copy(alpha = 0.20f * alpha)
        )

        // Outer soft purple glow halo
        drawPath(
            path = path,
            color = ScannerPurple.copy(alpha = 0.35f * alpha),
            style = Stroke(
                width = 9.dp.toPx(),
                join = StrokeJoin.Round,
                cap = StrokeCap.Round
            )
        )

        // Crisp glowing purple border (#7C3AED)
        drawPath(
            path = path,
            color = ScannerPurple.copy(alpha = alpha),
            style = Stroke(
                width = 3.2.dp.toPx(),
                join = StrokeJoin.Round,
                cap = StrokeCap.Round
            )
        )

        // Corner dots
        val outerR = 8.dp.toPx()
        val innerR = 4.5.dp.toPx()
        listOf(p0, p1, p2, p3).forEach { corner ->
            drawCircle(
                color = ScannerPurple.copy(alpha = 0.35f * alpha),
                radius = outerR * 1.45f,
                center = corner
            )
            drawCircle(
                color = PureWhite.copy(alpha = alpha),
                radius = outerR,
                center = corner
            )
            drawCircle(
                color = ScannerPurple.copy(alpha = alpha),
                radius = innerR,
                center = corner
            )
        }
    }
}
