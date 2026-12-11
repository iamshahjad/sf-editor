package com.example.examanalyzer

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.example.ocr.OcrEngine
import com.example.ocr.OcrLanguage
import com.example.ocr.OcrLineBox
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class ExtractedDocumentResult(
    val text: String,
    val greenCorrectAnswers: Map<Int, String> = emptyMap(),
    val greenHighlightDetectedCount: Int = greenCorrectAnswers.size
)

/**
 * 100% offline multi-format document extractor for Exam Response Sheet Analyzer:
 * 1. Row-sorted PDF coordinate extractor (4pt Y tolerance, X ascending, column join with " | ").
 * 2. Automatic Green-Highlight RGB detector for color-coded PDFs (via PdfRenderer 1.5x Bitmap)
 *    and photographed/screenshot images (via ML Kit OCR line bounding boxes).
 * 3. Rich HTML DOM table & green-style/checkmark extractor.
 */
object ExamDocumentExtractor {

    private const val PDF_ROW_Y_TOLERANCE_PT = 4.0f
    private const val GREEN_SCAN_LEFT_EXTENSION_PX = 40
    private const val GREEN_DELTA_THRESHOLD = 25
    private const val GREEN_MIN_CHANNEL = 80
    private const val GREEN_PIXEL_MIN_HITS = 14
    private const val GREEN_MARK_TOKEN = "[[SF_GREEN_OPT]]"

    private val questionNumberLineRegex = Regex(
        pattern = """(?i)^(?:Q\.?\s*(?:No\.?)?\s*|Question\s*(?:No\.?|Number|#)?\s*[:\-]?\s*)(\d{1,4})(?:[\.\)\:\-\s\|]|$)"""
    )

    private val questionIdOnlyLineRegex = Regex(
        pattern = """(?i)^(?:Question\s*(?:ID|Code)|Q\.?\s*(?:ID|Code))\s*[:\-=\|]\s*([A-Za-z0-9][A-Za-z0-9_\-\./ ]{1,32})"""
    )

    private val explicitCorrectLabelRegex = Regex(
        pattern = """(?i)(?:Correct\s*(?:Answer|Option)|Right\s*(?:Option|Answer)|Official\s*(?:Key|Answer)|Answer\s*Key)\s*[:\-=\|]"""
    )

    private val optionPrefixRegex = Regex(
        pattern = """(?i)^(?:[\[\(]?\s*(?:Option|Opt\.?)\s*([A-Ea-e1-5])\s*[\]\)]?[\.\:\-\)\|\s]|[\(\[]?([A-Ea-e1-5])[\)\]\.:\-]\s+)"""
    )

    private val bareOptionIdRegex = Regex(
        pattern = """(?i)^(?:Option|Opt\.?)\s*([1-5])\s+ID\s*[:\-=\|]"""
    )

    private data class PdfTextSpan(
        val pageIndex: Int,
        val pageWidthPt: Float,
        val pageHeightPt: Float,
        val minX: Float,
        val maxX: Float,
        val baselineY: Float,
        val topY: Float,
        val bottomY: Float,
        val avgCharWidth: Float,
        val text: String
    )

    private data class ExtractedPdfLine(
        val pageIndex: Int,
        val pageWidthPt: Float,
        val pageHeightPt: Float,
        val minX: Float,
        val topY: Float,
        val maxX: Float,
        val bottomY: Float,
        val text: String
    )

    private data class PdfOptionCandidate(
        val questionNumber: Int,
        val optionLetter: String,
        val pageIndex: Int,
        val pageWidthPt: Float,
        val pageHeightPt: Float,
        val minX: Float,
        val topY: Float,
        val maxX: Float,
        val bottomY: Float
    )

    private data class ImageOptionCandidate(
        val questionNumber: Int,
        val optionLetter: String,
        val rect: Rect
    )

    /**
     * Custom PDFTextStripper that collects exact [TextPosition] coordinates per page
     * so we can sort by Y-coordinate (4pt row tolerance) and X-coordinate ascending,
     * preserving tabular rows like "Selected Answer | Option 2" intact on a single line.
     */
    private class RowSortedPdfStripper : PDFTextStripper() {
        val spansByPage = LinkedHashMap<Int, MutableList<PdfTextSpan>>()
        private var currentPageIdx = 0
        private var currentPageWidth = 595f
        private var currentPageHeight = 842f

