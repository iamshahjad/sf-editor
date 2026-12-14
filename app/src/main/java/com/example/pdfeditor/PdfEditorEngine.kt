package com.example.pdfeditor

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import com.example.ocr.OcrEngine
import com.example.ocr.OcrLanguage
import com.tom_roush.pdfbox.contentstream.operator.Operator
import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSString
import com.tom_roush.pdfbox.pdfparser.PDFStreamParser
import com.tom_roush.pdfbox.pdfwriter.ContentStreamWriter
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDStream
import com.tom_roush.pdfbox.pdmodel.font.PDFont
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import com.tom_roush.pdfbox.util.Matrix
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

object PdfEditorEngine {

    /**
     * Checks whether a given PDF page contains an embedded text layer and returns page dimensions in points.
     */
    suspend fun inspectPageTextLayer(file: File, pageIndex: Int, password: String = ""): PageTextLayerReport =
        withContext(Dispatchers.IO) {
            runCatching {
                PDDocument.load(file, password).use { doc ->
                    if (pageIndex !in 0 until doc.numberOfPages) {
                        return@withContext PageTextLayerReport(false, "", 0)
                    }
                    val page = doc.getPage(pageIndex)
                    val box = page.cropBox ?: page.mediaBox
                    val rot = ((page.rotation % 360) + 360) % 360
                    val pageW = if (rot == 90 || rot == 270) box.height else box.width
                    val pageH = if (rot == 90 || rot == 270) box.width else box.height

                    val stripper = PDFTextStripper().apply {
                        startPage = pageIndex + 1
                        endPage = pageIndex + 1
                    }
                    val text = stripper.getText(doc).trim()
                    PageTextLayerReport(
                        hasExtractableText = text.length >= 3,
                        sampleSnippet = text.take(180),
                        characterCount = text.length,
                        pageWidthPt = pageW.coerceAtLeast(100f),
                        pageHeightPt = pageH.coerceAtLeast(100f)
                    )
                }
            }.getOrDefault(PageTextLayerReport(false, "", 0))
        }

    /**
     * Extracts interactive text line/phrase blocks on [pageIndex] along with normalized bounding boxes,
     * matched font family, bold/italic flags, font size, sampled text color, and sampled background color.
     * Falls back automatically to on-device ML Kit OCR bounding boxes if the page is a scanned image PDF.
     */
    suspend fun extractPageTextBlocks(
        file: File,
        pageIndex: Int,
        renderedPageBitmap: Bitmap?,
        password: String = ""
    ): List<DetectedPdfTextBlock> = withContext(Dispatchers.IO) {
        val rawPdfBlocks = mutableListOf<DetectedPdfTextBlock>()
        var pageWidthPt = 612f
        var pageHeightPt = 792f

        runCatching {
            PDDocument.load(file, password).use { doc ->
                if (pageIndex !in 0 until doc.numberOfPages) return@use
                val page = doc.getPage(pageIndex)
                val box = page.cropBox ?: page.mediaBox
                val rot = ((page.rotation % 360) + 360) % 360
                pageWidthPt = (if (rot == 90 || rot == 270) box.height else box.width).coerceAtLeast(100f)
                pageHeightPt = (if (rot == 90 || rot == 270) box.width else box.height).coerceAtLeast(100f)

                val stripper = object : PDFTextStripper() {
                    override fun writeString(text: String, textPositions: MutableList<TextPosition>) {
                        if (text.isBlank() || textPositions.isEmpty()) return
                        // Split wide horizontal gaps (e.g., table columns) into separate tappable phrase blocks
                        val chunks = splitIntoPhraseChunks(textPositions)
                        for (chunk in chunks) {
                            val block = buildBlockFromPositions(chunk, pageWidthPt, pageHeightPt)
                            if (block != null) rawPdfBlocks.add(block)
                        }
                    }
                }.apply {
                    sortByPosition = true
                    startPage = pageIndex + 1
                    endPage = pageIndex + 1
                }
                stripper.getText(doc)
            }
        }

        val blocks = if (rawPdfBlocks.isNotEmpty()) {
            rawPdfBlocks
        } else if (renderedPageBitmap != null && !renderedPageBitmap.isRecycled) {
            // Fallback to ML Kit On-Device OCR for scanned / raster PDFs
            val ocr = runCatching {
                OcrEngine.recognizeBitmap(renderedPageBitmap, OcrLanguage.ENGLISH_LATIN)
            }.getOrNull()
            val bmpW = renderedPageBitmap.width.coerceAtLeast(1).toFloat()
            val bmpH = renderedPageBitmap.height.coerceAtLeast(1).toFloat()
            ocr?.lines?.mapNotNull { line ->
                val clean = line.text.trim()
                if (clean.isEmpty()) return@mapNotNull null
                val l = (line.rect.left / bmpW).coerceIn(0f, 0.98f)
                val t = (line.rect.top / bmpH).coerceIn(0f, 0.98f)
                val r = (line.rect.right / bmpW).coerceIn(l + 0.015f, 1f)
                val b = (line.rect.bottom / bmpH).coerceIn(t + 0.012f, 1f)
                val estFontPt = ((b - t) * pageHeightPt * 0.78f).coerceIn(7f, 44f)
                DetectedPdfTextBlock(
                    text = clean,
                    leftNorm = l,
                    topNorm = t,
                    rightNorm = r,
                    bottomNorm = b,
                    fontSizePt = estFontPt,
                    fontFamily = PdfFontStyleFamily.SANS_SERIF,
                    isBold = false,
                    isItalic = false,
                    fromOcr = true
                )
            }.orEmpty()
        } else {
            emptyList()
        }

        // Sample actual background and ink colors from the rendered page bitmap
        if (renderedPageBitmap != null && !renderedPageBitmap.isRecycled) {
            blocks.map { block ->
                val (bgColor, textColor) = sampleBlockColors(renderedPageBitmap, block)
                block.copy(
                    backgroundColorArgb = bgColor,
                    textColorArgb = textColor
                )
            }
        } else {
            blocks
        }
    }

