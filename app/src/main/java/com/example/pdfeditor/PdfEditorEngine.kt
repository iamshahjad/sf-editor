package com.example.pdfeditor

import android.graphics.BitmapFactory
import android.graphics.Color
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.util.Matrix
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

object PdfEditorEngine {

    /**
     * Checks whether a given PDF page actually contains an embedded text layer or is a scanned/flattened raster page.
     * Ensures SF Editor honestly reports text-editing capability instead of making false claims.
     */
    suspend fun inspectPageTextLayer(file: File, pageIndex: Int, password: String = ""): PageTextLayerReport =
        withContext(Dispatchers.IO) {
            runCatching {
                PDDocument.load(file, password).use { doc ->
                    if (pageIndex !in 0 until doc.numberOfPages) {
                        return@withContext PageTextLayerReport(false, "", 0)
                    }
                    val stripper = PDFTextStripper().apply {
                        startPage = pageIndex + 1
                        endPage = pageIndex + 1
                    }
                    val text = stripper.getText(doc).trim()
                    PageTextLayerReport(
                        hasExtractableText = text.length >= 3,
                        sampleSnippet = text.take(180),
                        characterCount = text.length
                    )
                }
            }.getOrDefault(PageTextLayerReport(false, "", 0))
        }

    /**
     * Burns all annotations, text additions/replacements, images, signatures, markups, shapes,
     * freehand strokes, and sticky notes directly into the PDF via Apache PDFBox.
     */
    suspend fun saveEditedPdf(
        sourceFile: File,
        outputFile: File,
        elements: List<PdfAnnotationElement>,
        password: String = ""
    ): Int = withContext(Dispatchers.IO) {
        PDDocument.load(sourceFile, password).use { doc ->
            val grouped = elements.groupBy { it.pageIndex }
            for ((pageIndex, pageElements) in grouped) {
                if (pageIndex !in 0 until doc.numberOfPages) continue
                val page = doc.getPage(pageIndex)
                val box = page.mediaBox
                val pageW = box.width
                val pageH = box.height

                PDPageContentStream(
                    doc,
                    page,
                    PDPageContentStream.AppendMode.APPEND,
                    true,
                    true
                ).use { cs ->
                    for (el in pageElements) {
                        when (el) {
                            is TextElement -> drawTextElement(cs, el, pageW, pageH)
                            is ImageElement -> drawImageElement(doc, cs, el, pageW, pageH)
                            is MarkupElement -> drawMarkupElement(cs, el, pageW, pageH)
                            is FreehandElement -> drawFreehandElement(cs, el, pageW, pageH)
                            is ShapeElement -> drawShapeElement(cs, el, pageW, pageH)
                            is StickyNoteElement -> drawStickyNoteElement(cs, el, pageW, pageH)
                        }
                    }
                }
            }
            doc.save(outputFile)
            doc.numberOfPages
        }
    }

    private fun drawTextElement(
        cs: PDPageContentStream,
        el: TextElement,
        pageW: Float,
        pageH: Float
    ) {
        val px = el.xNorm * pageW
        val py = (1f - el.yNorm) * pageH
        cs.saveGraphicsState()
        if (el.coverBackgroundWhite) {
            val coverW = el.coverWidthNorm * pageW
            val coverH = el.coverHeightNorm * pageH
            cs.setNonStrokingColor(255, 255, 255)
            cs.addRect(px - 2f, py - coverH * 0.35f, coverW, coverH)
            cs.fill()
        }
        val r = Color.red(el.colorArgb)
        val g = Color.green(el.colorArgb)
        val b = Color.blue(el.colorArgb)
        cs.setNonStrokingColor(r, g, b)
        val safeText = sanitizeWinAnsi(el.text)
        val lines = safeText.split("\n")
        val rad = Math.toRadians(-el.rotationDeg.toDouble())
        lines.forEachIndexed { i, line ->
            cs.beginText()
            cs.setFont(PDType1Font.HELVETICA_BOLD, el.fontSizePt)
            val lineY = py - (i * el.fontSizePt * 1.25f)
            cs.setTextMatrix(Matrix.getRotateInstance(rad, px, lineY))
            cs.showText(line)
            cs.endText()
        }
        cs.restoreGraphicsState()
    }