        init {
            sortByPosition = true
        }

        override fun startPage(page: PDPage) {
            super.startPage(page)
            currentPageIdx = (currentPageNo - 1).coerceAtLeast(0)
            val box = page.cropBox ?: page.mediaBox
            currentPageWidth = box?.width?.takeIf { it > 0f } ?: 595f
            currentPageHeight = box?.height?.takeIf { it > 0f } ?: 842f
        }

        override fun writeString(text: String, textPositions: MutableList<TextPosition>) {
            if (textPositions.isEmpty()) return
            val pageList = spansByPage.getOrPut(currentPageIdx) { ArrayList() }

            val chunk = ArrayList<TextPosition>()
            fun flushChunk() {
                if (chunk.isEmpty()) return
                val sb = StringBuilder(chunk.size)
                var minX = Float.MAX_VALUE
                var maxX = Float.MIN_VALUE
                var sumY = 0f
                var minTopY = Float.MAX_VALUE
                var maxBottomY = Float.MIN_VALUE
                var sumCharW = 0f
                for (tp in chunk) {
                    val ch = tp.unicode ?: continue
                    sb.append(ch)
                    val x = tp.xDirAdj
                    val w = tp.widthDirAdj.coerceAtLeast(1f)
                    val y = tp.yDirAdj
                    val h = tp.heightDir.coerceAtLeast(6f)
                    if (x < minX) minX = x
                    if (x + w > maxX) maxX = x + w
                    sumY += y
                    val top = (y - h).coerceAtLeast(0f)
                    val bot = y + h * 0.25f
                    if (top < minTopY) minTopY = top
                    if (bot > maxBottomY) maxBottomY = bot
                    sumCharW += w
                }
                val content = sb.toString().replace(Regex("\\s+"), " ").trim()
                if (content.isNotEmpty() && minX < Float.MAX_VALUE) {
                    pageList.add(
                        PdfTextSpan(
                            pageIndex = currentPageIdx,
                            pageWidthPt = currentPageWidth,
                            pageHeightPt = currentPageHeight,
                            minX = minX,
                            maxX = maxX,
                            baselineY = sumY / chunk.size,
                            topY = minTopY,
                            bottomY = maxBottomY,
                            avgCharWidth = (sumCharW / chunk.size).coerceIn(3f, 16f),
                            text = content
                        )
                    )
                }
                chunk.clear()
            }

            var prev: TextPosition? = null
            for (tp in textPositions) {
                if (prev != null) {
                    val yJump = abs(tp.yDirAdj - prev.yDirAdj) > PDF_ROW_Y_TOLERANCE_PT
                    val spaceThreshold = max(prev.widthOfSpace * 1.45f, 6.5f)
                    val xGap = tp.xDirAdj - (prev.xDirAdj + prev.widthDirAdj)
                    if (yJump || xGap > spaceThreshold || xGap < -prev.widthDirAdj) {
                        flushChunk()
                    }
                }
                chunk.add(tp)
                prev = tp
            }
            flushChunk()
        }
    }

    /**
     * Extracts row-sorted text from a PDF file and automatically runs the offline RGB
     * Green-Highlight Detector on pages whose questions lack text-based Correct Answer labels.
     * Falls back to page-by-page ML Kit OCR + Green-Highlight detection for scanned image PDFs.
     */
    suspend fun extractPdfWithHighlights(
        pdfFile: File,
        detectGreenHighlights: Boolean = true
    ): ExtractedDocumentResult = withContext(Dispatchers.IO) {
        val extractedLines = extractRowSortedPdfLines(pdfFile)
        val joinedText = extractedLines.joinToString("\n") { it.text }.trim()

        if (joinedText.length >= 25) {
            val greenAnswers = if (detectGreenHighlights) {
                detectGreenOptionsInPdf(pdfFile, extractedLines)
            } else {
                emptyMap()
            }
            ExtractedDocumentResult(
                text = joinedText,
                greenCorrectAnswers = greenAnswers
            )
        } else {
            extractScannedPdfWithOcrAndHighlights(pdfFile, detectGreenHighlights)
        }
    }