    private fun splitIntoPhraseChunks(positions: List<TextPosition>): List<List<TextPosition>> {
        val result = mutableListOf<List<TextPosition>>()
        val current = mutableListOf<TextPosition>()
        for (tp in positions) {
            if (current.isEmpty()) {
                if (tp.unicode.isNotBlank()) current.add(tp)
                continue
            }
            val prev = current.last()
            val prevEnd = prev.xDirAdj + prev.widthDirAdj
            val gap = tp.xDirAdj - prevEnd
            val avgFontPt = effectiveFontSizePt(prev)
            val verticalShift = abs(tp.yDirAdj - prev.yDirAdj)
            if (gap > avgFontPt * 1.9f || verticalShift > avgFontPt * 0.65f) {
                trimWhitespaceEdges(current)?.let { result.add(it) }
                current.clear()
                if (tp.unicode.isNotBlank()) current.add(tp)
            } else {
                current.add(tp)
            }
        }
        trimWhitespaceEdges(current)?.let { result.add(it) }
        return result
    }

    private fun trimWhitespaceEdges(list: List<TextPosition>): List<TextPosition>? {
        val start = list.indexOfFirst { it.unicode.isNotBlank() }
        if (start == -1) return null
        val end = list.indexOfLast { it.unicode.isNotBlank() }
        return if (end >= start) list.subList(start, end + 1).toList() else null
    }

