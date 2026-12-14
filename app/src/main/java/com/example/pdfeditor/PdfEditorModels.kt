package com.example.pdfeditor

import java.util.UUID
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

enum class EditorTool(val label: String) {
    SELECT("Move"),
    ADD_TEXT("Text"),
    REPLACE_TEXT("Edit Text"),
    ADD_IMAGE("Image"),
    SIGNATURE("Sign"),
    DATE_STAMP("Date"),
    HIGHLIGHT("Highlight"),
    UNDERLINE("Underline"),
    STRIKETHROUGH("Strike"),
    FREEHAND("Draw"),
    SHAPE_RECT("Rect"),
    SHAPE_CIRCLE("Circle"),
    SHAPE_ARROW("Arrow"),
    STICKY_NOTE("Note")
}

enum class MarkupStyle { HIGHLIGHT, UNDERLINE, STRIKETHROUGH }
enum class ShapeKind { RECTANGLE, CIRCLE, ARROW }

enum class PdfFontStyleFamily(val label: String) {
    SANS_SERIF("Sans-Serif"),
    SERIF("Serif"),
    MONOSPACE("Monospace")
}

sealed interface PdfAnnotationElement {
    val id: String
    val pageIndex: Int
}

data class TextElement(
    override val id: String = UUID.randomUUID().toString(),
    override val pageIndex: Int,
    val xNorm: Float,
    val yNorm: Float,
    val text: String,
    val fontSizePt: Float = 16f,
    val colorArgb: Int = 0xFF0B1F3A.toInt(),
    val rotationDeg: Float = 0f,
    val coverBackgroundWhite: Boolean = false,
    val coverWidthNorm: Float = 0.35f,
    val coverHeightNorm: Float = 0.05f,
    val fontFamily: PdfFontStyleFamily = PdfFontStyleFamily.SANS_SERIF,
    val isBold: Boolean = false,
    val isItalic: Boolean = false,
    val backgroundPatchColorArgb: Int = 0xFFFFFFFF.toInt(),
    val originalBlockId: String? = null,
    val originalSourceText: String? = null,
    val isDirectStreamEdit: Boolean = false
) : PdfAnnotationElement

data class ImageElement(
    override val id: String = UUID.randomUUID().toString(),
    override val pageIndex: Int,
    val xNorm: Float,
    val yNorm: Float,
    val widthNorm: Float = 0.28f,
    val heightNorm: Float = 0.14f,
    val imagePath: String,
    val rotationDeg: Float = 0f,
    val isSignature: Boolean = false
) : PdfAnnotationElement

data class MarkupElement(
    override val id: String = UUID.randomUUID().toString(),
    override val pageIndex: Int,
    val xNorm: Float,
    val yNorm: Float,
    val widthNorm: Float,
    val heightNorm: Float,
    val style: MarkupStyle,
    val colorArgb: Int
) : PdfAnnotationElement

data class FreehandElement(
    override val id: String = UUID.randomUUID().toString(),
    override val pageIndex: Int,
    val points: List<Pair<Float, Float>>,
    val colorArgb: Int,
    val strokeWidthPt: Float = 2.5f
) : PdfAnnotationElement

data class ShapeElement(
    override val id: String = UUID.randomUUID().toString(),
    override val pageIndex: Int,
    val kind: ShapeKind,
    val startX: Float,
    val startY: Float,
    val endX: Float,
    val endY: Float,
    val colorArgb: Int,
    val strokeWidthPt: Float = 2.5f
) : PdfAnnotationElement

data class StickyNoteElement(
    override val id: String = UUID.randomUUID().toString(),
    override val pageIndex: Int,
    val xNorm: Float,
    val yNorm: Float,
    val author: String = "Note",
    val comment: String,
    val colorArgb: Int = 0xFFF59E0B.toInt()
) : PdfAnnotationElement

/**
 * Represents a detected existing text line or phrase block extracted from a PDF page
 * via PDFBox (or ML Kit OCR fallback for scanned PDFs), in normalized top-left page coordinates (0f..1f).
 */
data class DetectedPdfTextBlock(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val leftNorm: Float,
    val topNorm: Float,
    val rightNorm: Float,
    val bottomNorm: Float,
    val fontSizePt: Float,
    val fontFamily: PdfFontStyleFamily = PdfFontStyleFamily.SANS_SERIF,
    val isBold: Boolean = false,
    val isItalic: Boolean = false,
    val textColorArgb: Int = 0xFF111827.toInt(),
    val backgroundColorArgb: Int = 0xFFFFFFFF.toInt(),
    val fromOcr: Boolean = false
) {
    val widthNorm: Float get() = (rightNorm - leftNorm).coerceAtLeast(0.02f)
    val heightNorm: Float get() = (bottomNorm - topNorm).coerceAtLeast(0.015f)
}

data class PageTextLayerReport(
    val hasExtractableText: Boolean,
    val sampleSnippet: String,
    val characterCount: Int,
    val pageWidthPt: Float = 612f,
    val pageHeightPt: Float = 792f
)

/** Normalized bounding box (0f..1f in top-left PDF page coordinates). */
data class NormalizedRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = (right - left).coerceAtLeast(0.01f)
    val height: Float get() = (bottom - top).coerceAtLeast(0.01f)

    fun contains(nx: Float, ny: Float, padX: Float = 0f, padY: Float = 0f): Boolean {
        return nx >= (left - padX) && nx <= (right + padX) && ny >= (top - padY) && ny <= (bottom + padY)
    }
}