    private fun extractRowSortedPdfLines(pdfFile: File): List<ExtractedPdfLine> {
        return runCatching {
            PDDocument.load(pdfFile).use { doc ->
                val stripper = RowSortedPdfStripper()
                stripper.getText(doc)

                val allLines = ArrayList<ExtractedPdfLine>()
                val pageIndices = stripper.spansByPage.keys.sorted()
                for (pageIdx in pageIndices) {
                    val spans = stripper.spansByPage[pageIdx].orEmpty()
                    if (spans.isEmpty()) continue

                    // Sort top-to-bottom (yDirAdj ascending = PDF Y descending), then left-to-right
                    val sortedSpans = spans.sortedWith(compareBy<PdfTextSpan> { it.baselineY }.thenBy { it.minX })

                    val rows = ArrayList<MutableList<PdfTextSpan>>()
                    val rowAvgYs = ArrayList<Float>()

                    for (span in sortedSpans) {
                        var placed = false
                        // Compare against recent rows within 4pt Y-tolerance
                        for (rIdx in rows.lastIndex downTo max(0, rows.lastIndex - 3)) {
                            if (abs(span.baselineY - rowAvgYs[rIdx]) <= PDF_ROW_Y_TOLERANCE_PT) {
                                val row = rows[rIdx]
                                row.add(span)
                                rowAvgYs[rIdx] = (rowAvgYs[rIdx] * (row.size - 1) + span.baselineY) / row.size
                                placed = true
                                break
                            }
                        }
                        if (!placed) {
                            rows.add(mutableListOf(span))
                            rowAvgYs.add(span.baselineY)
                        }
                    }

                    // Order rows top-to-bottom and within each row sort left-to-right by X ascending
                    val orderedRowIndices = rows.indices.sortedBy { rowAvgYs[it] }
                    for (rIdx in orderedRowIndices) {
                        val rowSpans = rows[rIdx].sortedBy { it.minX }
                        if (rowSpans.isEmpty()) continue

                        val rowBuilder = StringBuilder()
                        var prevSpan: PdfTextSpan? = null
                        for (sp in rowSpans) {
                            if (prevSpan != null) {
                                val gap = sp.minX - prevSpan.maxX
                                val colThreshold = max(prevSpan.avgCharWidth * 2.2f, 11f)
                                if (gap > colThreshold) {
                                    rowBuilder.append(" | ")
                                } else {
                                    rowBuilder.append(' ')
                                }
                            }
                            rowBuilder.append(sp.text)
                            prevSpan = sp
                        }

                        val lineText = rowBuilder.toString().replace(Regex("[ \\t]{2,}"), " ").trim()
                        if (lineText.isNotEmpty()) {
                            val first = rowSpans.first()
                            allLines.add(
                                ExtractedPdfLine(
                                    pageIndex = pageIdx,
                                    pageWidthPt = first.pageWidthPt,
                                    pageHeightPt = first.pageHeightPt,
                                    minX = rowSpans.minOf { it.minX },
                                    topY = rowSpans.minOf { it.topY },
                                    maxX = rowSpans.maxOf { it.maxX },
                                    bottomY = rowSpans.maxOf { it.bottomY },
                                    text = lineText
                                )
                            )
                        }
                    }
                }
                allLines
            }
        }.getOrDefault(emptyList())
    }

