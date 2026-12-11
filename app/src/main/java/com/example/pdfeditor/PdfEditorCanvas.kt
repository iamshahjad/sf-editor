package com.example.pdfeditor

import android.graphics.Bitmap
import android.graphics.BitmapFactory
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.StickyNote2
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.ui.theme.ExamPurple600
import com.example.ui.theme.ExamPurple700
import com.example.ui.theme.PureWhite
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private enum class ResizeCorner { TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT }

private sealed interface DragIntent {
    data object PanCanvas : DragIntent
    data object TapOrPan : DragIntent
    data class MoveElement(val id: String) : DragIntent
    data class ResizeElement(
        val id: String,
        val corner: ResizeCorner,
        val startBounds: NormalizedRect,
        val startElement: PdfAnnotationElement
    ) : DragIntent
    data object DrawFreehand : DragIntent
    data object DrawBox : DragIntent
}

/**
 * Unified zoomable & pannable PDF Editor Canvas (1.0x–5.0x pinch zoom, 2-finger pan,
 * double-tap 1.0x <-> 2.5x toggle, Move tool pan/select/drag/corner resize,
 * and in-place Edit Text dashed block outlines).
 */
@Composable
fun PdfEditorCanvas(
    pageBitmap: Bitmap,
    currentPage: Int,
    pageWidthPt: Float,
    pageHeightPt: Float,
    activeTool: EditorTool,
    activeColorArgb: Int,
    pageElements: List<PdfAnnotationElement>,
    detectedTextBlocks: List<DetectedPdfTextBlock>,
    selectedElementId: String?,
    zoomScale: Float,
    panOffset: Offset,
    onViewportTransformChange: (Float, Offset) -> Unit,
    onViewportGeometryChanged: (viewportSize: IntSize, pageWidthPx: Float, pageHeightPx: Float) -> Unit,
    onSelectElement: (String?) -> Unit,
    onBeginLiveMutation: () -> Unit,
    onUpdateElementLive: (String, (PdfAnnotationElement) -> PdfAnnotationElement) -> Unit,
    onAddElement: (PdfAnnotationElement) -> Unit,
    onDeleteElement: (String) -> Unit,
    onEditExistingElement: (PdfAnnotationElement) -> Unit,
    onTapAddText: (Pair<Float, Float>) -> Unit,
    onTapStickyNote: (Pair<Float, Float>) -> Unit,
    onTapDetectedTextBlock: (DetectedPdfTextBlock) -> Unit,
    onTapManualReplaceText: (Pair<Float, Float>) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    var viewportSize by remember { mutableStateOf(IntSize(1, 1)) }
    var activeFreehandPoints by remember { mutableStateOf<List<Pair<Float, Float>>>(emptyList()) }
    var activeDragStart by remember { mutableStateOf<Pair<Float, Float>?>(null) }
    var activeDragEnd by remember { mutableStateOf<Pair<Float, Float>?>(null) }

    // Fit PDF page cleanly inside viewport while preserving exact PDF aspect ratio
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

    val latestTool by rememberUpdatedState(activeTool)
    val latestColor by rememberUpdatedState(activeColorArgb)
    val latestElements by rememberUpdatedState(pageElements)
    val latestBlocks by rememberUpdatedState(detectedTextBlocks)
    val latestSelectedId by rememberUpdatedState(selectedElementId)
    val latestZoom by rememberUpdatedState(zoomScale)
    val latestPan by rememberUpdatedState(panOffset)
    val latestPageWPt by rememberUpdatedState(pageWidthPt)
    val latestPageHPt by rememberUpdatedState(pageHeightPt)

    fun clampPan(raw: Offset, scale: Float): Offset {
        val maxX = ((pageW * scale - viewportSize.width) / 2f).coerceAtLeast(0f) + pageW * 0.28f
        val maxY = ((pageH * scale - viewportSize.height) / 2f).coerceAtLeast(0f) + pageH * 0.28f
        return Offset(
            x = raw.x.coerceIn(-maxX, maxX),
            y = raw.y.coerceIn(-maxY, maxY)
        )
    }

    fun viewportToPageNorm(pos: Offset, scale: Float, pan: Offset): Pair<Float, Float> {
        val cx = viewportSize.width / 2f
        val cy = viewportSize.height / 2f
        val localX = (pos.x - cx - pan.x) / scale + pageW / 2f
        val localY = (pos.y - cy - pan.y) / scale + pageH / 2f
        return (localX / pageW) to (localY / pageH)
    }

    fun pageNormToViewport(nx: Float, ny: Float, scale: Float, pan: Offset): Offset {
        val cx = viewportSize.width / 2f
        val cy = viewportSize.height / 2f
        val vx = cx + (nx * pageW - pageW / 2f) * scale + pan.x
        val vy = cy + (ny * pageH - pageH / 2f) * scale + pan.y
        return Offset(vx, vy)
    }

    val editedBlockIds = remember(pageElements) {
        pageElements.mapNotNull { (it as? TextElement)?.originalBlockId }.toSet()
    }
    val selectedElement = remember(pageElements, selectedElementId) {
        pageElements.find { it.id == selectedElementId }
    }

    val cornerHitRadiusPx = with(density) { 28.dp.toPx() }
    val elementHitPadPx = with(density) { 10.dp.toPx() }

    Box(
        modifier = modifier
            .clipToBounds()
            .onSizeChanged { sz ->
                viewportSize = sz
                val aW = (sz.width - marginPx * 2f).coerceAtLeast(1f)
                val aH = (sz.height - marginPx * 2f).coerceAtLeast(1f)
                val fS = min(aW / bmpW, aH / bmpH)
                onViewportGeometryChanged(sz, (bmpW * fS).coerceAtLeast(1f), (bmpH * fS).coerceAtLeast(1f))
            }
            .testTag("pdf_editor_viewport")
            .pointerInput(currentPage, pageW, pageH, viewportSize) {
                var lastTapTimeMs = 0L
                var lastTapPos = Offset.Zero
                val touchSlop = viewConfiguration.touchSlop

                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val downPos = down.position
                    val downNorm = viewportToPageNorm(downPos, latestZoom, latestPan)
                    var isMultiTouch = false
                    var hasDragged = false
                    var undoSnapshotTaken = false

                    val toolAtDown = latestTool
                    val intent: DragIntent = when (toolAtDown) {
                        EditorTool.SELECT -> {
                            val sel = latestElements.find { it.id == latestSelectedId }
                            val hitCorner = if (sel != null && isResizableElement(sel)) {
                                val b = sel.normalizedBounds(latestPageWPt, latestPageHPt)
                                findHitCorner(
                                    tapPos = downPos,
                                    bounds = b,
                                    toViewport = { x, y -> pageNormToViewport(x, y, latestZoom, latestPan) },
                                    radiusPx = cornerHitRadiusPx
                                )?.let { c -> DragIntent.ResizeElement(sel.id, c, b, sel) }
                            } else null

                            if (hitCorner != null) {
                                hitCorner
                            } else {
                                val padNormX = elementHitPadPx / (latestZoom * pageW)
                                val padNormY = elementHitPadPx / (latestZoom * pageH)
                                val hitEl = latestElements.asReversed().firstOrNull { el ->
                                    el.normalizedBounds(latestPageWPt, latestPageHPt)
                                        .contains(downNorm.first, downNorm.second, padNormX, padNormY)
                                }
                                if (hitEl != null) {
                                    onSelectElement(hitEl.id)
                                    DragIntent.MoveElement(hitEl.id)
                                } else {
                                    DragIntent.PanCanvas
                                }
                            }
                        }
                        EditorTool.FREEHAND -> {
                            val clamped = downNorm.first.coerceIn(0f, 1f) to downNorm.second.coerceIn(0f, 1f)
                            activeFreehandPoints = listOf(clamped)
                            DragIntent.DrawFreehand
                        }
                        EditorTool.HIGHLIGHT, EditorTool.UNDERLINE, EditorTool.STRIKETHROUGH,
                        EditorTool.SHAPE_RECT, EditorTool.SHAPE_CIRCLE, EditorTool.SHAPE_ARROW -> {
                            val clamped = downNorm.first.coerceIn(0f, 1f) to downNorm.second.coerceIn(0f, 1f)
                            activeDragStart = clamped
                            activeDragEnd = clamped
                            DragIntent.DrawBox
                        }
                        else -> DragIntent.TapOrPan
                    }

                    while (true) {
                        val event = awaitPointerEvent()
                        val pressedChanges = event.changes.filter { it.pressed }

                        if (pressedChanges.size >= 2) {
                            // Always allow 2-finger pinch-to-zoom & 2-finger pan under ANY tool
                            if (!isMultiTouch) {
                                isMultiTouch = true
                                activeFreehandPoints = emptyList()
                                activeDragStart = null
                                activeDragEnd = null
                            }
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            val centroid = event.calculateCentroid(useCurrent = false)
                            if (zoomChange != 1f || panChange != Offset.Zero) {
                                val oldScale = latestZoom
                                val newScale = (oldScale * zoomChange).coerceIn(1.0f, 5.0f)
                                val scaleRatio = newScale / oldScale
                                val focal = centroid - Offset(viewportSize.width / 2f, viewportSize.height / 2f)
                                val nextPan = clampPan(
                                    (latestPan - focal) * scaleRatio + focal + panChange,
                                    newScale
                                )
                                onViewportTransformChange(newScale, nextPan)
                            }
                            event.changes.forEach { it.consume() }
                        } else if (pressedChanges.size == 1 && !isMultiTouch) {
                            val change = pressedChanges.first()
                            val delta = change.positionChange()
                            if (!hasDragged && (change.position - downPos).getDistance() > touchSlop) {
                                hasDragged = true
                            }

                            when (intent) {
                                DragIntent.PanCanvas, DragIntent.TapOrPan -> {
                                    if (hasDragged && delta != Offset.Zero) {
                                        change.consume()
                                        onViewportTransformChange(latestZoom, clampPan(latestPan + delta, latestZoom))
                                    }
                                }
                                is DragIntent.MoveElement -> {
                                    if (hasDragged && delta != Offset.Zero) {
                                        if (!undoSnapshotTaken) {
                                            onBeginLiveMutation()
                                            undoSnapshotTaken = true
                                        }
                                        change.consume()
                                        val dnx = delta.x / (latestZoom * pageW)
                                        val dny = delta.y / (latestZoom * pageH)
                                        onUpdateElementLive(intent.id) { el -> el.translateBy(dnx, dny) }
                                    }
                                }
                                is DragIntent.ResizeElement -> {
                                    if (hasDragged) {
                                        if (!undoSnapshotTaken) {
                                            onBeginLiveMutation()
                                            undoSnapshotTaken = true
                                        }
                                        change.consume()
                                        val currNorm = viewportToPageNorm(change.position, latestZoom, latestPan)
                                        val resized = resizeElementProportionally(
                                            startElement = intent.startElement,
                                            startBounds = intent.startBounds,
                                            corner = intent.corner,
                                            pointerNorm = currNorm
                                        )
                                        onUpdateElementLive(intent.id) { resized }
                                    }
                                }
                                DragIntent.DrawFreehand -> {
                                    change.consume()
                                    val pt = viewportToPageNorm(change.position, latestZoom, latestPan)
                                    val clamped = pt.first.coerceIn(0f, 1f) to pt.second.coerceIn(0f, 1f)
                                    activeFreehandPoints = activeFreehandPoints + clamped
                                }
                                DragIntent.DrawBox -> {
                                    change.consume()
                                    val pt = viewportToPageNorm(change.position, latestZoom, latestPan)
                                    activeDragEnd = pt.first.coerceIn(0f, 1f) to pt.second.coerceIn(0f, 1f)
                                }
                            }
                        }

                        if (pressedChanges.isEmpty()) {
                            break
                        }
                    }

                    // Pointer release finalization
                    if (!isMultiTouch) {
                        when (intent) {
                            DragIntent.DrawFreehand -> {
                                if (activeFreehandPoints.size > 1) {
                                    onAddElement(
                                        FreehandElement(
                                            pageIndex = currentPage,
                                            points = activeFreehandPoints,
                                            colorArgb = latestColor
                                        )
                                    )
                                }
                                activeFreehandPoints = emptyList()
                            }
                            DragIntent.DrawBox -> {
                                val s = activeDragStart
                                val e = activeDragEnd
                                if (s != null && e != null && hasDragged) {
                                    when (toolAtDown) {
                                        EditorTool.HIGHLIGHT, EditorTool.UNDERLINE, EditorTool.STRIKETHROUGH -> {
                                            val style = when (toolAtDown) {
                                                EditorTool.HIGHLIGHT -> MarkupStyle.HIGHLIGHT
                                                EditorTool.UNDERLINE -> MarkupStyle.UNDERLINE
                                                else -> MarkupStyle.STRIKETHROUGH
                                            }
                                            val color = if (style == MarkupStyle.HIGHLIGHT) 0xFFFACC15.toInt() else latestColor
                                            val w = abs(e.first - s.first).coerceAtLeast(0.05f)
                                            val h = abs(e.second - s.second).coerceAtLeast(0.02f)
                                            onAddElement(
                                                MarkupElement(
                                                    pageIndex = currentPage,
                                                    xNorm = min(s.first, e.first),
                                                    yNorm = min(s.second, e.second),
                                                    widthNorm = w,
                                                    heightNorm = h,
                                                    style = style,
                                                    colorArgb = color
                                                )
                                            )
                                        }
                                        EditorTool.SHAPE_RECT, EditorTool.SHAPE_CIRCLE, EditorTool.SHAPE_ARROW -> {
                                            val kind = when (toolAtDown) {
                                                EditorTool.SHAPE_RECT -> ShapeKind.RECTANGLE
                                                EditorTool.SHAPE_CIRCLE -> ShapeKind.CIRCLE
                                                else -> ShapeKind.ARROW
                                            }
                                            onAddElement(
                                                ShapeElement(
                                                    pageIndex = currentPage,
                                                    kind = kind,
                                                    startX = s.first,
                                                    startY = s.second,
                                                    endX = e.first,
                                                    endY = e.second,
                                                    colorArgb = latestColor
                                                )
                                            )
                                        }
                                        else -> Unit
                                    }
                                }
                                activeDragStart = null
                                activeDragEnd = null
                            }
                            else -> Unit
                        }

                        if (!hasDragged) {
                            val now = System.currentTimeMillis()
                            val isDoubleTap = (now - lastTapTimeMs) < 300L &&
                                (downPos - lastTapPos).getDistance() < 72f

                            if (isDoubleTap) {
                                lastTapTimeMs = 0L
                                val targetScale = if (latestZoom > 1.35f) 1.0f else 2.5f
                                val nextPan = if (targetScale <= 1.05f) {
                                    Offset.Zero
                                } else {
                                    val focal = downPos - Offset(viewportSize.width / 2f, viewportSize.height / 2f)
                                    val ratio = targetScale / latestZoom
                                    clampPan((latestPan - focal) * ratio + focal, targetScale)
                                }
                                onViewportTransformChange(targetScale, nextPan)
                            } else {
                                lastTapTimeMs = now
                                lastTapPos = downPos

                                val nx = downNorm.first.coerceIn(0.01f, 0.96f)
                                val ny = downNorm.second.coerceIn(0.01f, 0.96f)
                                when (toolAtDown) {
                                    EditorTool.SELECT -> {
                                        if (intent is DragIntent.PanCanvas) {
                                            onSelectElement(null)
                                        }
                                    }
                                    EditorTool.ADD_TEXT -> onTapAddText(nx to ny)
                                    EditorTool.STICKY_NOTE -> onTapStickyNote(nx to ny)
                                    EditorTool.REPLACE_TEXT -> {
                                        // 1. Check if tapping an already-placed TextElement to re-edit it
                                        val padX = elementHitPadPx / (latestZoom * pageW)
                                        val padY = elementHitPadPx / (latestZoom * pageH)
                                        val existingText = latestElements.asReversed()
                                            .filterIsInstance<TextElement>()
                                            .firstOrNull {
                                                it.normalizedBounds(latestPageWPt, latestPageHPt)
                                                    .contains(downNorm.first, downNorm.second, padX, padY)
                                            }
                                        if (existingText != null) {
                                            onEditExistingElement(existingText)
                                        } else {
                                            // 2. Check detected PDF / OCR text blocks
                                            val hitBlock = latestBlocks.firstOrNull { b ->
                                                downNorm.first >= (b.leftNorm - 0.012f) &&
                                                    downNorm.first <= (b.rightNorm + 0.012f) &&
                                                    downNorm.second >= (b.topNorm - 0.010f) &&
                                                    downNorm.second <= (b.bottomNorm + 0.010f)
                                            }
                                            if (hitBlock != null) {
                                                onTapDetectedTextBlock(hitBlock)
                                            } else {
                                                onTapManualReplaceText(nx to ny)
                                            }
                                        }
                                    }
                                    else -> Unit
                                }
                            }
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        // Unified Coordinate-Transformed PDF Page + All Annotation Layers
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
            // 1. Underlying PDF Page Bitmap
            Image(
                bitmap = pageBitmap.asImageBitmap(),
                contentDescription = "Editable PDF page",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.FillBounds
            )

            // 2. Vector Annotations + Edit Text Dashed Outlines + Live Drawing Preview
            Canvas(modifier = Modifier.fillMaxSize()) {
                // Subtle dashed purple outlines over detected PDF text blocks when Edit Text is active
                if (activeTool == EditorTool.REPLACE_TEXT && detectedTextBlocks.isNotEmpty()) {
                    val dashStroke = Stroke(
                        width = (1.3f / zoomScale).coerceAtLeast(0.4f),
                        pathEffect = PathEffect.dashPathEffect(
                            floatArrayOf(6f / zoomScale, 4f / zoomScale)
                        )
                    )
                    detectedTextBlocks.forEach { block ->
                        if (block.id !in editedBlockIds) {
                            val left = block.leftNorm * size.width
                            val top = block.topNorm * size.height
                            val w = block.widthNorm * size.width
                            val h = block.heightNorm * size.height
                            drawRect(
                                color = ExamPurple600.copy(alpha = 0.07f),
                                topLeft = Offset(left, top),
                                size = Size(w, h)
                            )
                            drawRect(
                                color = ExamPurple600.copy(alpha = 0.55f),
                                topLeft = Offset(left, top),
                                size = Size(w, h),
                                style = dashStroke
                            )
                        }
                    }
                }

                // Placed vector elements (Markups, Freehand, Shapes)
                pageElements.forEach { el ->
                    when (el) {
                        is MarkupElement -> {
                            val x = el.xNorm * size.width
                            val y = el.yNorm * size.height
                            val w = el.widthNorm * size.width
                            val h = el.heightNorm * size.height
                            when (el.style) {
                                MarkupStyle.HIGHLIGHT -> drawRect(
                                    color = Color(el.colorArgb).copy(alpha = 0.36f),
                                    topLeft = Offset(x, y),
                                    size = Size(w, h)
                                )
                                MarkupStyle.UNDERLINE -> drawLine(
                                    color = Color(el.colorArgb),
                                    start = Offset(x, y + h),
                                    end = Offset(x + w, y + h),
                                    strokeWidth = 3f
                                )
                                MarkupStyle.STRIKETHROUGH -> drawLine(
                                    color = Color(el.colorArgb),
                                    start = Offset(x, y + h / 2f),
                                    end = Offset(x + w, y + h / 2f),
                                    strokeWidth = 3f
                                )
                            }
                        }
                        is FreehandElement -> {
                            if (el.points.size > 1) {
                                val p = Path().apply {
                                    moveTo(el.points.first().first * size.width, el.points.first().second * size.height)
                                    for (i in 1 until el.points.size) {
                                        lineTo(el.points[i].first * size.width, el.points[i].second * size.height)
                                    }
                                }
                                drawPath(
                                    p,
                                    Color(el.colorArgb),
                                    style = Stroke(width = el.strokeWidthPt * 1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                                )
                            }
                        }
                        is ShapeElement -> {
                            drawLiveShape(
                                kind = el.kind,
                                start = Offset(el.startX * size.width, el.startY * size.height),
                                end = Offset(el.endX * size.width, el.endY * size.height),
                                color = Color(el.colorArgb)
                            )
                        }
                        else -> Unit
                    }
                }

                // Active in-progress freehand stroke / drag shape preview
                if (activeFreehandPoints.size > 1) {
                    val p = Path().apply {
                        moveTo(activeFreehandPoints.first().first * size.width, activeFreehandPoints.first().second * size.height)
                        for (i in 1 until activeFreehandPoints.size) {
                            lineTo(activeFreehandPoints[i].first * size.width, activeFreehandPoints[i].second * size.height)
                        }
                    }
                    drawPath(p, Color(activeColorArgb), style = Stroke(width = 4.5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
                val ds = activeDragStart
                val de = activeDragEnd
                if (ds != null && de != null) {
                    val startPx = Offset(ds.first * size.width, ds.second * size.height)
                    val endPx = Offset(de.first * size.width, de.second * size.height)
                    when (activeTool) {
                        EditorTool.SHAPE_RECT -> drawLiveShape(ShapeKind.RECTANGLE, startPx, endPx, Color(activeColorArgb))
                        EditorTool.SHAPE_CIRCLE -> drawLiveShape(ShapeKind.CIRCLE, startPx, endPx, Color(activeColorArgb))
                        EditorTool.SHAPE_ARROW -> drawLiveShape(ShapeKind.ARROW, startPx, endPx, Color(activeColorArgb))
                        else -> drawRect(
                            color = Color(0x55FACC15),
                            topLeft = Offset(min(startPx.x, endPx.x), min(startPx.y, endPx.y)),
                            size = Size(abs(endPx.x - startPx.x), abs(endPx.y - startPx.y))
                        )
                    }
                }
            }

            // 3. Placed Text, In-Place Edited Text Patches, Images, Signatures & Sticky Notes
            val ptToPagePx = pageW / pageWidthPt.coerceAtLeast(100f)
            pageElements.forEach { el ->
                when (el) {
                    is TextElement -> {
                        val xPx = (el.xNorm * pageW).roundToInt()
                        val yPx = (el.yNorm * pageH).roundToInt()
                        val fontSp = with(density) { (el.fontSizePt * ptToPagePx).toSp() }
                        val patchWDp = with(density) { (el.coverWidthNorm * pageW).toDp() }
                        val patchHDp = with(density) { (el.coverHeightNorm * pageH).toDp() }
                        Box(
                            modifier = Modifier
                                .offset { IntOffset(xPx, yPx) }
                                .rotate(el.rotationDeg)
                                .then(
                                    if (el.coverBackgroundWhite) {
                                        Modifier
                                            .size(
                                                width = patchWDp.coerceAtLeast(24.dp),
                                                height = patchHDp.coerceAtLeast(14.dp)
                                            )
                                            .background(Color(el.backgroundPatchColorArgb))
                                    } else {
                                        Modifier
                                    }
                                )
                        ) {
                            Text(
                                text = el.text,
                                color = Color(el.colorArgb),
                                fontSize = fontSp,
                                lineHeight = fontSp * 1.22f,
                                fontFamily = el.fontFamily.toComposeFontFamily(),
                                fontWeight = if (el.isBold) FontWeight.Bold else FontWeight.Normal,
                                fontStyle = if (el.isItalic) FontStyle.Italic else FontStyle.Normal,
                                softWrap = !el.coverBackgroundWhite || el.text.contains('\n')
                            )
                        }
                    }
                    is ImageElement -> {
                        val imgBmp = remember(el.imagePath) { BitmapFactory.decodeFile(el.imagePath) }
                        if (imgBmp != null) {
                            val xPx = (el.xNorm * pageW).roundToInt()
                            val yPx = (el.yNorm * pageH).roundToInt()
                            val wDp = with(density) { (el.widthNorm * pageW).toDp() }
                            val hDp = with(density) { (el.heightNorm * pageH).toDp() }
                            Box(
                                modifier = Modifier
                                    .offset { IntOffset(xPx, yPx) }
                                    .size(wDp.coerceAtLeast(24.dp), hDp.coerceAtLeast(16.dp))
                                    .rotate(el.rotationDeg)
                            ) {
                                Image(
                                    bitmap = imgBmp.asImageBitmap(),
                                    contentDescription = if (el.isSignature) "Signature" else "Embedded image",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.FillBounds
                                )
                            }
                        }
                    }
                    is StickyNoteElement -> {
                        val xPx = (el.xNorm * pageW).roundToInt()
                        val yPx = (el.yNorm * pageH).roundToInt()
                        val wDp = with(density) { (0.24f * pageW).toDp() }
                        Surface(
                            modifier = Modifier
                                .offset { IntOffset(xPx, yPx) }
                                .size(width = wDp.coerceAtLeast(72.dp), height = (wDp * 0.34f).coerceAtLeast(28.dp)),
                            shape = RoundedCornerShape(6.dp),
                            color = Color(0xFFFEF3C7),
                            border = BorderStroke(1.dp, Color(0xFFD97706))
                        ) {
                            Row(
                                modifier = Modifier.padding(4.dp),
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    Icons.Filled.StickyNote2,
                                    contentDescription = "Note",
                                    tint = Color(0xFFD97706),
                                    modifier = Modifier.size(11.dp)
                                )
                                Text(
                                    text = el.comment,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF0F172A),
                                    maxLines = 2
                                )
                            }
                        }
                    }
                    else -> Unit
                }
            }
        }

        // 4. Viewport-Space Selection Border, Corner Resize Handles & Floating Edit/Delete Action Chip
        if (selectedElement != null && viewportSize.width > 1 && viewportSize.height > 1) {
            val bounds = selectedElement.normalizedBounds(pageWidthPt, pageHeightPt)
            val topLeftV = pageNormToViewport(bounds.left, bounds.top, zoomScale, panOffset)
            val bottomRightV = pageNormToViewport(bounds.right, bounds.bottom, zoomScale, panOffset)
            val resizable = isResizableElement(selectedElement)

            Canvas(modifier = Modifier.fillMaxSize()) {
                val rectW = (bottomRightV.x - topLeftV.x).coerceAtLeast(16f)
                val rectH = (bottomRightV.y - topLeftV.y).coerceAtLeast(16f)
                // Crisp purple selection outline
                drawRect(
                    color = ExamPurple600,
                    topLeft = topLeftV,
                    size = Size(rectW, rectH),
                    style = Stroke(width = 2.dp.toPx())
                )
                if (resizable) {
                    val handleRadius = 6.5.dp.toPx()
                    val corners = listOf(
                        topLeftV,
                        Offset(bottomRightV.x, topLeftV.y),
                        Offset(topLeftV.x, bottomRightV.y),
                        bottomRightV
                    )
                    corners.forEach { pt ->
                        drawCircle(color = PureWhite, radius = handleRadius, center = pt)
                        drawCircle(
                            color = ExamPurple700,
                            radius = handleRadius,
                            center = pt,
                            style = Stroke(width = 2.dp.toPx())
                        )
                    }
                }
            }

            // Floating Edit / Delete Action Chip anchored cleanly above (or below) the selected object
            val canEdit = selectedElement is TextElement || selectedElement is StickyNoteElement
            val chipEstW = with(density) { (if (canEdit) 136.dp else 78.dp).toPx() }
            val chipEstH = with(density) { 36.dp.toPx() }
            val centerX = (topLeftV.x + bottomRightV.x) / 2f
            val chipX = (centerX - chipEstW / 2f)
                .coerceIn(8f, (viewportSize.width - chipEstW - 8f).coerceAtLeast(8f))
            val aboveY = topLeftV.y - chipEstH - with(density) { 10.dp.toPx() }
            val chipY = if (aboveY >= 8f) {
                aboveY
            } else {
                (bottomRightV.y + with(density) { 10.dp.toPx() })
                    .coerceAtMost((viewportSize.height - chipEstH - 8f).coerceAtLeast(8f))
            }

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = ExamPurple700,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset { IntOffset(chipX.roundToInt(), chipY.roundToInt()) }
                    .testTag("editor_selection_action_chip")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (canEdit) {
                        Surface(
                            onClick = { onEditExistingElement(selectedElement) },
                            color = Color.Transparent,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.testTag("editor_selection_edit_btn")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Edit,
                                    contentDescription = "Edit selected element",
                                    tint = PureWhite,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "Edit",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = PureWhite,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                    Surface(
                        onClick = { onDeleteElement(selectedElement.id) },
                        color = Color.Transparent,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.testTag("editor_selection_delete_btn")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Delete,
                                contentDescription = "Delete selected element",
                                tint = Color(0xFFFCA5A5),
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "Delete",
                                style = MaterialTheme.typography.labelMedium,
                                color = PureWhite,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }

        // 5. Subtle Zoom Indicator Pill (tap to reset to 1.0x when zoomed or panned)
        if (zoomScale > 1.04f || abs(panOffset.x) > 12f || abs(panOffset.y) > 12f) {
            Surface(
                onClick = { onViewportTransformChange(1.0f, Offset.Zero) },
                shape = RoundedCornerShape(16.dp),
                color = Color(0xCC110E2E),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
                    .testTag("editor_zoom_reset_pill")
            ) {
                Text(
                    text = String.format(Locale.US, "%.1fx • Reset", zoomScale),
                    style = MaterialTheme.typography.labelSmall,
                    color = PureWhite,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
    }
}

private fun isResizableElement(el: PdfAnnotationElement): Boolean = when (el) {
    is TextElement, is ImageElement, is ShapeElement, is MarkupElement -> true
    else -> false
}

private fun findHitCorner(
    tapPos: Offset,
    bounds: NormalizedRect,
    toViewport: (Float, Float) -> Offset,
    radiusPx: Float
): ResizeCorner? {
    val corners = listOf(
        ResizeCorner.TOP_LEFT to toViewport(bounds.left, bounds.top),
        ResizeCorner.TOP_RIGHT to toViewport(bounds.right, bounds.top),
        ResizeCorner.BOTTOM_LEFT to toViewport(bounds.left, bounds.bottom),
        ResizeCorner.BOTTOM_RIGHT to toViewport(bounds.right, bounds.bottom)
    )
    return corners
        .map { (c, pt) -> c to (tapPos - pt).getDistance() }
        .filter { it.second <= radiusPx }
        .minByOrNull { it.second }
        ?.first
}

private fun resizeElementProportionally(
    startElement: PdfAnnotationElement,
    startBounds: NormalizedRect,
    corner: ResizeCorner,
    pointerNorm: Pair<Float, Float>
): PdfAnnotationElement {
    val (anchorX, anchorY) = when (corner) {
        ResizeCorner.TOP_LEFT -> startBounds.right to startBounds.bottom
        ResizeCorner.TOP_RIGHT -> startBounds.left to startBounds.bottom
        ResizeCorner.BOTTOM_LEFT -> startBounds.right to startBounds.top
        ResizeCorner.BOTTOM_RIGHT -> startBounds.left to startBounds.top
    }
    val sx = abs(pointerNorm.first - anchorX) / startBounds.width.coerceAtLeast(0.02f)
    val sy = abs(pointerNorm.second - anchorY) / startBounds.height.coerceAtLeast(0.02f)
    val factor = ((sx + sy) * 0.5f).coerceIn(0.25f, 4.0f)

    return when (startElement) {
        is ImageElement -> {
            val aspect = startElement.heightNorm / startElement.widthNorm.coerceAtLeast(0.01f)
            val newW = (startElement.widthNorm * factor).coerceIn(0.06f, 0.94f)
            val newH = (newW * aspect).coerceIn(0.04f, 0.88f)
            val finalW = (newH / aspect.coerceAtLeast(0.05f)).coerceIn(0.06f, 0.94f)
            val newX = when (corner) {
                ResizeCorner.TOP_LEFT, ResizeCorner.BOTTOM_LEFT -> (anchorX - finalW).coerceIn(0f, 1f - finalW)
                else -> anchorX.coerceIn(0f, 1f - finalW)
            }
            val newY = when (corner) {
                ResizeCorner.TOP_LEFT, ResizeCorner.TOP_RIGHT -> (anchorY - newH).coerceIn(0f, 1f - newH)
                else -> anchorY.coerceIn(0f, 1f - newH)
            }
            startElement.copy(
                xNorm = newX,
                yNorm = newY,
                widthNorm = finalW,
                heightNorm = newH
            )
        }
        is TextElement -> {
            val newFont = (startElement.fontSizePt * factor).coerceIn(6f, 72f)
            val actualRatio = newFont / startElement.fontSizePt.coerceAtLeast(1f)
            val newCoverW = (startElement.coverWidthNorm * actualRatio).coerceIn(0.04f, 0.96f)
            val newCoverH = (startElement.coverHeightNorm * actualRatio).coerceIn(0.02f, 0.65f)
            val newBoxW = startBounds.width * actualRatio
            val newBoxH = startBounds.height * actualRatio
            val newX = when (corner) {
                ResizeCorner.TOP_LEFT, ResizeCorner.BOTTOM_LEFT -> (anchorX - newBoxW).coerceIn(0f, 0.94f)
                else -> startElement.xNorm
            }
            val newY = when (corner) {
                ResizeCorner.TOP_LEFT, ResizeCorner.TOP_RIGHT -> (anchorY - newBoxH).coerceIn(0f, 0.95f)
                else -> startElement.yNorm
            }
            startElement.copy(
                xNorm = newX,
                yNorm = newY,
                fontSizePt = newFont,
                coverWidthNorm = newCoverW,
                coverHeightNorm = newCoverH
            )
        }
        is MarkupElement -> {
            val newW = (startElement.widthNorm * factor).coerceIn(0.04f, 0.96f)
            val newH = (startElement.heightNorm * factor).coerceIn(0.015f, 0.6f)
            val newX = when (corner) {
                ResizeCorner.TOP_LEFT, ResizeCorner.BOTTOM_LEFT -> (anchorX - newW).coerceIn(0f, 1f - newW)
                else -> anchorX.coerceIn(0f, 1f - newW)
            }
            val newY = when (corner) {
                ResizeCorner.TOP_LEFT, ResizeCorner.TOP_RIGHT -> (anchorY - newH).coerceIn(0f, 1f - newH)
                else -> anchorY.coerceIn(0f, 1f - newH)
            }
            startElement.copy(xNorm = newX, yNorm = newY, widthNorm = newW, heightNorm = newH)
        }
        is ShapeElement -> {
            val nsx = (anchorX + (startElement.startX - anchorX) * factor).coerceIn(0.01f, 0.99f)
            val nsy = (anchorY + (startElement.startY - anchorY) * factor).coerceIn(0.01f, 0.99f)
            val nex = (anchorX + (startElement.endX - anchorX) * factor).coerceIn(0.01f, 0.99f)
            val ney = (anchorY + (startElement.endY - anchorY) * factor).coerceIn(0.01f, 0.99f)
            startElement.copy(startX = nsx, startY = nsy, endX = nex, endY = ney)
        }
        else -> startElement
    }
}

private fun DrawScope.drawLiveShape(
    kind: ShapeKind,
    start: Offset,
    end: Offset,
    color: Color
) {
    val stroke = Stroke(width = 3.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val left = min(start.x, end.x)
    val top = min(start.y, end.y)
    val w = abs(end.x - start.x)
    val h = abs(end.y - start.y)

    when (kind) {
        ShapeKind.RECTANGLE -> drawRect(color, topLeft = Offset(left, top), size = Size(w, h), style = stroke)
        ShapeKind.CIRCLE -> drawOval(color, topLeft = Offset(left, top), size = Size(w, h), style = stroke)
        ShapeKind.ARROW -> {
            drawLine(color, start, end, strokeWidth = 3.5f, cap = StrokeCap.Round)
            val angle = atan2((end.y - start.y).toDouble(), (end.x - start.x).toDouble())
            val headLen = 22.0
            val p1 = Offset(
                (end.x - headLen * cos(angle - PI / 6.0)).toFloat(),
                (end.y - headLen * sin(angle - PI / 6.0)).toFloat()
            )
            val p2 = Offset(
                (end.x - headLen * cos(angle + PI / 6.0)).toFloat(),
                (end.y - headLen * sin(angle + PI / 6.0)).toFloat()
            )
            drawLine(color, end, p1, strokeWidth = 3.5f, cap = StrokeCap.Round)
            drawLine(color, end, p2, strokeWidth = 3.5f, cap = StrokeCap.Round)
        }
    }
}