/**
 * Computes the normalized bounding box (0f..1f) of any annotation element on the page
 * for consistent hit-testing, selection borders, and corner resize handles.
 */
fun PdfAnnotationElement.normalizedBounds(
    pageWidthPt: Float = 612f,
    pageHeightPt: Float = 792f
): NormalizedRect {
    val safeW = pageWidthPt.coerceAtLeast(100f)
    val safeH = pageHeightPt.coerceAtLeast(100f)
    return when (this) {
        is TextElement -> {
            val lines = text.split("\n")
            val maxChars = lines.maxOfOrNull { it.length }?.coerceAtLeast(2) ?: 2
            val estTextW = (maxChars * fontSizePt * 0.56f / safeW).coerceIn(0.06f, 0.94f)
            val estTextH = (lines.size * fontSizePt * 1.32f / safeH).coerceIn(0.022f, 0.65f)
            val w = if (coverBackgroundWhite) max(coverWidthNorm, estTextW) else estTextW
            val h = if (coverBackgroundWhite) max(coverHeightNorm, estTextH) else estTextH
            NormalizedRect(
                left = xNorm,
                top = yNorm,
                right = (xNorm + w).coerceAtMost(0.99f),
                bottom = (yNorm + h).coerceAtMost(0.99f)
            )
        }
        is ImageElement -> NormalizedRect(
            left = xNorm,
            top = yNorm,
            right = (xNorm + widthNorm).coerceAtMost(1f),
            bottom = (yNorm + heightNorm).coerceAtMost(1f)
        )
        is MarkupElement -> NormalizedRect(
            left = xNorm,
            top = yNorm,
            right = (xNorm + widthNorm).coerceAtMost(1f),
            bottom = (yNorm + heightNorm).coerceAtMost(1f)
        )
        is ShapeElement -> {
            val l = min(startX, endX)
            val t = min(startY, endY)
            val r = max(startX, endX)
            val b = max(startY, endY)
            val pad = 0.012f
            NormalizedRect(
                left = (l - pad).coerceAtLeast(0f),
                top = (t - pad).coerceAtLeast(0f),
                right = max(r + pad, l + 0.04f).coerceAtMost(1f),
                bottom = max(b + pad, t + 0.03f).coerceAtMost(1f)
            )
        }
        is FreehandElement -> {
            if (points.isEmpty()) {
                NormalizedRect(0f, 0f, 0.05f, 0.05f)
            } else {
                var minX = 1f
                var minY = 1f
                var maxX = 0f
                var maxY = 0f
                points.forEach { (px, py) ->
                    if (px < minX) minX = px
                    if (py < minY) minY = py
                    if (px > maxX) maxX = px
                    if (py > maxY) maxY = py
                }
                val pad = 0.01f
                NormalizedRect(
                    left = (minX - pad).coerceAtLeast(0f),
                    top = (minY - pad).coerceAtLeast(0f),
                    right = max(maxX + pad, minX + 0.03f).coerceAtMost(1f),
                    bottom = max(maxY + pad, minY + 0.03f).coerceAtMost(1f)
                )
            }
        }
        is StickyNoteElement -> NormalizedRect(
            left = xNorm,
            top = yNorm,
            right = (xNorm + 0.24f).coerceAtMost(1f),
            bottom = (yNorm + 0.07f).coerceAtMost(1f)
        )
    }
}

fun PdfAnnotationElement.translateBy(dx: Float, dy: Float): PdfAnnotationElement = when (this) {
    is TextElement -> copy(
        xNorm = (xNorm + dx).coerceIn(0f, 0.94f),
        yNorm = (yNorm + dy).coerceIn(0f, 0.95f)
    )
    is ImageElement -> copy(
        xNorm = (xNorm + dx).coerceIn(0f, (1f - widthNorm).coerceAtLeast(0f)),
        yNorm = (yNorm + dy).coerceIn(0f, (1f - heightNorm).coerceAtLeast(0f))
    )
    is MarkupElement -> copy(
        xNorm = (xNorm + dx).coerceIn(0f, (1f - widthNorm).coerceAtLeast(0f)),
        yNorm = (yNorm + dy).coerceIn(0f, (1f - heightNorm).coerceAtLeast(0f))
    )
    is ShapeElement -> {
        val minX = min(startX, endX)
        val maxX = max(startX, endX)
        val minY = min(startY, endY)
        val maxY = max(startY, endY)
        val clampedDx = dx.coerceIn(-minX, 1f - maxX)
        val clampedDy = dy.coerceIn(-minY, 1f - maxY)
        copy(
            startX = startX + clampedDx,
            startY = startY + clampedDy,
            endX = endX + clampedDx,
            endY = endY + clampedDy
        )
    }
    is FreehandElement -> {
        if (points.isEmpty()) this else {
            val minX = points.minOf { it.first }
            val maxX = points.maxOf { it.first }
            val minY = points.minOf { it.second }
            val maxY = points.maxOf { it.second }
            val clampedDx = dx.coerceIn(-minX, 1f - maxX)
            val clampedDy = dy.coerceIn(-minY, 1f - maxY)
            copy(points = points.map { (px, py) -> (px + clampedDx) to (py + clampedDy) })
        }
    }
    is StickyNoteElement -> copy(
        xNorm = (xNorm + dx).coerceIn(0f, 0.80f),
        yNorm = (yNorm + dy).coerceIn(0f, 0.90f)
    )
}