    private fun buildBlockFromPositions(
        positions: List<TextPosition>,
        fallbackPageW: Float,
        fallbackPageH: Float
    ): DetectedPdfTextBlock? {
        if (positions.isEmpty()) return null
        val text = positions.joinToString("") { it.unicode }.trim()
        if (text.isEmpty()) return null

        val first = positions.first()
        val pageW = if (first.pageWidth > 10f) first.pageWidth else fallbackPageW
        val pageH = if (first.pageHeight > 10f) first.pageHeight else fallbackPageH

        var minX = Float.MAX_VALUE
        var maxX = 0f
        var minTop = Float.MAX_VALUE
        var maxBottom = 0f
        val sizes = mutableListOf<Float>()

        for (tp in positions) {
            val pt = effectiveFontSizePt(tp)
            sizes.add(pt)
            val glyphH = max(tp.heightDir, pt * 0.72f)
            val x1 = tp.xDirAdj
            val x2 = tp.xDirAdj + tp.widthDirAdj
            val top = tp.yDirAdj - glyphH * 1.12f
            val bottom = tp.yDirAdj + glyphH * 0.28f
            if (x1 < minX) minX = x1
            if (x2 > maxX) maxX = x2
            if (top < minTop) minTop = top
            if (bottom > maxBottom) maxBottom = bottom
        }

        val leftNorm = (minX / pageW).coerceIn(0f, 0.98f)
        val topNorm = (minTop / pageH).coerceIn(0f, 0.98f)
        val rightNorm = (maxX / pageW).coerceIn(leftNorm + 0.015f, 1f)
        val bottomNorm = (maxBottom / pageH).coerceIn(topNorm + 0.012f, 1f)

        val medianPt = sizes.sorted()[sizes.size / 2].coerceIn(6f, 64f)

        // Infer dominant font family, bold, and italic from visible glyphs
        val visiblePositions = positions.filter { it.unicode.isNotBlank() }
        val sampleFont = visiblePositions.firstOrNull()?.font ?: first.font
        val fontName = sampleFont?.name?.lowercase(Locale.US).orEmpty()
        val descriptor = sampleFont?.fontDescriptor

        val fontFamily = when {
            fontName.contains("courier") ||
                fontName.contains("mono") ||
                fontName.contains("consolas") ||
                fontName.contains("menlo") ||
                fontName.contains("typewriter") ||
                (descriptor?.isFixedPitch == true) -> PdfFontStyleFamily.MONOSPACE

            !fontName.contains("sans") && (
                fontName.contains("times") ||
                    fontName.contains("serif") ||
                    fontName.contains("georgia") ||
                    fontName.contains("garamond") ||
                    fontName.contains("cambria") ||
                    fontName.contains("palatino") ||
                    fontName.contains("minion") ||
                    fontName.contains("baskerville") ||
                    (descriptor?.isSerif == true)
                ) -> PdfFontStyleFamily.SERIF

            else -> PdfFontStyleFamily.SANS_SERIF
        }

        val isBold = fontName.contains("bold") ||
            fontName.contains("black") ||
            fontName.contains("heavy") ||
            fontName.contains("demi") ||
            fontName.contains("semibold") ||
            fontName.contains("medi") ||
            (descriptor?.isForceBold == true) ||
            ((descriptor?.fontWeight ?: 0f) >= 600f)

        val isItalic = fontName.contains("italic") ||
            fontName.contains("oblique") ||
            fontName.contains("slant") ||
            (descriptor?.isItalic == true)

        return DetectedPdfTextBlock(
            text = text,
            leftNorm = leftNorm,
            topNorm = topNorm,
            rightNorm = rightNorm,
            bottomNorm = bottomNorm,
            fontSizePt = medianPt,
            fontFamily = fontFamily,
            isBold = isBold,
            isItalic = isItalic,
            fromOcr = false
        )
    }

    private fun effectiveFontSizePt(tp: TextPosition): Float {
        return when {
            tp.fontSizeInPt >= 4f && tp.fontSizeInPt <= 120f -> tp.fontSizeInPt
            tp.fontSize >= 4f && tp.fontSize <= 120f -> tp.fontSize
            tp.yScale >= 4f && tp.yScale <= 120f -> tp.yScale
            else -> (tp.heightDir * 1.35f).coerceIn(7f, 64f)
        }
    }