    private fun drawImageElement(
        doc: PDDocument,
        cs: PDPageContentStream,
        el: ImageElement,
        pageW: Float,
        pageH: Float
    ) {
        val file = File(el.imagePath)
        if (!file.exists()) return
        val bmp = BitmapFactory.decodeFile(file.absolutePath) ?: return
        try {
            val pdImg = LosslessFactory.createFromImage(doc, bmp)
            val drawW = el.widthNorm * pageW
            val drawH = el.heightNorm * pageH
            val px = el.xNorm * pageW
            val py = (1f - el.yNorm) * pageH - drawH

            cs.saveGraphicsState()
            if (el.rotationDeg != 0f) {
                val cx = px + drawW / 2f
                val cy = py + drawH / 2f
                val rad = Math.toRadians(-el.rotationDeg.toDouble())
                cs.transform(Matrix.getTranslateInstance(cx, cy))
                cs.transform(Matrix.getRotateInstance(rad, 0f, 0f))
                cs.transform(Matrix.getTranslateInstance(-cx, -cy))
            }
            cs.drawImage(pdImg, px, py, drawW, drawH)
            cs.restoreGraphicsState()
        } finally {
            bmp.recycle()
        }
    }

    private fun drawMarkupElement(
        cs: PDPageContentStream,
        el: MarkupElement,
        pageW: Float,
        pageH: Float
    ) {
        val x = el.xNorm * pageW
        val w = el.widthNorm * pageW
        val h = el.heightNorm * pageH
        val y = (1f - el.yNorm) * pageH - h
        val r = Color.red(el.colorArgb)
        val g = Color.green(el.colorArgb)
        val b = Color.blue(el.colorArgb)

        cs.saveGraphicsState()
        when (el.style) {
            MarkupStyle.HIGHLIGHT -> {
                val gs = PDExtendedGraphicsState().apply { nonStrokingAlphaConstant = 0.35f }
                cs.setGraphicsStateParameters(gs)
                cs.setNonStrokingColor(r, g, b)
                cs.addRect(x, y, w, h)
                cs.fill()
            }
            MarkupStyle.UNDERLINE -> {
                cs.setStrokingColor(r, g, b)
                cs.setLineWidth(2f)
                cs.moveTo(x, y)
                cs.lineTo(x + w, y)
                cs.stroke()
            }
            MarkupStyle.STRIKETHROUGH -> {
                cs.setStrokingColor(r, g, b)
                cs.setLineWidth(2f)
                val midY = y + h / 2f
                cs.moveTo(x, midY)
                cs.lineTo(x + w, midY)
                cs.stroke()
            }
        }
        cs.restoreGraphicsState()
    }

    private fun drawFreehandElement(
        cs: PDPageContentStream,
        el: FreehandElement,
        pageW: Float,
        pageH: Float
    ) {
        if (el.points.size < 2) return
        cs.saveGraphicsState()
        cs.setStrokingColor(Color.red(el.colorArgb), Color.green(el.colorArgb), Color.blue(el.colorArgb))
        cs.setLineWidth(el.strokeWidthPt)
        cs.setLineCapStyle(1)
        cs.setLineJoinStyle(1)
        val first = el.points.first()
        cs.moveTo(first.first * pageW, (1f - first.second) * pageH)
        for (i in 1 until el.points.size) {
            val pt = el.points[i]
            cs.lineTo(pt.first * pageW, (1f - pt.second) * pageH)
        }
        cs.stroke()
        cs.restoreGraphicsState()
    }

