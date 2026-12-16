package com.example.scanner

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.PointF
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.storage.DocumentFileManager
import com.example.ocr.OcrLanguage
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt

private enum class StudioActivePanel {
    NONE,
    FILTERS,
    ADJUST,
    RESIZE,
    MARKUP,
    CLEANUP
}

private data class MarkupColorOption(
    val label: String,
    val colorArgb: Int,
    val isHighlighter: Boolean = false
)

private val MarkupPalette = listOf(
    MarkupColorOption("Purple", 0xFF7C3AED.toInt()),
    MarkupColorOption("Black", 0xFF111827.toInt()),
    MarkupColorOption("Blue", 0xFF2563EB.toInt()),
    MarkupColorOption("Red", 0xFFDC2626.toInt()),
    MarkupColorOption("Highlight", 0xFFFACC15.toInt(), isHighlighter = true)
)

@Composable
internal fun ScannerReviewStage(
    state: ScannerUiState,
    fileManager: DocumentFileManager,
    onBack: () -> Unit,
    onTitleChange: (String) -> Unit,
    onSelectPage: (Int) -> Unit,
    onAddMoreCamera: () -> Unit,
    onAddMoreGallery: () -> Unit,
    onAddMoreSmartScan: (() -> Unit)? = null,
    onEditCrop: () -> Unit,
    onRotate: () -> Unit,
    onRetake: () -> Unit,
    onDeletePage: () -> Unit,
    onReorderPage: (Int, Int) -> Unit,
    onSelectFilter: (ScanFilterType) -> Unit,
    onApplyFilterToAllChange: (Boolean) -> Unit,
    onFilterIntensityChange: (Float) -> Unit,
    onBrightnessChange: (Float) -> Unit,
    onContrastChange: (Float) -> Unit,
    onPageSizeChange: (PageSizePreset) -> Unit,
    onCommitStrokes: (List<PageStroke>) -> Unit,
    onRunOcr: (OcrLanguage) -> Unit,
    onClearOcr: () -> Unit,
    onDismissBanner: () -> Unit,
    onAutoName: () -> Unit,
    onSelectIdCardPreset: (IdCardPreset) -> Unit,
    onSmartClean: () -> Unit,
    onOpenQualityCheck: () -> Unit,
    onQuickSavePdf: () -> Unit,
    onOpenSaveShareSheet: () -> Unit
) {
    val currentPage = state.pages.getOrNull(state.selectedPageIndex)
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current

    var activePanel by remember { mutableStateOf(StudioActivePanel.FILTERS) }
    var showIntensitySlider by remember { mutableStateOf(false) }
    var showAddPageSheet by remember { mutableStateOf(false) }
    var showPageSwitcher by remember { mutableStateOf(false) }
    var showReorderSheet by remember { mutableStateOf(false) }
    var showOcrSheet by remember { mutableStateOf(false) }

    // Zoom & pan state for active page preview
    var zoomScale by remember(currentPage?.id) { mutableFloatStateOf(1f) }
    var panOffset by remember(currentPage?.id) { mutableStateOf(Offset.Zero) }
    var canvasViewport by remember { mutableStateOf(IntSize.Zero) }

    // Interactive Markup & Cleanup pending strokes
    val pendingStrokes = remember(currentPage?.id) { mutableStateListOf<PageStroke>() }
    var activeDrawingPoints by remember { mutableStateOf<List<PointF>>(emptyList()) }
    var selectedMarkupOption by remember { mutableStateOf(MarkupPalette.first()) }
    var markupWidthFraction by remember { mutableFloatStateOf(0.012f) }
    var cleanupWidthFraction by remember { mutableFloatStateOf(0.036f) }

    val isDrawingMode = activePanel == StudioActivePanel.MARKUP || activePanel == StudioActivePanel.CLEANUP

    // Reset zoom cleanly when entering drawing/cleanup mode
    LaunchedEffect(isDrawingMode) {
        if (isDrawingMode) {
            zoomScale = 1f
            panOffset = Offset.Zero
        }
    }

    // Async decode of active processed page
    val previewBitmap by produceState<Bitmap?>(
        initialValue = null,
        key1 = currentPage?.processedFilePath,
        key2 = state.previewRevision
    ) {
        value = currentPage?.let {
            fileManager.decodeSampledBitmapFromFile(File(it.processedFilePath), 1600)
        }
    }

    // Async generation of live filter thumbnail previews for the active page
    val filterPreviews by produceState<Map<ScanFilterType, Bitmap>>(
        initialValue = emptyMap(),
        key1 = currentPage?.id,
        key2 = currentPage?.quad,
        key3 = currentPage?.adjustments?.rotationDegrees
    ) {
        val page = currentPage
        if (page == null) {
            value = emptyMap()
        } else {
            val raw = fileManager.decodeSampledBitmapFromFile(File(page.rawFilePath), 640)
            if (raw != null) {
                val map = ImageProcessingEngine.generateStudioFilterPreviews(
                    source = raw,
                    quad = page.quad,
                    rotationDegrees = page.adjustments.rotationDegrees
                )
                raw.recycle()
                value = map
            } else {
                value = emptyMap()
            }
        }
    }

    fun clampPreviewPan(offset: Offset, scale: Float, size: IntSize): Offset {
        if (scale <= 1.01f || size.width == 0 || size.height == 0) return Offset.Zero
        val maxX = (size.width * (scale - 1f)) / 2f
        val maxY = (size.height * (scale - 1f)) / 2f
        return Offset(offset.x.coerceIn(-maxX, maxX), offset.y.coerceIn(-maxY, maxY))
    }

    fun animatePreviewZoom(targetScale: Float, focusPoint: Offset? = null) {
        val startScale = zoomScale
        val startOffset = panOffset
        val clampedTarget = targetScale.coerceIn(1f, 4f)
        val endOffset = if (clampedTarget <= 1.01f || focusPoint == null || canvasViewport.width == 0) {
            Offset.Zero
        } else {
            val center = Offset(canvasViewport.width / 2f, canvasViewport.height / 2f)
            val focusFromCenter = focusPoint - center
            val ratio = clampedTarget / startScale.coerceAtLeast(1f)
            clampPreviewPan((startOffset - focusFromCenter) * ratio + focusFromCenter, clampedTarget, canvasViewport)
        }
        scope.launch {
            animate(0f, 1f, animationSpec = tween(220)) { f, _ ->
                zoomScale = startScale + (clampedTarget - startScale) * f
                panOffset = Offset(
                    startOffset.x + (endOffset.x - startOffset.x) * f,
                    startOffset.y + (endOffset.y - startOffset.y) * f
                )
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioDarkBar)
    ) {
        // 1. TOP BAR (#121212): Home/Close | Inline-Editable Dotted-Underline Title | Add Page & Share
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(StudioDarkBar)
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("review_home_btn")
            ) {
                Icon(
                    imageVector = Icons.Filled.Home,
                    contentDescription = "Home / Close",
                    tint = StudioTextPrimary
                )
            }

            // Inline editable title with subtle dotted bottom border
            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp)
                    .drawBehind {
                        val y = size.height - 1.dp.toPx()
                        drawLine(
                            color = StudioTextMuted.copy(alpha = 0.65f),
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1.2.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                        )
                    }
                    .padding(bottom = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                BasicTextField(
                    value = state.documentTitle,
                    onValueChange = onTitleChange,
                    singleLine = true,
                    cursorBrush = SolidColor(StudioLightPurple),
                    textStyle = TextStyle(
                        color = StudioTextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("studio_inline_title_input")
                )
            }

            IconButton(
                onClick = onAutoName,
                enabled = state.pages.isNotEmpty() && !state.isAutoNaming && !state.isProcessing,
                modifier = Modifier.testTag("review_auto_name_btn")
            ) {
                Icon(
                    imageVector = Icons.Filled.AutoAwesome,
                    contentDescription = "Auto-name document from content",
                    tint = if (state.isAutoNaming) StudioLightPurple else StudioTextPrimary
                )
            }

            IconButton(
                onClick = { showAddPageSheet = true },
                modifier = Modifier.testTag("review_top_add_btn")
            ) {
                Icon(
                    imageVector = Icons.Filled.AddPhotoAlternate,
                    contentDescription = "Add or import page",
                    tint = StudioTextPrimary
                )
            }

            IconButton(
                onClick = onOpenSaveShareSheet,
                enabled = state.pages.isNotEmpty() && !state.isProcessing,
                modifier = Modifier.testTag("scanner_share_btn")
            ) {
                Icon(
                    imageVector = Icons.Filled.Share,
                    contentDescription = "Share scan",
                    tint = StudioTextPrimary
                )
            }
        }

        // Dedicated ID Card Type Selector (Aadhaar, PAN, Voter ID, Driving License) in ID Card Mode
        if (state.mode == ScanMode.ID_CARD) {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF17171B))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(IdCardPreset.entries) { preset ->
                    FilterChip(
                        selected = state.idCardPreset == preset,
                        onClick = { onSelectIdCardPreset(preset) },
                        label = { Text(preset.label, style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = StudioAccentPurple,
                            selectedLabelColor = StudioTextPrimary,
                            labelColor = StudioTextMuted
                        ),
                        modifier = Modifier.testTag("id_preset_${preset.name.lowercase()}")
                    )
                }
            }
        }

        // 2. CENTER PREVIEW CANVAS (#2A2A2A) + FLOATING PAGE NAVIGATION BAR
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(StudioDarkCanvas)
                .clipToBounds()
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Status / Error Toast Banner (subtle dark overlay)
                val bannerText = state.errorMessage ?: state.statusMessage
                if (bannerText != null) {
                    Surface(
                        shape = CircleShape,
                        color = if (state.errorMessage != null) Color(0xFF991B1B) else Color.Black.copy(alpha = 0.72f),
                        modifier = Modifier
                            .padding(top = 8.dp, start = 16.dp, end = 16.dp)
                            .clickable(onClick = onDismissBanner)
                    ) {
                        Text(
                            text = bannerText,
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }
                }

                // Zoomable / Pannable Page Preview + Drawing Overlay
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .onSizeChanged { newSize ->
                            canvasViewport = newSize
                            panOffset = clampPreviewPan(panOffset, zoomScale, newSize)
                        }
                        .then(
                            if (!isDrawingMode) {
                                Modifier
                                    .pointerInput(currentPage?.id) {
                                        detectTapGestures(
                                            onDoubleTap = { tapOffset ->
                                                if (zoomScale > 1.05f) {
                                                    animatePreviewZoom(1f)
                                                } else {
                                                    animatePreviewZoom(2.2f, tapOffset)
                                                }
                                            }
                                        )
                                    }
                                    .pointerInput(currentPage?.id) {
                                        awaitEachGesture {
                                            awaitFirstDown(requireUnconsumed = false)
                                            do {
                                                val event = awaitPointerEvent()
                                                val pressed = event.changes.count { it.pressed }
                                                if (pressed >= 2) {
                                                    val z = event.calculateZoom()
                                                    val p = event.calculatePan()
                                                    val centroid = event.calculateCentroid(useCurrent = false)
                                                    val oldScale = zoomScale
                                                    val newScale = (oldScale * z).coerceIn(1f, 4f)
                                                    val center = Offset(canvasViewport.width / 2f, canvasViewport.height / 2f)
                                                    val focus = if (centroid == Offset.Unspecified) center else centroid
                                                    val deltaFocus = focus - center
                                                    val ratio = if (oldScale > 0f) newScale / oldScale else 1f
                                                    val rawOff = (panOffset - deltaFocus) * ratio + deltaFocus + p
                                                    zoomScale = newScale
                                                    panOffset = if (newScale <= 1.01f) Offset.Zero else clampPreviewPan(rawOff, newScale, canvasViewport)
                                                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                                                } else if (pressed == 1 && zoomScale > 1.01f) {
                                                    val p = event.calculatePan()
                                                    if (p != Offset.Zero) {
                                                        panOffset = clampPreviewPan(panOffset + p, zoomScale, canvasViewport)
                                                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                                                    }
                                                }
                                            } while (event.changes.any { it.pressed })
                                            if (zoomScale <= 1.02f) {
                                                zoomScale = 1f
                                                panOffset = Offset.Zero
                                            }
                                        }
                                    }
                            } else {
                                Modifier
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = previewBitmap
                    val density = LocalDensity.current

                    if (bmp != null && !bmp.isRecycled) {
                        val availW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
                        val availH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
                        val aspect = bmp.width.toFloat() / bmp.height.coerceAtLeast(1).toFloat()
                        val boxAspect = availW / availH

                        val fittedWpx: Float
                        val fittedHpx: Float
                        if (aspect > boxAspect) {
                            fittedWpx = availW
                            fittedHpx = availW / aspect
                        } else {
                            fittedHpx = availH
                            fittedWpx = availH * aspect
                        }

                        val fittedWdp = with(density) { fittedWpx.toDp() }
                        val fittedHdp = with(density) { fittedHpx.toDp() }

                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            shadowElevation = 8.dp,
                            color = Color.White,
                            modifier = Modifier
                                .size(width = fittedWdp, height = fittedHdp)
                                .graphicsLayer {
                                    scaleX = zoomScale
                                    scaleY = zoomScale
                                    translationX = panOffset.x
                                    translationY = panOffset.y
                                }
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .then(
                                        if (isDrawingMode) {
                                            Modifier.pointerInput(activePanel, selectedMarkupOption, markupWidthFraction, cleanupWidthFraction) {
                                                detectDragGestures(
                                                    onDragStart = { start ->
                                                        val nx = (start.x / fittedWpx).coerceIn(0f, 1f)
                                                        val ny = (start.y / fittedHpx).coerceIn(0f, 1f)
                                                        activeDrawingPoints = listOf(PointF(nx, ny))
                                                    },
                                                    onDrag = { change, _ ->
                                                        change.consume()
                                                        val nx = (change.position.x / fittedWpx).coerceIn(0f, 1f)
                                                        val ny = (change.position.y / fittedHpx).coerceIn(0f, 1f)
                                                        activeDrawingPoints = activeDrawingPoints + PointF(nx, ny)
                                                    },
                                                    onDragEnd = {
                                                        if (activeDrawingPoints.isNotEmpty()) {
                                                            val stroke = if (activePanel == StudioActivePanel.CLEANUP) {
                                                                PageStroke(
                                                                    points = activeDrawingPoints,
                                                                    colorArgb = AndroidColor.WHITE,
                                                                    widthFraction = cleanupWidthFraction,
                                                                    isHighlighter = false
                                                                )
                                                            } else {
                                                                PageStroke(
                                                                    points = activeDrawingPoints,
                                                                    colorArgb = selectedMarkupOption.colorArgb,
                                                                    widthFraction = if (selectedMarkupOption.isHighlighter) markupWidthFraction * 2.2f else markupWidthFraction,
                                                                    isHighlighter = selectedMarkupOption.isHighlighter
                                                                )
                                                            }
                                                            pendingStrokes.add(stroke)
                                                            activeDrawingPoints = emptyList()
                                                        }
                                                    },
                                                    onDragCancel = { activeDrawingPoints = emptyList() }
                                                )
                                            }
                                        } else {
                                            Modifier
                                        }
                                    )
                            ) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "Scanned page ${state.selectedPageIndex + 1}",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.FillBounds
                                )

                                // Live Markup / Cleanup stroke preview layer
                                if (pendingStrokes.isNotEmpty() || activeDrawingPoints.isNotEmpty()) {
                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                        val ref = min(size.width, size.height)

                                        fun drawStrokeOnCanvas(stroke: PageStroke) {
                                            if (stroke.points.isEmpty()) return
                                            val c = Color(stroke.colorArgb).copy(
                                                alpha = if (stroke.isHighlighter) 0.38f else 1f
                                            )
                                            val sw = (stroke.widthFraction * ref).coerceAtLeast(2f)
                                            if (stroke.points.size == 1) {
                                                val p = stroke.points.first()
                                                drawCircle(c, radius = sw / 2f, center = Offset(p.x * size.width, p.y * size.height))
                                            } else {
                                                val path = Path().apply {
                                                    moveTo(stroke.points[0].x * size.width, stroke.points[0].y * size.height)
                                                    for (i in 1 until stroke.points.size) {
                                                        lineTo(stroke.points[i].x * size.width, stroke.points[i].y * size.height)
                                                    }
                                                }
                                                drawPath(
                                                    path = path,
                                                    color = c,
                                                    style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
                                                )
                                            }
                                        }

                                        pendingStrokes.forEach { drawStrokeOnCanvas(it) }
                                        if (activeDrawingPoints.isNotEmpty()) {
                                            val previewStroke = if (activePanel == StudioActivePanel.CLEANUP) {
                                                PageStroke(activeDrawingPoints, AndroidColor.WHITE, cleanupWidthFraction, false)
                                            } else {
                                                PageStroke(
                                                    activeDrawingPoints,
                                                    selectedMarkupOption.colorArgb,
                                                    if (selectedMarkupOption.isHighlighter) markupWidthFraction * 2.2f else markupWidthFraction,
                                                    selectedMarkupOption.isHighlighter
                                                )
                                            }
                                            drawStrokeOnCanvas(previewStroke)
                                        }
                                    }
                                }
                            }
                        }
                    } else if (!state.isProcessing) {
                        CircularProgressIndicator(color = StudioLightPurple)
                    }

                    if (state.isProcessing) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.25f)),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = StudioLightPurple)
                        }
                    }

                    if (zoomScale > 1.05f && !isDrawingMode) {
                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.72f),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .clip(CircleShape)
                                .clickable { animatePreviewZoom(1f) }
                        ) {
                            Text(
                                text = "${(zoomScale * 100).roundToInt()}% • Reset",
                                style = MaterialTheme.typography.labelSmall,
                                color = StudioTextPrimary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }

                // Floating Page Navigation Bar: < | (+) | Page X of Y ^ | >
                Row(
                    modifier = Modifier
                        .padding(bottom = 12.dp, top = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = StudioDarkBar.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, StudioDarkBorder)
                    ) {
                        IconButton(
                            onClick = { onSelectPage(state.selectedPageIndex - 1) },
                            enabled = state.selectedPageIndex > 0,
                            modifier = Modifier
                                .size(38.dp)
                                .testTag("studio_prev_page_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ChevronLeft,
                                contentDescription = "Previous page",
                                tint = if (state.selectedPageIndex > 0) StudioTextPrimary else StudioTextMuted.copy(alpha = 0.35f)
                            )
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = StudioDarkBar.copy(alpha = 0.90f),
                        border = BorderStroke(1.dp, StudioLightPurple.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .clickable { showAddPageSheet = true }
                            .testTag("studio_floating_add_page_btn")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = "Add Page",
                                tint = StudioTextPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = StudioDarkBar.copy(alpha = 0.90f),
                        border = BorderStroke(1.dp, StudioDarkBorder),
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(enabled = state.pages.isNotEmpty()) { showPageSwitcher = true }
                            .testTag("scanner_page_counter_badge")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Page ${state.selectedPageIndex + 1} of ${state.pages.size}",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = StudioTextPrimary
                            )
                            Icon(
                                imageVector = Icons.Filled.KeyboardArrowUp,
                                contentDescription = "Open page switcher",
                                tint = StudioTextMuted,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = StudioDarkBar.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, StudioDarkBorder)
                    ) {
                        IconButton(
                            onClick = { onSelectPage(state.selectedPageIndex + 1) },
                            enabled = state.selectedPageIndex < state.pages.lastIndex,
                            modifier = Modifier
                                .size(38.dp)
                                .testTag("studio_next_page_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ChevronRight,
                                contentDescription = "Next page",
                                tint = if (state.selectedPageIndex < state.pages.lastIndex) StudioTextPrimary else StudioTextMuted.copy(alpha = 0.35f)
                            )
                        }
                    }
                }
            }
        }

        // 3. EXPANDABLE TOOL TRAYS (#121212) — Filter Tray, Adjust, Resize, Markup, Cleanup
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(StudioDarkBar)
        ) {
            HorizontalDivider(color = StudioDarkBorder.copy(alpha = 0.8f))

            // 3A. Adobe Scan-Style Live Filter Tray
            AnimatedVisibility(visible = activePanel == StudioActivePanel.FILTERS && currentPage != null) {
                if (currentPage != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF17171A))
                            .padding(top = 12.dp, bottom = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Live filter thumbnails row
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(ScanFilterType.studioFilters) { filter ->
                                val selected = currentPage.adjustments.filter == filter
                                val previewThumb = filterPreviews[filter]
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(5.dp),
                                    modifier = Modifier
                                        .width(72.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { onSelectFilter(filter) }
                                        .testTag("scan_filter_${filter.name.lowercase()}")
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = StudioDarkSurface,
                                        border = BorderStroke(
                                            width = if (selected) 2.5.dp else 1.dp,
                                            color = if (selected) StudioAccentPurple else StudioDarkBorder
                                        ),
                                        modifier = Modifier
                                            .size(width = 66.dp, height = 84.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier.fillMaxSize(),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (previewThumb != null && !previewThumb.isRecycled) {
                                                Image(
                                                    bitmap = previewThumb.asImageBitmap(),
                                                    contentDescription = filter.label,
                                                    modifier = Modifier.fillMaxSize(),
                                                    contentScale = ContentScale.Crop
                                                )
                                            } else {
                                                CircularProgressIndicator(
                                                    color = StudioLightPurple,
                                                    modifier = Modifier.size(18.dp),
                                                    strokeWidth = 2.dp
                                                )
                                            }
                                            if (selected) {
                                                Box(
                                                    modifier = Modifier
                                                        .align(Alignment.TopEnd)
                                                        .padding(4.dp)
                                                        .size(18.dp)
                                                        .clip(CircleShape)
                                                        .background(StudioAccentPurple),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Check,
                                                        contentDescription = null,
                                                        tint = StudioTextPrimary,
                                                        modifier = Modifier.size(12.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    Text(
                                        text = filter.label,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 11.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                        ),
                                        color = if (selected) StudioLightPurple else StudioTextMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }

                        // Apply to all pages toggle switch (left) + Filter intensity settings button (right)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.clickable {
                                    onApplyFilterToAllChange(!state.applyFilterToAllPages)
                                }
                            ) {
                                Switch(
                                    checked = state.applyFilterToAllPages,
                                    onCheckedChange = onApplyFilterToAllChange,
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = StudioTextPrimary,
                                        checkedTrackColor = StudioAccentPurple,
                                        uncheckedThumbColor = StudioTextMuted,
                                        uncheckedTrackColor = StudioDarkSurface
                                    ),
                                    modifier = Modifier.testTag("studio_apply_all_filters_switch")
                                )
                                Text(
                                    text = "Apply to all pages",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = StudioTextPrimary
                                )
                            }

                            Surface(
                                shape = CircleShape,
                                color = if (showIntensitySlider) StudioAccentPurple.copy(alpha = 0.25f) else StudioDarkSurface,
                                border = BorderStroke(
                                    1.dp,
                                    if (showIntensitySlider) StudioAccentPurple else StudioDarkBorder
                                ),
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { showIntensitySlider = !showIntensitySlider }
                                    .testTag("studio_filter_intensity_btn")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Tune,
                                        contentDescription = "Filter intensity",
                                        tint = if (showIntensitySlider) StudioLightPurple else StudioTextPrimary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "Intensity",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (showIntensitySlider) StudioLightPurple else StudioTextPrimary
                                    )
                                }
                            }
                        }

                        AnimatedVisibility(visible = showIntensitySlider) {
                            var intensityVal by remember(currentPage.id, currentPage.adjustments.filterIntensity) {
                                mutableFloatStateOf(currentPage.adjustments.filterIntensity)
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "${(intensityVal * 100).roundToInt()}%",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = StudioLightPurple,
                                    modifier = Modifier.width(42.dp)
                                )
                                Slider(
                                    value = intensityVal,
                                    onValueChange = { intensityVal = it },
                                    onValueChangeFinished = { onFilterIntensityChange(intensityVal) },
                                    valueRange = 0.3f..1.5f,
                                    colors = SliderDefaults.colors(
                                        thumbColor = StudioLightPurple,
                                        activeTrackColor = StudioAccentPurple
                                    ),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = StudioDarkBorder.copy(alpha = 0.6f))
                }
            }

            // 3B. Adjust Tray (Brightness & Contrast sliders)
            AnimatedVisibility(visible = activePanel == StudioActivePanel.ADJUST && currentPage != null) {
                if (currentPage != null) {
                    var brightnessSlider by remember(currentPage.id, currentPage.adjustments.brightness) {
                        mutableFloatStateOf(currentPage.adjustments.brightness)
                    }
                    var contrastSlider by remember(currentPage.id, currentPage.adjustments.contrast) {
                        mutableFloatStateOf(currentPage.adjustments.contrast)
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF17171A))
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Brightness (${brightnessSlider.roundToInt()})",
                                style = MaterialTheme.typography.labelMedium,
                                color = StudioTextPrimary
                            )
                            TextButton(
                                onClick = {
                                    brightnessSlider = 0f
                                    contrastSlider = 1.05f
                                    onBrightnessChange(0f)
                                    onContrastChange(1.05f)
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                            ) {
                                Text("Reset", color = StudioLightPurple, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        Slider(
                            value = brightnessSlider,
                            onValueChange = { brightnessSlider = it },
                            onValueChangeFinished = { onBrightnessChange(brightnessSlider) },
                            valueRange = -50f..50f,
                            colors = SliderDefaults.colors(thumbColor = StudioLightPurple, activeTrackColor = StudioAccentPurple)
                        )
                        Text(
                            text = "Contrast (${String.format(Locale.US, "%.2f", contrastSlider)}x)",
                            style = MaterialTheme.typography.labelMedium,
                            color = StudioTextPrimary
                        )
                        Slider(
                            value = contrastSlider,
                            onValueChange = { contrastSlider = it },
                            onValueChangeFinished = { onContrastChange(contrastSlider) },
                            valueRange = 0.6f..1.8f,
                            colors = SliderDefaults.colors(thumbColor = StudioLightPurple, activeTrackColor = StudioAccentPurple)
                        )
                    }
                    HorizontalDivider(color = StudioDarkBorder.copy(alpha = 0.6f))
                }
            }

            // 3C. Resize Tray (Auto fit, A4, Letter, Legal)
            AnimatedVisibility(visible = activePanel == StudioActivePanel.RESIZE && currentPage != null) {
                if (currentPage != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF17171A))
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Page Size Preset (PDF Export)",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = StudioTextPrimary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PageSizePreset.entries.forEach { preset ->
                                val selected = currentPage.adjustments.pageSize == preset
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) StudioAccentPurple else StudioDarkSurface,
                                    border = BorderStroke(1.dp, if (selected) StudioLightPurple else StudioDarkBorder),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { onPageSizeChange(preset) }
                                        .testTag("studio_resize_${preset.name.lowercase()}")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = preset.label,
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                            color = if (selected) StudioTextPrimary else StudioTextMuted,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                    HorizontalDivider(color = StudioDarkBorder.copy(alpha = 0.6f))
                }
            }

            // 3D. Markup Tray (Draw / Highlight / Sign on page)
            AnimatedVisibility(visible = activePanel == StudioActivePanel.MARKUP && currentPage != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF17171A))
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Markup • Draw directly on page",
                            style = MaterialTheme.typography.labelLarge,
                            color = StudioTextPrimary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { if (pendingStrokes.isNotEmpty()) pendingStrokes.removeAt(pendingStrokes.lastIndex) },
                                enabled = pendingStrokes.isNotEmpty(),
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo stroke", tint = StudioTextPrimary)
                            }
                            Button(
                                onClick = {
                                    if (pendingStrokes.isNotEmpty()) {
                                        onCommitStrokes(pendingStrokes.toList())
                                        pendingStrokes.clear()
                                    }
                                    activePanel = StudioActivePanel.NONE
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = StudioAccentPurple),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.testTag("studio_markup_apply_btn")
                            ) {
                                Text("Apply", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            MarkupPalette.forEach { option ->
                                val selected = selectedMarkupOption == option
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(Color(option.colorArgb))
                                        .border(
                                            width = if (selected) 2.5.dp else 1.dp,
                                            color = if (selected) StudioTextPrimary else StudioDarkBorder,
                                            shape = CircleShape
                                        )
                                        .clickable { selectedMarkupOption = option }
                                )
                            }
                        }
                        Slider(
                            value = markupWidthFraction,
                            onValueChange = { markupWidthFraction = it },
                            valueRange = 0.005f..0.028f,
                            colors = SliderDefaults.colors(thumbColor = StudioLightPurple, activeTrackColor = StudioAccentPurple),
                            modifier = Modifier.width(120.dp)
                        )
                    }
                }
                HorizontalDivider(color = StudioDarkBorder.copy(alpha = 0.6f))
            }

            // 3E. Cleanup Tray (White Eraser Brush to remove smudges/marks)
            AnimatedVisibility(visible = activePanel == StudioActivePanel.CLEANUP && currentPage != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF17171A))
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Cleanup • Paint over smudges to erase",
                            style = MaterialTheme.typography.labelLarge,
                            color = StudioTextPrimary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { if (pendingStrokes.isNotEmpty()) pendingStrokes.removeAt(pendingStrokes.lastIndex) },
                                enabled = pendingStrokes.isNotEmpty(),
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo erase", tint = StudioTextPrimary)
                            }
                            Button(
                                onClick = {
                                    if (pendingStrokes.isNotEmpty()) {
                                        onCommitStrokes(pendingStrokes.toList())
                                        pendingStrokes.clear()
                                    }
                                    activePanel = StudioActivePanel.NONE
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = StudioAccentPurple),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.testTag("studio_cleanup_apply_btn")
                            ) {
                                Text("Apply", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Brush Size", style = MaterialTheme.typography.labelSmall, color = StudioTextMuted)
                        Slider(
                            value = cleanupWidthFraction,
                            onValueChange = { cleanupWidthFraction = it },
                            valueRange = 0.015f..0.075f,
                            colors = SliderDefaults.colors(thumbColor = StudioLightPurple, activeTrackColor = StudioAccentPurple),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                HorizontalDivider(color = StudioDarkBorder.copy(alpha = 0.6f))
            }

            // 4. HORIZONTALLY SCROLLABLE 11-TOOL EDITING STRIP (#121212)
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(StudioDarkBar)
                    .padding(vertical = 8.dp),
                contentPadding = PaddingValues(horizontal = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                item {
                    StudioToolChip(
                        icon = Icons.Filled.TextFields,
                        label = "OCR",
                        selected = showOcrSheet,
                        enabled = currentPage != null,
                        testTag = "studio_tool_ocr",
                        onClick = {
                            showOcrSheet = true
                            onRunOcr(state.ocrLanguage)
                        }
                    )
                }
                item {
                    StudioToolChip(
                        icon = Icons.Filled.Refresh,
                        label = "Retake",
                        selected = false,
                        enabled = currentPage != null,
                        testTag = "scan_retake_btn",
                        onClick = onRetake
                    )
                }
                item {
                    StudioToolChip(
                        icon = Icons.Filled.Crop,
                        label = "Crop",
                        selected = false,
                        enabled = currentPage != null,
                        testTag = "scan_crop_btn",
                        onClick = onEditCrop
                    )
                }
                item {
                    StudioToolChip(
                        icon = Icons.AutoMirrored.Filled.RotateRight,
                        label = "Rotate",
                        selected = false,
                        enabled = currentPage != null && !state.isProcessing,
                        testTag = "scan_rotate_btn",
                        onClick = onRotate
                    )
                }
                item {
                    StudioToolChip(
                        icon = Icons.Filled.Draw,
                        label = "Markup",
                        selected = activePanel == StudioActivePanel.MARKUP,
                        enabled = currentPage != null,
                        testTag = "studio_tool_markup",
                        onClick = {
                            activePanel = if (activePanel == StudioActivePanel.MARKUP) StudioActivePanel.NONE else StudioActivePanel.MARKUP
                        }
                    )
                }
                item {
                    StudioToolChip(
                        icon = Icons.Filled.AutoAwesome,
                        label = "Filters",
                        selected = activePanel == StudioActivePanel.FILTERS,
                        enabled = currentPage != null,
                        testTag = "review_filters_btn",
                        onClick = {
                            activePanel = if (activePanel == StudioActivePanel.FILTERS) StudioActivePanel.NONE else StudioActivePanel.FILTERS
                        }
                    )
                }
                item {
                    StudioToolChip(
                        icon = Icons.Filled.FactCheck,
                        label = "Quality",
                        selected = false,
                        enabled = currentPage != null && !state.isProcessing,
                        tint = Color(0xFF34D399),
                        testTag = "studio_tool_quality_check",
                        onClick = onOpenQualityCheck
                    )
                }
                item {
                    StudioToolChip(
                        icon = Icons.Filled.AutoFixHigh,
                        label = "Smart Clean",
                        selected = currentPage?.adjustments?.filter == ScanFilterType.SMART_CLEAN,
                        enabled = currentPage != null && !state.isProcessing,
                        testTag = "studio_tool_smart_clean",
                        onClick = onSmartClean
                    )
                }
                item {
                    StudioToolChip(
                        icon = Icons.Filled.CleaningServices,
                        label = "Erase",
                        selected = activePanel == StudioActivePanel.CLEANUP,
                        enabled = currentPage != null,
                        testTag = "studio_tool_cleanup",
                        onClick = {
                            activePanel = if (activePanel == StudioActivePanel.CLEANUP) StudioActivePanel.NONE else StudioActivePanel.CLEANUP
                        }
                    )
                }
                item {
                    StudioToolChip(
                        icon = Icons.Filled.Tune,
                        label = "Adjust",
                        selected = activePanel == StudioActivePanel.ADJUST,
                        enabled = currentPage != null,
                        testTag = "studio_tool_adjust",
                        onClick = {
                            activePanel = if (activePanel == StudioActivePanel.ADJUST) StudioActivePanel.NONE else StudioActivePanel.ADJUST
                        }
                    )
                }
                item {
                    StudioToolChip(
                        icon = Icons.Filled.AspectRatio,
                        label = "Resize",
                        selected = activePanel == StudioActivePanel.RESIZE,
                        enabled = currentPage != null,
                        testTag = "studio_tool_resize",
                        onClick = {
                            activePanel = if (activePanel == StudioActivePanel.RESIZE) StudioActivePanel.NONE else StudioActivePanel.RESIZE
                        }
                    )
                }
                item {
                    StudioToolChip(
                        icon = Icons.Filled.GridView,
                        label = "Reorder",
                        selected = showReorderSheet,
                        enabled = state.pages.size > 1,
                        testTag = "review_reorder_btn",
                        onClick = { showReorderSheet = true }
                    )
                }
                item {
                    StudioToolChip(
                        icon = Icons.Filled.DeleteOutline,
                        label = "Delete",
                        selected = false,
                        enabled = currentPage != null && !state.isProcessing,
                        tint = Color(0xFFF87171),
                        testTag = "scan_delete_btn",
                        onClick = onDeletePage
                    )
                }
            }

            // 5. PINNED BOTTOM DUAL ACTION BUTTONS: [Keep scanning] | [Save PDF | ^]
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(StudioDarkBar)
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Outlined rounded pill: Keep scanning
                OutlinedButton(
                    onClick = onAddMoreCamera,
                    enabled = !state.isProcessing,
                    shape = CircleShape,
                    border = BorderStroke(1.2.dp, StudioTextPrimary.copy(alpha = 0.55f)),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("studio_keep_scanning_btn")
                ) {
                    Text(
                        text = "Keep scanning",
                        color = StudioTextPrimary,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1
                    )
                }

                // Filled purple split pill: Save PDF | ^
                Surface(
                    shape = CircleShape,
                    color = if (state.pages.isNotEmpty() && !state.isProcessing) StudioAccentPurple else StudioAccentPurple.copy(alpha = 0.45f),
                    modifier = Modifier
                        .weight(1.08f)
                        .height(48.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clickable(enabled = state.pages.isNotEmpty() && !state.isProcessing) {
                                    onQuickSavePdf()
                                }
                                .testTag("scanner_save_pdf_btn"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Save PDF",
                                color = StudioTextPrimary,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1
                            )
                        }
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .fillMaxHeight(0.55f)
                                .background(StudioTextPrimary.copy(alpha = 0.35f))
                        )
                        Box(
                            modifier = Modifier
                                .width(46.dp)
                                .fillMaxHeight()
                                .clickable(enabled = state.pages.isNotEmpty() && !state.isProcessing) {
                                    onOpenSaveShareSheet()
                                }
                                .testTag("scanner_save_dropdown_btn"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.KeyboardArrowUp,
                                contentDescription = "More save and share formats",
                                tint = StudioTextPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    // Modal Sheets
    if (showAddPageSheet) {
        StudioAddPageSheet(
            currentCount = state.pages.size,
            onCameraClick = onAddMoreCamera,
            onGalleryClick = onAddMoreGallery,
            onSmartScanClick = onAddMoreSmartScan,
            onDismiss = { showAddPageSheet = false }
        )
    }

    if (showPageSwitcher) {
        StudioPageSwitcherSheet(
            pages = state.pages,
            selectedIndex = state.selectedPageIndex,
            revision = state.previewRevision,
            fileManager = fileManager,
            onSelectPage = onSelectPage,
            onDismiss = { showPageSwitcher = false }
        )
    }

    if (showReorderSheet) {
        StudioReorderGridSheet(
            pages = state.pages,
            selectedIndex = state.selectedPageIndex,
            revision = state.previewRevision,
            fileManager = fileManager,
            onSelectPage = onSelectPage,
            onReorder = onReorderPage,
            onDismiss = { showReorderSheet = false }
        )
    }

    if (showOcrSheet) {
        StudioOcrSheet(
            pageNumber = state.selectedPageIndex + 1,
            isRunning = state.isRunningOcr,
            extractedText = state.ocrExtractedText,
            selectedLanguage = state.ocrLanguage,
            onSelectLanguage = { lang -> onRunOcr(lang) },
            onDismiss = {
                showOcrSheet = false
                onClearOcr()
            }
        )
    }
}

@Composable
private fun StudioToolChip(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    enabled: Boolean,
    tint: Color = StudioTextPrimary,
    testTag: String,
    onClick: () -> Unit
) {
    val contentTint = when {
        !enabled -> StudioTextMuted.copy(alpha = 0.32f)
        selected -> StudioTextPrimary
        else -> tint
    }
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) StudioAccentPurple else Color.Transparent)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = contentTint,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = contentTint,
            maxLines = 1
        )
    }
}