    /**
     * Samples the background color from the perimeter just outside [block] and the foreground ink color
     * from high-contrast pixels inside [block] on the rendered PDF page bitmap.
     */
    private fun sampleBlockColors(bmp: Bitmap, block: DetectedPdfTextBlock): Pair<Int, Int> {
        val w = bmp.width
        val h = bmp.height
        val x1 = (block.leftNorm * w).toInt().coerceIn(0, w - 1)
        val y1 = (block.topNorm * h).toInt().coerceIn(0, h - 1)
        val x2 = (block.rightNorm * w).toInt().coerceIn(x1 + 1, w)
        val y2 = (block.bottomNorm * h).toInt().coerceIn(y1 + 1, h)

        val bgCandidates = mutableListOf<Int>()
        val haloYTop = (y1 - 2).coerceAtLeast(0)
        val haloYBot = (y2 + 2).coerceAtMost(h - 1)
        val stepX = max(1, (x2 - x1) / 14)
        var sx = x1
        while (sx < x2) {
            bgCandidates.add(bmp.getPixel(sx, haloYTop))
            bgCandidates.add(bmp.getPixel(sx, haloYBot))
            sx += stepX
        }
        val haloXLeft = (x1 - 2).coerceAtLeast(0)
        val haloXRight = (x2 + 2).coerceAtMost(w - 1)
        val stepY = max(1, (y2 - y1) / 6)
        var sy = y1
        while (sy < y2) {
            bgCandidates.add(bmp.getPixel(haloXLeft, sy))
            bgCandidates.add(bmp.getPixel(haloXRight, sy))
            sy += stepY
        }

        // Choose median-bright background pixel; snap near-white to pure #FFFFFF
        val bgColor = if (bgCandidates.isEmpty()) {
            Color.WHITE
        } else {
            val sortedByLuma = bgCandidates.sortedBy { luma(it) }
            val sample = sortedByLuma[(sortedByLuma.size * 3 / 4).coerceIn(0, sortedByLuma.lastIndex)]
            if (Color.red(sample) > 236 && Color.green(sample) > 236 && Color.blue(sample) > 236) {
                Color.WHITE
            } else {
                sample
            }
        }

        val bgR = Color.red(bgColor)
        val bgG = Color.green(bgColor)
        val bgB = Color.blue(bgColor)

        // Find foreground ink pixels inside the box that contrast strongly against bgColor
        val inkPixels = mutableListOf<Pair<Int, Int>>() // pixel to contrastScore
        val innerStepX = max(1, (x2 - x1) / 26)
        val innerStepY = max(1, (y2 - y1) / 10)
        var py = y1
        while (py < y2) {
            var px = x1
            while (px < x2) {
                val c = bmp.getPixel(px, py)
                val diff = abs(Color.red(c) - bgR) + abs(Color.green(c) - bgG) + abs(Color.blue(c) - bgB)
                if (diff > 75) {
                    inkPixels.add(c to diff)
                }
                px += innerStepX
            }
            py += innerStepY
        }

        val textColor = if (inkPixels.isEmpty()) {
            if (luma(bgColor) < 110) Color.WHITE else 0xFF111827.toInt()
        } else {
            // Take top 30% highest-contrast ink pixels (avoids anti-aliased edge gray blending)
            val strongest = inkPixels.sortedByDescending { it.second }
                .take(max(1, inkPixels.size / 3))
                .map { it.first }
            val r = strongest.map { Color.red(it) }.sorted()[strongest.size / 2]
            val g = strongest.map { Color.green(it) }.sorted()[strongest.size / 2]
            val b = strongest.map { Color.blue(it) }.sorted()[strongest.size / 2]
            // Snap very dark near-black ink to crisp deep black
            if (r < 42 && g < 42 && b < 42) 0xFF111827.toInt() else Color.rgb(r, g, b)
        }

        return bgColor to textColor
    }

    private fun luma(color: Int): Int {
        return (Color.red(color) * 299 + Color.green(color) * 587 + Color.blue(color) * 114) / 1000
    }

