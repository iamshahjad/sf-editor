package com.example.pdfreader

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Active text selection range on a specific PDF page (indices into [PdfPageTextLayer.words]).
 */
data class PageTextSelection(
    val pageIndex: Int,
    val startWordIdx: Int,
    val endWordIdx: Int
)

private val SearchHighlightFill = Color(0x73FACC15)       // rgba(250, 204, 21, 0.45)
private val ActiveSearchHighlightFill = Color(0x8CFACC15) // Slightly richer yellow for focused match
private val ActiveSearchBorderColor = Color(0xFF7C3AED)   // Vivid purple outline for focused match
private val TextSelectionFill = Color(0x4D7C3AED)         // Translucent lavender-purple text selection
private val TextSelectionHandleColor = Color(0xFF7C3AED)
private val FloatingCopyPillBg = Color(0xFF1F1638)

/**
 * Zoom-synced interactive overlay drawn directly over a single rendered PDF page.
 * Renders:
 *  1. Semi-transparent yellow search highlights for all matches on this page (+ purple border on active match).
 *  2. Invisible long-press + drag word/sentence text selection layer with draggable start/end handles.
 *  3. Compact floating "Copy" action button above the active text selection.
 */
@Composable
internal fun PdfPageInteractiveOverlay(
    pageIndex: Int,
    pageTextLayer: PdfPageTextLayer?,
    pageOccurrences: List<PdfSearchOccurrence>,
    activeOccurrenceIndex: Int,
    activeSelection: PageTextSelection?,
    onUpdateSelection: (PageTextSelection?) -> Unit,
    onDraggingSelectionChanged: (Boolean) -> Unit,
    onCopySelectedText: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current

    var pageSizePx by remember { mutableStateOf(IntSize.Zero) }
    var isDraggingLocal by remember { mutableStateOf(false) }

    val currentLayer by rememberUpdatedState(pageTextLayer)
    val currentSelection by rememberUpdatedState(activeSelection)
    val currentOnUpdateSelection by rememberUpdatedState(onUpdateSelection)
    val currentOnDraggingChanged by rememberUpdatedState(onDraggingSelectionChanged)

    val pageSelection = activeSelection?.takeIf { it.pageIndex == pageIndex }
    val words = pageTextLayer?.words.orEmpty()

    val selectionBounds = remember(pageSelection, words) {
        if (pageSelection == null || words.isEmpty()) {
            null
        } else {
            val minIdx = min(pageSelection.startWordIdx, pageSelection.endWordIdx).coerceIn(0, words.lastIndex)
            val maxIdx = max(pageSelection.startWordIdx, pageSelection.endWordIdx).coerceIn(0, words.lastIndex)
            Triple(minIdx, maxIdx, PdfTextLayerEngine.mergeSelectionRects(words, minIdx, maxIdx))
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { pageSizePx = it }
            .pointerInput(pageIndex) {
                var dragPoint = Offset.Zero
                detectDragGesturesAfterLongPress(
                    onDragStart = { startOffset ->
                        val layerWords = currentLayer?.words.orEmpty()
                        val w = pageSizePx.width
                        val h = pageSizePx.height
                        if (layerWords.isNotEmpty() && w > 0 && h > 0) {
                            val nx = (startOffset.x / w).coerceIn(0f, 1f)
                            val ny = (startOffset.y / h).coerceIn(0f, 1f)
                            val hitIdx = PdfTextLayerEngine.hitTestWordIndex(
                                words = layerWords,
                                nx = nx,
                                ny = ny,
                                strictTolerance = true
                            )
                            if (hitIdx >= 0) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                dragPoint = startOffset
                                isDraggingLocal = true
                                currentOnDraggingChanged(true)
                                currentOnUpdateSelection(
                                    PageTextSelection(
                                        pageIndex = pageIndex,
                                        startWordIdx = hitIdx,
                                        endWordIdx = hitIdx
                                    )
                                )
                            }
                        }
                    },
                    onDrag = { change, dragAmount ->
                        val sel = currentSelection
                        val layerWords = currentLayer?.words.orEmpty()
                        val w = pageSizePx.width
                        val h = pageSizePx.height
                        if (sel != null && sel.pageIndex == pageIndex && layerWords.isNotEmpty() && w > 0 && h > 0) {
                            change.consume()
                            dragPoint += dragAmount
                            val nx = (dragPoint.x / w).coerceIn(0f, 1f)
                            val ny = (dragPoint.y / h).coerceIn(0f, 1f)
                            val hitIdx = PdfTextLayerEngine.hitTestWordIndex(
                                words = layerWords,
                                nx = nx,
                                ny = ny,
                                strictTolerance = false
                            )
                            if (hitIdx >= 0 && hitIdx != sel.endWordIdx) {
                                currentOnUpdateSelection(sel.copy(endWordIdx = hitIdx))
                            }
                        }
                    },
                    onDragEnd = {
                        isDraggingLocal = false
                        currentOnDraggingChanged(false)
                    },
                    onDragCancel = {
                        isDraggingLocal = false
                        currentOnDraggingChanged(false)
                    }
                )
            }
    ) {
        // 1. Search highlight boxes + active text selection highlight layer
        if (pageOccurrences.isNotEmpty() || selectionBounds != null) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val padX = 1.5.dp.toPx()
                val padY = 1.dp.toPx()
                val corner = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx())
                val activeStrokeWidth = 2.dp.toPx()

                // Draw search highlights
                for (occ in pageOccurrences) {
                    val isActive = occ.occurrenceIndex == activeOccurrenceIndex
                    val fillColor = if (isActive) ActiveSearchHighlightFill else SearchHighlightFill
                    for (r in occ.rects) {
                        val left = (r.left * size.width - padX).coerceIn(0f, size.width)
                        val top = (r.top * size.height - padY).coerceIn(0f, size.height)
                        val right = (r.right * size.width + padX).coerceIn(left, size.width)
                        val bottom = (r.bottom * size.height + padY).coerceIn(top, size.height)
                        val rectSize = Size((right - left).coerceAtLeast(2f), (bottom - top).coerceAtLeast(2f))

                        drawRoundRect(
                            color = fillColor,
                            topLeft = Offset(left, top),
                            size = rectSize,
                            cornerRadius = corner
                        )
                        if (isActive) {
                            drawRoundRect(
                                color = ActiveSearchBorderColor,
                                topLeft = Offset(left, top),
                                size = rectSize,
                                cornerRadius = corner,
                                style = Stroke(width = activeStrokeWidth)
                            )
                        }
                    }
                }

                // Draw active text selection highlight + vertical anchor bars
                if (selectionBounds != null) {
                    val (minIdx, maxIdx, mergedRects) = selectionBounds
                    for (r in mergedRects) {
                        val left = (r.left * size.width - padX).coerceIn(0f, size.width)
                        val top = (r.top * size.height - padY).coerceIn(0f, size.height)
                        val right = (r.right * size.width + padX).coerceIn(left, size.width)
                        val bottom = (r.bottom * size.height + padY).coerceIn(top, size.height)
                        drawRoundRect(
                            color = TextSelectionFill,
                            topLeft = Offset(left, top),
                            size = Size((right - left).coerceAtLeast(2f), (bottom - top).coerceAtLeast(2f)),
                            cornerRadius = corner
                        )
                    }

                    val startRect = words[minIdx].rect
                    val endRect = words[maxIdx].rect
                    val stemWidth = 2.dp.toPx()
                    drawLine(
                        color = TextSelectionHandleColor,
                        start = Offset(startRect.left * size.width, startRect.top * size.height),
                        end = Offset(startRect.left * size.width, startRect.bottom * size.height),
                        strokeWidth = stemWidth
                    )
                    drawLine(
                        color = TextSelectionHandleColor,
                        start = Offset(endRect.right * size.width, endRect.top * size.height),
                        end = Offset(endRect.right * size.width, endRect.bottom * size.height),
                        strokeWidth = stemWidth
                    )
                }
            }
        }

        // 2. Draggable Start & End selection handles + compact floating "Copy" action button
        if (selectionBounds != null && pageSizePx.width > 0 && pageSizePx.height > 0) {
            val (minIdx, maxIdx, mergedRects) = selectionBounds
            val startWordRect = words[minIdx].rect
            val endWordRect = words[maxIdx].rect

            val handleTouchPx = with(density) { 40.dp.toPx() }
            val startHandleX = (startWordRect.left * pageSizePx.width - handleTouchPx * 0.65f)
                .coerceIn(-handleTouchPx * 0.25f, pageSizePx.width - handleTouchPx * 0.75f)
            val startHandleY = (startWordRect.bottom * pageSizePx.height - handleTouchPx * 0.2f)
                .coerceIn(0f, (pageSizePx.height - handleTouchPx * 0.5f).coerceAtLeast(0f))

            val endHandleX = (endWordRect.right * pageSizePx.width - handleTouchPx * 0.35f)
                .coerceIn(-handleTouchPx * 0.25f, pageSizePx.width - handleTouchPx * 0.75f)
            val endHandleY = (endWordRect.bottom * pageSizePx.height - handleTouchPx * 0.2f)
                .coerceIn(0f, (pageSizePx.height - handleTouchPx * 0.5f).coerceAtLeast(0f))

            // Start handle
            var fixedEndIdxOnStartDrag by remember { mutableStateOf(maxIdx) }
            SelectionDragHandle(
                isStart = true,
                offsetX = startHandleX.roundToInt(),
                offsetY = startHandleY.roundToInt(),
                onDragStart = {
                    val sel = currentSelection
                    fixedEndIdxOnStartDrag = if (sel != null) max(sel.startWordIdx, sel.endWordIdx) else maxIdx
                    isDraggingLocal = true
                    currentOnDraggingChanged(true)
                },
                onDragPagePosition = { pagePos ->
                    val layerWords = currentLayer?.words.orEmpty()
                    val sel = currentSelection
                    if (sel != null && sel.pageIndex == pageIndex && layerWords.isNotEmpty()) {
                        val hit = PdfTextLayerEngine.hitTestWordIndex(
                            words = layerWords,
                            nx = (pagePos.x / pageSizePx.width).coerceIn(0f, 1f),
                            ny = ((pagePos.y - handleTouchPx * 0.35f) / pageSizePx.height).coerceIn(0f, 1f),
                            strictTolerance = false
                        )
                        if (hit >= 0) {
                            currentOnUpdateSelection(
                                PageTextSelection(
                                    pageIndex = pageIndex,
                                    startWordIdx = hit,
                                    endWordIdx = fixedEndIdxOnStartDrag.coerceIn(0, layerWords.lastIndex)
                                )
                            )
                        }
                    }
                },
                onDragEnd = {
                    isDraggingLocal = false
                    currentOnDraggingChanged(false)
                }
            )

            // End handle
            var fixedStartIdxOnEndDrag by remember { mutableStateOf(minIdx) }
            SelectionDragHandle(
                isStart = false,
                offsetX = endHandleX.roundToInt(),
                offsetY = endHandleY.roundToInt(),
                onDragStart = {
                    val sel = currentSelection
                    fixedStartIdxOnEndDrag = if (sel != null) min(sel.startWordIdx, sel.endWordIdx) else minIdx
                    isDraggingLocal = true
                    currentOnDraggingChanged(true)
                },
                onDragPagePosition = { pagePos ->
                    val layerWords = currentLayer?.words.orEmpty()
                    val sel = currentSelection
                    if (sel != null && sel.pageIndex == pageIndex && layerWords.isNotEmpty()) {
                        val hit = PdfTextLayerEngine.hitTestWordIndex(
                            words = layerWords,
                            nx = (pagePos.x / pageSizePx.width).coerceIn(0f, 1f),
                            ny = ((pagePos.y - handleTouchPx * 0.35f) / pageSizePx.height).coerceIn(0f, 1f),
                            strictTolerance = false
                        )
                        if (hit >= 0) {
                            currentOnUpdateSelection(
                                PageTextSelection(
                                    pageIndex = pageIndex,
                                    startWordIdx = fixedStartIdxOnEndDrag.coerceIn(0, layerWords.lastIndex),
                                    endWordIdx = hit
                                )
                            )
                        }
                    }
                },
                onDragEnd = {
                    isDraggingLocal = false
                    currentOnDraggingChanged(false)
                }
            )

            // Floating "Copy" action pill above the selection
            if (!isDraggingLocal && mergedRects.isNotEmpty()) {
                val selTopPx = mergedRects.minOf { it.top } * pageSizePx.height
                val selBottomPx = mergedRects.maxOf { it.bottom } * pageSizePx.height
                val selCenterXPx = ((mergedRects.minOf { it.left } + mergedRects.maxOf { it.right }) / 2f) * pageSizePx.width

                val pillWidthPx = with(density) { 88.dp.toPx() }
                val pillHeightPx = with(density) { 36.dp.toPx() }
                val marginPx = with(density) { 8.dp.toPx() }

                val pillX = (selCenterXPx - pillWidthPx / 2f)
                    .coerceIn(marginPx, (pageSizePx.width - pillWidthPx - marginPx).coerceAtLeast(marginPx))
                val preferredTopY = selTopPx - pillHeightPx - with(density) { 10.dp.toPx() }
                val pillY = if (preferredTopY >= marginPx) {
                    preferredTopY
                } else {
                    (selBottomPx + with(density) { 22.dp.toPx() })
                        .coerceIn(marginPx, (pageSizePx.height - pillHeightPx - marginPx).coerceAtLeast(marginPx))
                }

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = FloatingCopyPillBg,
                    shadowElevation = 6.dp,
                    border = BorderStroke(1.dp, TextSelectionHandleColor.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .offset { IntOffset(pillX.roundToInt(), pillY.roundToInt()) }
                        .heightIn(min = 36.dp)
                        .clickable {
                            val selectedText = PdfTextLayerEngine.buildSelectedText(words, minIdx, maxIdx)
                            if (selectedText.isNotEmpty()) {
                                onCopySelectedText(selectedText)
                            }
                        }
                        .testTag("reader_selection_copy_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ContentCopy,
                            contentDescription = "Copy selected text",
                            tint = Color.White,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "Copy",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectionDragHandle(
    isStart: Boolean,
    offsetX: Int,
    offsetY: Int,
    onDragStart: () -> Unit,
    onDragPagePosition: (Offset) -> Unit,
    onDragEnd: () -> Unit
) {
    val currentOffsetX by rememberUpdatedState(offsetX)
    val currentOffsetY by rememberUpdatedState(offsetY)
    val currentOnDragStart by rememberUpdatedState(onDragStart)
    val currentOnDragPagePosition by rememberUpdatedState(onDragPagePosition)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)

    Box(
        modifier = Modifier
            .offset { IntOffset(offsetX, offsetY) }
            .size(40.dp)
            .pointerInput(isStart) {
                detectDragGestures(
                    onDragStart = { currentOnDragStart() },
                    onDrag = { change, _ ->
                        change.consume()
                        val pagePos = Offset(
                            x = currentOffsetX + change.position.x,
                            y = currentOffsetY + change.position.y
                        )
                        currentOnDragPagePosition(pagePos)
                    },
                    onDragEnd = { currentOnDragEnd() },
                    onDragCancel = { currentOnDragEnd() }
                )
            }
            .testTag(if (isStart) "reader_selection_handle_start" else "reader_selection_handle_end"),
        contentAlignment = Alignment.Center
    ) {
        val handleShape = if (isStart) {
            RoundedCornerShape(
                topStart = 12.dp,
                topEnd = 2.dp,
                bottomStart = 12.dp,
                bottomEnd = 12.dp
            )
        } else {
            RoundedCornerShape(
                topStart = 2.dp,
                topEnd = 12.dp,
                bottomStart = 12.dp,
                bottomEnd = 12.dp
            )
        }
        Box(
            modifier = Modifier
                .size(16.dp)
                .shadow(3.dp, CircleShape)
                .background(TextSelectionHandleColor, handleShape)
                .border(1.5.dp, Color.White, handleShape)
        )
    }
}
