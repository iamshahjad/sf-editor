package com.example.pdfeditor

import java.util.UUID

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
    val coverHeightNorm: Float = 0.05f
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

data class PageTextLayerReport(
    val hasExtractableText: Boolean,
    val sampleSnippet: String,
    val characterCount: Int
)