    /**
     * Burns all annotations, text additions/in-place replacements, images, signatures, markups, shapes,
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
                val box = page.cropBox ?: page.mediaBox
                val originX = box.lowerLeftX
                val originY = box.lowerLeftY
                val pageW = box.width
                val pageH = box.height

                val directStreamCandidates = pageElements.filterIsInstance<TextElement>()
                    .filter { it.isDirectStreamEdit && !it.originalSourceText.isNullOrBlank() }
                val directEditedIds = if (directStreamCandidates.isNotEmpty()) {
                    rewritePageTextStreamDirect(doc, page, directStreamCandidates)
                } else {
                    emptySet()
                }

                val remainingElements = pageElements.filterNot { it.id in directEditedIds }
                if (remainingElements.isNotEmpty()) {
                    PDPageContentStream(
                        doc,
                        page,
                        PDPageContentStream.AppendMode.APPEND,
                        true,
                        true
                    ).use { cs ->
                        for (el in remainingElements) {
                            when (el) {
                                is TextElement -> drawTextElement(cs, el, originX, originY, pageW, pageH)
                                is ImageElement -> drawImageElement(doc, cs, el, originX, originY, pageW, pageH)
                                is MarkupElement -> drawMarkupElement(cs, el, originX, originY, pageW, pageH)
                                is FreehandElement -> drawFreehandElement(cs, el, originX, originY, pageW, pageH)
                                is ShapeElement -> drawShapeElement(cs, el, originX, originY, pageW, pageH)
                                is StickyNoteElement -> drawStickyNoteElement(cs, el, originX, originY, pageW, pageH)
                            }
                        }
                    }
                }
            }
            doc.save(outputFile)
            doc.numberOfPages
        }
    }

    /**
     * Modifies genuine PDF text objects (`Tj`, `'`, `"`, and `TJ` arrays) directly inside the
     * page content stream rather than drawing opaque rectangles over old text.
     * Returns the set of [TextElement.id] values successfully rewritten in-stream.
     */
    private fun rewritePageTextStreamDirect(
        doc: PDDocument,
        page: PDPage,
        edits: List<TextElement>
    ): Set<String> {
        val replacedIds = mutableSetOf<String>()
        runCatching {
            val parser = PDFStreamParser(page)
            parser.parse()
            val tokens = parser.tokens.toMutableList()
            var modifiedStream = false

            for (edit in edits) {
                val target = edit.originalSourceText?.trim().orEmpty()
                if (target.isEmpty()) continue
                val replacement = sanitizeWinAnsi(edit.text).replace("\n", " ")

                var matchedThisEdit = false
                for (i in tokens.indices) {
                    val token = tokens[i]
                    if (token !is Operator) continue
                    val opName = token.name

                    if ((opName == "Tj" || opName == "'" || opName == "\"") && i > 0) {
                        val prev = tokens[i - 1]
                        if (prev is COSString) {
                            val currentStr = prev.string
                            if (currentStr == target || currentStr.trim() == target) {
                                tokens[i - 1] = COSString(replacement)
                                matchedThisEdit = true
                                modifiedStream = true
                                break
                            } else if (target.length >= 3 && currentStr.contains(target)) {
                                tokens[i - 1] = COSString(currentStr.replaceFirst(target, replacement))
                                matchedThisEdit = true
                                modifiedStream = true
                                break
                            }
                        }
                    } else if (opName == "TJ" && i > 0) {
                        val prev = tokens[i - 1]
                        if (prev is COSArray) {
                            val combined = buildString {
                                for (k in 0 until prev.size()) {
                                    val item = prev.getObject(k)
                                    if (item is COSString) append(item.string)
                                }
                            }
                            if (combined == target || combined.trim() == target) {
                                val newArr = COSArray().apply { add(COSString(replacement)) }
                                tokens[i - 1] = newArr
                                matchedThisEdit = true
                                modifiedStream = true
                                break
                            } else if (target.length >= 3 && combined.contains(target)) {
                                val updated = combined.replaceFirst(target, replacement)
                                val newArr = COSArray().apply { add(COSString(updated)) }
                                tokens[i - 1] = newArr
                                matchedThisEdit = true
                                modifiedStream = true
                                break
                            }
                        }
                    }
                }
                if (matchedThisEdit) {
                    replacedIds.add(edit.id)
                }
            }

            if (modifiedStream) {
                val updatedStream = PDStream(doc)
                updatedStream.createOutputStream().use { out ->
                    val writer = ContentStreamWriter(out)
                    writer.writeTokens(tokens)
                }
                page.setContents(updatedStream)
            }
        }
        return replacedIds
    }

    private fun resolvePdfFont(family: PdfFontStyleFamily, isBold: Boolean, isItalic: Boolean): PDFont {
        return when (family) {
            PdfFontStyleFamily.SANS_SERIF -> when {
                isBold && isItalic -> PDType1Font.HELVETICA_BOLD_OBLIQUE
                isBold -> PDType1Font.HELVETICA_BOLD
                isItalic -> PDType1Font.HELVETICA_OBLIQUE
                else -> PDType1Font.HELVETICA
            }
            PdfFontStyleFamily.SERIF -> when {
                isBold && isItalic -> PDType1Font.TIMES_BOLD_ITALIC
                isBold -> PDType1Font.TIMES_BOLD
                isItalic -> PDType1Font.TIMES_ITALIC
                else -> PDType1Font.TIMES_ROMAN
            }
            PdfFontStyleFamily.MONOSPACE -> when {
                isBold && isItalic -> PDType1Font.COURIER_BOLD_OBLIQUE
                isBold -> PDType1Font.COURIER_BOLD
                isItalic -> PDType1Font.COURIER_OBLIQUE
                else -> PDType1Font.COURIER
            }
        }
    }