    private fun drawShapeElement(
        cs: PDPageContentStream,
        el: ShapeElement,
        pageW: Float,
        pageH: Float
    ) {
        val x1 = el.startX * pageW
        val y1 = (1f - el.startY) * pageH
        val x2 = el.endX * pageW
        val y2 = (1f - el.endY) * pageH

        cs.saveGraphicsState()
        cs.setStrokingColor(Color.red(el.colorArgb), Color.green(el.colorArgb), Color.blue(el.colorArgb))
        cs.setLineWidth(el.strokeWidthPt)
        when (el.kind) {
            ShapeKind.RECTANGLE -> {
                val left = min(x1, x2)
                val bottom = min(y1, y2)
                val w = kotlin.math.abs(x2 - x1)
                val h = kotlin.math.abs(y2 - y1)
                cs.addRect(left, bottom, w, h)
                cs.stroke()
            }
            ShapeKind.CIRCLE -> {
                val cx = (x1 + x2) / 2f
                val cy = (y1 + y2) / 2f
                val rx = kotlin.math.abs(x2 - x1) / 2f
                val ry = kotlin.math.abs(y2 - y1) / 2f
                val k = 0.55228475f
                cs.moveTo(cx + rx, cy)
                cs.curveTo(cx + rx, cy + ry * k, cx + rx * k, cy + ry, cx, cy + ry)
                cs.curveTo(cx - rx * k, cy + ry, cx - rx, cy + ry * k, cx - rx, cy)
                cs.curveTo(cx - rx, cy - ry * k, cx - rx * k, cy - ry, cx, cy - ry)
                cs.curveTo(cx + rx * k, cy - ry, cx + rx, cy - ry * k, cx + rx, cy)
                cs.stroke()
            }
            ShapeKind.ARROW -> {
                cs.moveTo(x1, y1)
                cs.lineTo(x2, y2)
                val angle = atan2((y2 - y1).toDouble(), (x2 - x1).toDouble())
                val headLen = 14.0
                val leftX = x2 - headLen * cos(angle - PI / 6.0)
                val leftY = y2 - headLen * sin(angle - PI / 6.0)
                val rightX = x2 - headLen * cos(angle + PI / 6.0)
                val rightY = y2 - headLen * sin(angle + PI / 6.0)
                cs.moveTo(x2, y2)
                cs.lineTo(leftX.toFloat(), leftY.toFloat())
                cs.moveTo(x2, y2)
                cs.lineTo(rightX.toFloat(), rightY.toFloat())
                cs.stroke()
            }
        }
        cs.restoreGraphicsState()
    }

    private fun drawStickyNoteElement(
        cs: PDPageContentStream,
        el: StickyNoteElement,
        pageW: Float,
        pageH: Float
    ) {
        val x = el.xNorm * pageW
        val y = (1f - el.yNorm) * pageH
        val boxW = 135f
        val boxH = 44f
        cs.saveGraphicsState()
        cs.setNonStrokingColor(254, 243, 199)
        cs.addRect(x, y - boxH, boxW, boxH)
        cs.fill()
        cs.setStrokingColor(217, 119, 6)
        cs.setLineWidth(1.2f)
        cs.addRect(x, y - boxH, boxW, boxH)
        cs.stroke()

        cs.setNonStrokingColor(15, 23, 42)
        cs.beginText()
        cs.setFont(PDType1Font.HELVETICA_BOLD, 8.5f)
        cs.newLineAtOffset(x + 6f, y - 14f)
        cs.showText(sanitizeWinAnsi(el.author.take(22)))
        cs.endText()

        cs.beginText()
        cs.setFont(PDType1Font.HELVETICA, 8f)
        cs.newLineAtOffset(x + 6f, y - 28f)
        cs.showText(sanitizeWinAnsi(el.comment.replace('\n', ' ').take(28)))
        cs.endText()
        cs.restoreGraphicsState()
    }

    fun sanitizeWinAnsi(input: String): String {
        return input.map { ch ->
            if (ch.code in 32..126 || ch == '\n') ch else ' '
        }.joinToString("")
    }
}