    /**
     * Identifies option rows belonging to questions that do NOT have an explicit text-based
     * "Correct Answer" label, renders only those PDF pages at 1.5x scale via [PdfRenderer],
     * and inspects RGB pixels inside and 40px to the left of each option bounding box.
     */
    private fun detectGreenOptionsInPdf(
        pdfFile: File,
        lines: List<ExtractedPdfLine>
    ): Map<Int, String> {
        val candidates = ArrayList<PdfOptionCandidate>()
        val questionsWithTextKey = HashSet<Int>()

        var activeQuestionNum: Int? = null
        var seqCounter = 0

        for (line in lines) {
            val text = line.text
            val qNumMatch = questionNumberLineRegex.find(text)
            if (qNumMatch != null) {
                val parsedNum = qNumMatch.groupValues[1].toIntOrNull()
                if (parsedNum != null) {
                    activeQuestionNum = parsedNum
                    seqCounter = max(seqCounter, parsedNum)
                }
            } else if (questionIdOnlyLineRegex.containsMatchIn(text)) {
                if (activeQuestionNum == null) {
                    seqCounter += 1
                    activeQuestionNum = seqCounter
                }
            }

            val qNum = activeQuestionNum ?: continue
            if (explicitCorrectLabelRegex.containsMatchIn(text)) {
                questionsWithTextKey.add(qNum)
                continue
            }

            if (bareOptionIdRegex.containsMatchIn(text)) continue

            val optLetter = extractLeadingOptionLetter(text)
            if (optLetter != null) {
                candidates.add(
                    PdfOptionCandidate(
                        questionNumber = qNum,
                        optionLetter = optLetter,
                        pageIndex = line.pageIndex,
                        pageWidthPt = line.pageWidthPt,
                        pageHeightPt = line.pageHeightPt,
                        minX = line.minX,
                        topY = line.topY,
                        maxX = line.maxX,
                        bottomY = line.bottomY
                    )
                )
            }
        }

        // Only render pages for questions that actually lack a text-based answer key
        val targetCandidates = candidates.filter { it.questionNumber !in questionsWithTextKey }
        if (targetCandidates.isEmpty()) return emptyMap()

        val scoresByQuestion = LinkedHashMap<Int, MutableMap<String, Int>>()
        val candidatesByPage = targetCandidates.groupBy { it.pageIndex }

        runCatching {
            ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    for ((pageIdx, pageCandidates) in candidatesByPage) {
                        if (pageIdx !in 0 until renderer.pageCount) continue
                        renderer.openPage(pageIdx).use { page ->
                            val rawW = (page.width * 1.5f).roundToInt().coerceAtLeast(300)
                            val rawH = (page.height * 1.5f).roundToInt().coerceAtLeast(300)
                            val clampScale = min(1f, 2400f / max(rawW, rawH).toFloat())
                            val bmpW = (rawW * clampScale).roundToInt().coerceAtLeast(240)
                            val bmpH = (rawH * clampScale).roundToInt().coerceAtLeast(240)

                            val bmp = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
                            try {
                                Canvas(bmp).drawColor(Color.WHITE)
                                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                                for (cand in pageCandidates) {
                                    val sx = bmpW / cand.pageWidthPt.coerceAtLeast(1f)
                                    val sy = bmpH / cand.pageHeightPt.coerceAtLeast(1f)
                                    val left = (cand.minX * sx).roundToInt()
                                    val top = (cand.topY * sy).roundToInt()
                                    val right = (cand.maxX * sx).roundToInt()
                                    val bottom = (cand.bottomY * sy).roundToInt()
                                    val greenHits = countGreenPixelsNearRect(bmp, Rect(left, top, right, bottom))
                                    val qMap = scoresByQuestion.getOrPut(cand.questionNumber) { LinkedHashMap() }
                                    qMap[cand.optionLetter] = max(qMap[cand.optionLetter] ?: 0, greenHits)
                                }
                            } finally {
                                if (!bmp.isRecycled) bmp.recycle()
                            }
                        }
                    }
                }
            }
        }

        return pickWinningGreenOptions(scoresByQuestion)
    }

    /**
     * Scanned image-PDF fallback: renders pages via PdfRenderer, extracts row-sorted OCR text
     * via ML Kit, and inspects option bounding boxes for green highlights/ticks before recycling.
     */
    private suspend fun extractScannedPdfWithOcrAndHighlights(
        pdfFile: File,
        detectGreenHighlights: Boolean
    ): ExtractedDocumentResult = withContext(Dispatchers.IO) {
        val textBuilder = StringBuilder()
        val combinedGreen = LinkedHashMap<Int, String>()

        runCatching {
            ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    val count = min(renderer.pageCount, 16)
                    for (i in 0 until count) {
                        renderer.openPage(i).use { page ->
                            val w = 1350
                            val h = (w * (page.height.toFloat() / page.width.coerceAtLeast(1))).roundToInt().coerceAtLeast(240)
                            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                            try {
                                Canvas(bmp).drawColor(Color.WHITE)
                                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                val pageResult = extractImageWithHighlights(bmp, detectGreenHighlights)
                                if (pageResult.text.isNotBlank()) {
                                    if (textBuilder.isNotEmpty()) textBuilder.append("\n")
                                    textBuilder.append(pageResult.text)
                                }
                                pageResult.greenCorrectAnswers.forEach { (qNum, opt) ->
                                    combinedGreen.putIfAbsent(qNum, opt)
                                }
                            } finally {
                                if (!bmp.isRecycled) bmp.recycle()
                            }
                        }
                    }
                }
            }
        }

        ExtractedDocumentResult(
            text = textBuilder.toString().trim(),
            greenCorrectAnswers = combinedGreen
        )
    }

    /**
     * Runs offline ML Kit OCR on an image [Bitmap], groups lines into Y-sorted rows joined by " | ",
     * and inspects RGB pixels inside and 40px left of each option line box for green ticks/highlights.
     */
    suspend fun extractImageWithHighlights(
        bitmap: Bitmap,
        detectGreenHighlights: Boolean = true
    ): ExtractedDocumentResult = withContext(Dispatchers.Default) {
        val ocr = OcrEngine.recognizeBitmap(bitmap, OcrLanguage.ENGLISH_LATIN)
        if (ocr.lines.isEmpty()) {
            return@withContext ExtractedDocumentResult(text = ocr.fullText)
        }

        val sortedBoxes = ocr.lines.sortedWith(compareBy<OcrLineBox> { it.rect.centerY() }.thenBy { it.rect.left })
        val avgH = sortedBoxes.map { it.rect.height().coerceAtLeast(10) }.average().toInt().coerceAtLeast(12)
        val yTol = max(8, (avgH * 0.55f).roundToInt())

        val rows = ArrayList<MutableList<OcrLineBox>>()
        val rowCenterYs = ArrayList<Int>()
        for (box in sortedBoxes) {
            val cy = box.rect.centerY()
            var placed = false
            for (rIdx in rows.lastIndex downTo max(0, rows.lastIndex - 3)) {
                if (abs(cy - rowCenterYs[rIdx]) <= yTol) {
                    val row = rows[rIdx]
                    row.add(box)
                    rowCenterYs[rIdx] = row.map { it.rect.centerY() }.average().roundToInt()
                    placed = true
                    break
                }
            }
            if (!placed) {
                rows.add(mutableListOf(box))
                rowCenterYs.add(cy)
            }
        }

        val lineTexts = ArrayList<String>(rows.size)
        val lineRects = ArrayList<Rect>(rows.size)
        val orderedRowIndices = rows.indices.sortedBy { rowCenterYs[it] }

        for (rIdx in orderedRowIndices) {
            val rowBoxes = rows[rIdx].sortedBy { it.rect.left }
            val sb = StringBuilder()
            var prev: OcrLineBox? = null
            var minL = Int.MAX_VALUE
            var minT = Int.MAX_VALUE
            var maxR = Int.MIN_VALUE
            var maxB = Int.MIN_VALUE

            for (b in rowBoxes) {
                if (prev != null) {
                    val gap = b.rect.left - prev.rect.right
                    if (gap > max(24, avgH)) sb.append(" | ") else sb.append(' ')
                }
                sb.append(b.text.trim())
                minL = min(minL, b.rect.left)
                minT = min(minT, b.rect.top)
                maxR = max(maxR, b.rect.right)
                maxB = max(maxB, b.rect.bottom)
                prev = b
            }
            val joined = sb.toString().replace(Regex("[ \\t]{2,}"), " ").trim()
            if (joined.isNotEmpty()) {
                lineTexts.add(joined)
                lineRects.add(Rect(minL, minT, maxR, maxB))
            }
        }

        val greenAnswers = if (detectGreenHighlights) {
            detectGreenOptionsInBitmap(bitmap, lineTexts, lineRects)
        } else {
            emptyMap()
        }

        ExtractedDocumentResult(
            text = lineTexts.joinToString("\n"),
            greenCorrectAnswers = greenAnswers
        )
    }

    private fun detectGreenOptionsInBitmap(
        bitmap: Bitmap,
        lineTexts: List<String>,
        lineRects: List<Rect>
    ): Map<Int, String> {
        val candidates = ArrayList<ImageOptionCandidate>()
        val questionsWithTextKey = HashSet<Int>()

        var activeQuestionNum: Int? = null
        var seqCounter = 0

        for (i in lineTexts.indices) {
            val text = lineTexts[i]
            val rect = lineRects[i]

            val qNumMatch = questionNumberLineRegex.find(text)
            if (qNumMatch != null) {
                val n = qNumMatch.groupValues[1].toIntOrNull()
                if (n != null) {
                    activeQuestionNum = n
                    seqCounter = max(seqCounter, n)
                }
            } else if (questionIdOnlyLineRegex.containsMatchIn(text)) {
                if (activeQuestionNum == null) {
                    seqCounter += 1
                    activeQuestionNum = seqCounter
                }
            }

            val qNum = activeQuestionNum ?: continue
            if (explicitCorrectLabelRegex.containsMatchIn(text)) {
                questionsWithTextKey.add(qNum)
                continue
            }
            if (bareOptionIdRegex.containsMatchIn(text)) continue

            val optLetter = extractLeadingOptionLetter(text)
            if (optLetter != null) {
                candidates.add(ImageOptionCandidate(qNum, optLetter, rect))
            }
        }

        val target = candidates.filter { it.questionNumber !in questionsWithTextKey }
        if (target.isEmpty()) return emptyMap()

        val scoresByQuestion = LinkedHashMap<Int, MutableMap<String, Int>>()
        for (cand in target) {
            val hits = countGreenPixelsNearRect(bitmap, cand.rect)
            val qMap = scoresByQuestion.getOrPut(cand.questionNumber) { LinkedHashMap() }
            qMap[cand.optionLetter] = max(qMap[cand.optionLetter] ?: 0, hits)
        }
        return pickWinningGreenOptions(scoresByQuestion)
    }

    /**
     * Scans pixel RGB values inside [rect] and up to 40px to its left for green highlight boxes,
     * green borders, or green checkmark/tick icons using `G > R + 25 && G > B + 25`.
     */
    private fun countGreenPixelsNearRect(bitmap: Bitmap, rect: Rect): Int {
        if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) return 0
        val left = (rect.left - GREEN_SCAN_LEFT_EXTENSION_PX).coerceIn(0, bitmap.width - 1)
        val right = (rect.right + 12).coerceIn(left, bitmap.width - 1)
        val top = (rect.top - 6).coerceIn(0, bitmap.height - 1)
        val bottom = (rect.bottom + 6).coerceIn(top, bitmap.height - 1)

        val width = right - left + 1
        val height = bottom - top + 1
        if (width <= 0 || height <= 0) return 0

        val stepX = if (width > 360) 2 else 1
        val stepY = if (height > 80) 2 else 1
        val rowPixels = IntArray(width)
        var greenCount = 0

        var y = top
        while (y <= bottom) {
            bitmap.getPixels(rowPixels, 0, width, left, y, width, 1)
            var x = 0
            while (x < width) {
                val px = rowPixels[x]
                val r = (px shr 16) and 0xFF
                val g = (px shr 8) and 0xFF
                val b = px and 0xFF
                if (g >= GREEN_MIN_CHANNEL && g > r + GREEN_DELTA_THRESHOLD && g > b + GREEN_DELTA_THRESHOLD) {
                    greenCount++
                }
                x += stepX
            }
            y += stepY
        }
        return greenCount
    }

    private fun pickWinningGreenOptions(
        scoresByQuestion: Map<Int, Map<String, Int>>
    ): Map<Int, String> {
        val result = LinkedHashMap<Int, String>()
        for ((qNum, optionScores) in scoresByQuestion) {
            val ranked = optionScores.entries.sortedByDescending { it.value }
            val best = ranked.firstOrNull() ?: continue
            val second = ranked.getOrNull(1)?.value ?: 0
            if (best.value >= GREEN_PIXEL_MIN_HITS && (second < 10 || best.value >= (second * 1.55).roundToInt())) {
                result[qNum] = best.key
            }
        }
        return result
    }

    private fun extractLeadingOptionLetter(lineText: String): String? {
        val trimmed = lineText.trim().trimStart('✔', '✓', '✅', '☑', '●', '○', '•', '►', '»', ' ')
        val m = optionPrefixRegex.find(trimmed) ?: return null
        val raw = m.groupValues[1].ifBlank { m.groupValues[2] }
        val norm = normalizeOptionToken(raw)
        return norm.takeIf { it in setOf("A", "B", "C", "D", "E") }
    }

    /**
     * Parses saved webpage HTML (.html/.htm) exam response sheets & answer keys directly:
     * - Preserves DOM table rows & columns using " | " delimiters.
     * - Detects CSS green classes, inline green text/background colors (`color:green`, `#hex`, `rgb(...)`),
     *   green tick images (`<img src="...tick...">`), and checkmarks (`✔`/`✓`/`✅`).
     * - Injects synthetic "Correct Answer | Option X" hints for color-coded options when no text key is present.
     */
    fun extractHtmlWithGreenHints(rawHtml: String): String {
        // 1. Inspect <style> blocks for CSS class names styled with green text/background
        val greenCssClasses = HashSet<String>()
        val styleBlockRegex = Regex("(?is)<style[^>]*>(.*?)</style>")
        val cssRuleRegex = Regex("""\.([A-Za-z0-9_\-]+)\s*\{([^}]*)\}""")
        styleBlockRegex.findAll(rawHtml).forEach { styleMatch ->
            cssRuleRegex.findAll(styleMatch.groupValues[1]).forEach { ruleMatch ->
                if (containsGreenCssDeclaration(ruleMatch.groupValues[2])) {
                    greenCssClasses.add(ruleMatch.groupValues[1].lowercase(Locale.US))
                }
            }
        }

        // 2. Remove scripts & styles
        var html = rawHtml
            .replace(Regex("(?is)<script.*?</script>"), " ")
            .replace(Regex("(?is)<style.*?</style>"), " ")

        // 3. Convert green checkmark/tick images (e.g. TCS iON tick.png) into green marker tokens
        html = Regex("(?is)<img\\b([^>]*)/?>").replace(html) { m ->
            val attrs = m.groupValues[1].lowercase(Locale.US)
            if (attrs.contains("tick") || attrs.contains("right") || attrs.contains("correct") ||
                attrs.contains("check") || attrs.contains("green")
            ) {
                " $GREEN_MARK_TOKEN "
            } else {
                " "
            }
        }

        // 4. Tag elements styled with green text/background or green/correct CSS classes
        val containerTagRegex = Regex("(?is)<(tr|td|th|div|span|p|li|label|font|b|strong)\\b([^>]*)>")
        html = containerTagRegex.replace(html) { m ->
            val tag = m.groupValues[1].lowercase(Locale.US)
            val attrs = m.groupValues[2]
            val prefix = when (tag) {
                "tr", "div", "p", "li" -> "\n"
                else -> ""
            }
            val marker = if (hasGreenTagAttributes(attrs, greenCssClasses)) " $GREEN_MARK_TOKEN " else ""
            "$prefix$marker"
        }

        // 5. Preserve table cell boundaries with " | " and row/block boundaries with "\n"
        html = html
            .replace(Regex("(?i)</(?:td|th)>"), " | ")
            .replace(Regex("(?i)<br\\s*/?>"), "\n")
            .replace(Regex("(?i)</(?:tr|div|p|li|h[1-6]|table|section|article)>"), "\n")
            .replace(Regex("<[^>]+>"), " ")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&#10004;", " ✔ ")
            .replace("&#10003;", " ✓ ")
            .replace("&#x2714;", " ✔ ")
            .replace("&#x2713;", " ✓ ")
            .replace(Regex("[ \\t]+"), " ")

        val rawLines = html.lines()
            .map { it.trim().trim('|').trim() }
            .filter { it.isNotEmpty() }

        // 6. Convert green-marked option lines per question into explicit "Correct Answer | Option X" hints
        val output = ArrayList<String>(rawLines.size + 32)
        var pendingGreenOption: String? = null
        var sawExplicitCorrectInBlock = false
        var optionSeqInBlock = 0

        fun flushGreenHintIfNeeded() {
            if (!sawExplicitCorrectInBlock && pendingGreenOption != null) {
                output.add("Correct Answer | $pendingGreenOption")
            }
            pendingGreenOption = null
            sawExplicitCorrectInBlock = false
            optionSeqInBlock = 0
        }

        for (rawLine in rawLines) {
            val isGreen = rawLine.contains(GREEN_MARK_TOKEN) ||
                rawLine.contains('✔') ||
                rawLine.contains('✓') ||
                rawLine.contains('✅') ||
                rawLine.contains('☑')

            val cleanLine = rawLine
                .replace(GREEN_MARK_TOKEN, " ")
                .replace(Regex("[ \\t]{2,}"), " ")
                .replace(Regex("\\|\\s*\\|"), "|")
                .trim()
                .trim('|')
                .trim()

            if (cleanLine.isEmpty()) continue

            if (questionNumberLineRegex.containsMatchIn(cleanLine) ||
                (questionIdOnlyLineRegex.containsMatchIn(cleanLine) && (optionSeqInBlock > 0 || sawExplicitCorrectInBlock))
            ) {
                flushGreenHintIfNeeded()
            }

            if (explicitCorrectLabelRegex.containsMatchIn(cleanLine)) {
                sawExplicitCorrectInBlock = true
            }

            val leadingOpt = if (!bareOptionIdRegex.containsMatchIn(cleanLine)) {
                extractLeadingOptionLetter(cleanLine)
            } else {
                null
            }
            if (leadingOpt != null) {
                optionSeqInBlock++
                if (isGreen && pendingGreenOption == null) {
                    pendingGreenOption = leadingOpt
                }
            } else if (isGreen && pendingGreenOption == null && optionSeqInBlock in 1..4) {
                // Some TCS iON HTML tables place a green checkmark on the adjacent cell/line of an option
                val mapped = listOf("A", "B", "C", "D", "E").getOrNull(optionSeqInBlock - 1)
                if (mapped != null && !cleanLine.contains("Selected", true) && !cleanLine.contains("Chosen", true)) {
                    pendingGreenOption = mapped
                }
            }

            output.add(cleanLine)
        }
        flushGreenHintIfNeeded()

        return output.joinToString("\n")
    }

    private fun hasGreenTagAttributes(attrs: String, greenCssClasses: Set<String>): Boolean {
        if (attrs.isBlank()) return false
        val lower = attrs.lowercase(Locale.US)

        // Inline style / color / bgcolor attributes
        if (containsGreenCssDeclaration(lower)) return true

        // CSS class heuristics
        val classMatch = Regex("""class\s*=\s*["']([^"']+)["']""").find(lower)
        if (classMatch != null) {
            val classes = classMatch.groupValues[1].split(Regex("\\s+")).filter { it.isNotEmpty() }
            for (cls in classes) {
                if (cls in greenCssClasses ||
                    cls.contains("rightans") ||
                    cls.contains("right-ans") ||
                    cls.contains("right_ans") ||
                    cls.contains("correct") ||
                    cls.contains("green") ||
                    cls == "tick" ||
                    cls.contains("ans-right")
                ) {
                    if (!cls.contains("incorrect") && !cls.contains("wrong") && !cls.contains("not-correct")) {
                        return true
                    }
                }
            }
        }
        return false
    }

    private fun containsGreenCssDeclaration(cssText: String): Boolean {
        val lower = cssText.lowercase(Locale.US)
        if (Regex("""(?:color|background(?:-color)?|bgcolor|border(?:-color)?)\s*[:=]\s*["']?\s*(?:dark|forest|lime|medium|sea|spring)?green\b""").containsMatchIn(lower)) {
            return true
        }
        // Hex colors (#RRGGBB or #RGB) inside color/background/bgcolor
        val hexRegex = Regex("""(?:color|background(?:-color)?|bgcolor|border(?:-color)?)\s*[:=]\s*["']?[^;\"']*#([0-9a-f]{3}|[0-9a-f]{6})\b""")
        hexRegex.findAll(lower).forEach { m ->
            val hex = m.groupValues[1]
            val (r, g, b) = parseHexRgb(hex)
            if (g >= GREEN_MIN_CHANNEL && g > r + GREEN_DELTA_THRESHOLD && g > b + GREEN_DELTA_THRESHOLD) {
                return true
            }
        }
        // rgb(r, g, b) or rgba(r, g, b, a)
        val rgbRegex = Regex("""rgba?\(\s*(\d{1,3})\s*,\s*(\d{1,3})\s*,\s*(\d{1,3})""")
        rgbRegex.findAll(lower).forEach { m ->
            val r = m.groupValues[1].toIntOrNull() ?: 0
            val g = m.groupValues[2].toIntOrNull() ?: 0
            val b = m.groupValues[3].toIntOrNull() ?: 0
            if (g >= GREEN_MIN_CHANNEL && g > r + GREEN_DELTA_THRESHOLD && g > b + GREEN_DELTA_THRESHOLD) {
                return true
            }
        }
        return false
    }

    private fun parseHexRgb(hex: String): Triple<Int, Int, Int> {
        return if (hex.length == 3) {
            val r = (hex[0].toString() + hex[0]).toInt(16)
            val g = (hex[1].toString() + hex[1]).toInt(16)
            val b = (hex[2].toString() + hex[2]).toInt(16)
            Triple(r, g, b)
        } else {
            val r = hex.substring(0, 2).toInt(16)
            val g = hex.substring(2, 4).toInt(16)
            val b = hex.substring(4, 6).toInt(16)
            Triple(r, g, b)
        }
    }
}