    private fun drawTextElement(
        cs: PDPageContentStream,
        el: TextElement,
        originX: Float,
        originY: Float,
        pageW: Float,
        pageH: Float
    ) {
        val px = originX + el.xNorm * pageW
        val topPdfY = originY + (1f - el.yNorm) * pageH
        val font = resolvePdfFont(el.fontFamily, el.isBold, el.isItalic)

        cs.saveGraphicsState()
        if (el.coverBackgroundWhite) {
            val coverW = el.coverWidthNorm * pageW
            val coverH = el.coverHeightNorm * pageH
            val padX = 1.5f
            val padY = 1.2f
            val bg = el.backgroundPatchColorArgb
            cs.setNonStrokingColor(Color.red(bg), Color.green(bg), Color.blue(bg))
            cs.addRect(px - padX, topPdfY - coverH - padY, coverW + padX * 2f, coverH + padY * 2f)
            cs.fill()
        }

        val r = Color.red(el.colorArgb)
        val g = Color.green(el.colorArgb)
        val b = Color.blue(el.colorArgb)
        cs.setNonStrokingColor(r, g, b)

        val safeText = sanitizeWinAnsi(el.text)
        val lines = safeText.split("\n")
        val rad = Math.toRadians(-el.rotationDeg.toDouble())
        val firstBaselineY = topPdfY - el.fontSizePt * 0.84f

        lines.forEachIndexed { i, line ->
            cs.beginText()
            cs.setFont(font, el.fontSizePt)
            val lineY = firstBaselineY - (i * el.fontSizePt * 1.24f)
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
        originX: Float,
        originY: Float,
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
            val px = originX + el.xNorm * pageW
            val py = originY + (1f - el.yNorm) * pageH - drawH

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
        originX: Float,
        originY: Float,
        pageW: Float,
        pageH: Float
    ) {
        val x = originX + el.xNorm * pageW
        val w = el.widthNorm * pageW
        val h = el.heightNorm * pageH
        val y = originY + (1f - el.yNorm) * pageH - h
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
        originX: Float,
        originY: Float,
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
        cs.moveTo(originX + first.first * pageW, originY + (1f - first.second) * pageH)
        for (i in 1 until el.points.size) {
            val pt = el.points[i]
            cs.lineTo(originX + pt.first * pageW, originY + (1f - pt.second) * pageH)
        }
        cs.stroke()
        cs.restoreGraphicsState()
    }

    private fun drawShapeElement(
        cs: PDPageContentStream,
        el: ShapeElement,
        originX: Float,
        originY: Float,
        pageW: Float,
        pageH: Float
    ) {
        val x1 = originX + el.startX * pageW
        val y1 = originY + (1f - el.startY) * pageH
        val x2 = originX + el.endX * pageW
        val y2 = originY + (1f - el.endY) * pageH

        cs.saveGraphicsState()
        cs.setStrokingColor(Color.red(el.colorArgb), Color.green(el.colorArgb), Color.blue(el.colorArgb))
        cs.setLineWidth(el.strokeWidthPt)
        when (el.kind) {
            ShapeKind.RECTANGLE -> {
                val left = min(x1, x2)
                val bottom = min(y1, y2)
                val w = abs(x2 - x1)
                val h = abs(y2 - y1)
                cs.addRect(left, bottom, w, h)
                cs.stroke()
            }
            ShapeKind.CIRCLE -> {
                val cx = (x1 + x2) / 2f
                val cy = (y1 + y2) / 2f
                val rx = abs(x2 - x1) / 2f
                val ry = abs(y2 - y1) / 2f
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
        originX: Float,
        originY: Float,
        pageW: Float,
        pageH: Float
    ) {
        val x = originX + el.xNorm * pageW
        val y = originY + (1f - el.yNorm) * pageH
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
