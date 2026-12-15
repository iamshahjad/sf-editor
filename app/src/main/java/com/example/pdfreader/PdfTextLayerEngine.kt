package com.example.pdfreader

import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.io.StringWriter
import java.text.BreakIterator
import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Normalized rectangle in [0f..1f] page coordinates (top-left origin).
 */
data class PdfNormalizedRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f
}

/**
 * Character-level normalized bounding box used for exact sub-word search highlighting.
 */
data class PdfCharBox(
    val char: Char,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
)

/**
 * Single word / token on a PDF page with normalized bounding box and reading-order metadata.
 */
data class PdfTextWord(
    val text: String,
    val rect: PdfNormalizedRect,
    val charBoxes: List<PdfCharBox>,
    val lineIndex: Int,
    val wordIndex: Int
)

/**
 * Cached selectable/searchable text layer for a single PDF page.
 */
data class PdfPageTextLayer(
    val pageIndex: Int,
    val words: List<PdfTextWord>,
    val fullText: String,
    val isFromOcr: Boolean
)

/**
 * Single matched search occurrence on a specific page with exact highlight boxes.
 */
data class PdfSearchOccurrence(
    val occurrenceIndex: Int,
    val pageIndex: Int,
    val matchedText: String,
    val snippet: String,
    val rects: List<PdfNormalizedRect>,
    val focusX: Float,
    val focusY: Float
)

/**
 * Per-page aggregated match count for compact page-match chips (e.g., "P.1 (2)").
 */
data class PdfPageMatchSummary(
    val pageIndex: Int,
    val matchCount: Int,
    val firstOccurrenceIndex: Int,
    val snippet: String
)

/**
 * Full multi-page search output across all pages of a PDF document.
 */
data class PdfMultiPageSearchResult(
    val query: String,
    val occurrences: List<PdfSearchOccurrence>,
    val pageSummaries: List<PdfPageMatchSummary>
)

/**
 * Extracts exact normalized word/character bounding boxes from PDF pages using PDFBox,
 * with automatic offline ML Kit OCR fallback (Latin + Devanagari) for scanned image pages.
 * Also handles clean UTF-8 / Devanagari normalization and full multi-page substring search.
 */
object PdfTextLayerEngine {

    private val devanagariLeadingShortIRegex =
        Regex("(^|[^\\u0915-\\u0939\\u0958-\\u095F\\u094D])\\u093F((?:[\\u0915-\\u0939\\u0958-\\u095F]\\u094D)*[\\u0915-\\u0939\\u0958-\\u095F]\\u093C?)")

    private val devanagariRangeRegex = Regex("[\\u0900-\\u097F]")

    /**
     * Normalizes extracted PDF text to clean UTF-8 NFC and repairs common legacy visual-order
     * Devanagari short-i (ि) matra reversals without altering valid Unicode text.
     */
    fun normalizeDisplayText(raw: String): String {
        if (raw.isEmpty()) return ""
        val cleaned = buildString(raw.length) {
            for (ch in raw) {
                when {
                    ch == '\u00A0' || ch == '\t' -> append(' ')
                    ch == '\n' || ch == '\r' -> append('\n')
                    ch.code < 0x20 || ch == '\uFEFF' -> Unit
                    else -> append(ch)
                }
            }
        }
        val fixedMatra = if (devanagariRangeRegex.containsMatchIn(cleaned)) {
            devanagariLeadingShortIRegex.replace(cleaned, "$1$2\u093F")
        } else {
            cleaned
        }
        return Normalizer.normalize(fixedMatra, Normalizer.Form.NFC)
    }

    /**
     * Extracts a clean snippet around [matchStart..matchEnd] snapped to Unicode grapheme cluster
     * boundaries so Devanagari characters and combining matras are never sliced mid-cluster.
     */
    fun buildSafeSnippet(
        text: String,
        matchStart: Int,
        matchEnd: Int,
        contextBefore: Int = 24,
        contextAfter: Int = 40
    ): String {
        if (text.isEmpty()) return ""
        val safeStartRaw = (matchStart - contextBefore).coerceIn(0, text.length)
        val safeEndRaw = (matchEnd + contextAfter).coerceIn(safeStartRaw, text.length)

        val iterator = BreakIterator.getCharacterInstance(Locale.getDefault())
        iterator.setText(text)

        val startBoundary = if (safeStartRaw <= 0) {
            0
        } else if (iterator.isBoundary(safeStartRaw)) {
            safeStartRaw
        } else {
            iterator.preceding(safeStartRaw).takeIf { it != BreakIterator.DONE } ?: safeStartRaw
        }

        val endBoundary = if (safeEndRaw >= text.length) {
            text.length
        } else if (iterator.isBoundary(safeEndRaw)) {
            safeEndRaw
        } else {
            iterator.following(safeEndRaw).takeIf { it != BreakIterator.DONE } ?: safeEndRaw
        }

        val body = text.substring(startBoundary.coerceIn(0, text.length), endBoundary.coerceIn(startBoundary, text.length))
            .replace('\n', ' ')
            .replace(Regex("\\s+"), " ")
            .trim()

        val prefix = if (startBoundary > 0) "…" else ""
        val suffix = if (endBoundary < text.length) "…" else ""
        return "$prefix$body$suffix"
    }

    /**
     * Builds readable multi-line text from a range of selected [PdfTextWord]s.
     */
    fun buildSelectedText(words: List<PdfTextWord>, startIdx: Int, endIdx: Int): String {
        if (words.isEmpty()) return ""
        val from = min(startIdx, endIdx).coerceIn(0, words.lastIndex)
        val to = max(startIdx, endIdx).coerceIn(0, words.lastIndex)
        return buildString {
            var prevLine = -1
            for (i in from..to) {
                val w = words[i]
                if (i > from) {
                    if (w.lineIndex != prevLine) append('\n') else append(' ')
                }
                append(w.text)
                prevLine = w.lineIndex
            }
        }.trim()
    }

    /**
     * Merges selected word rectangles on the same line into continuous highlight rects.
     */
    fun mergeSelectionRects(words: List<PdfTextWord>, startIdx: Int, endIdx: Int): List<PdfNormalizedRect> {
        if (words.isEmpty()) return emptyList()
        val from = min(startIdx, endIdx).coerceIn(0, words.lastIndex)
        val to = max(startIdx, endIdx).coerceIn(0, words.lastIndex)
        return mergeRectsByLine((from..to).map { words[it].lineIndex to words[it].rect })
    }

    /**
     * Finds the nearest word index for a normalized (nx, ny) touch coordinate on the page.
     * When [strictTolerance] is true (initial long-press), requires proximity to actual text;
     * when false (active drag selection), always resolves to the closest reading-order word.
     */
    fun hitTestWordIndex(
        words: List<PdfTextWord>,
        nx: Float,
        ny: Float,
        strictTolerance: Boolean
    ): Int {
        if (words.isEmpty()) return -1

        // 1. Direct hit inside a word box (with slight padding for small glyphs)
        val padX = 0.008f
        val padY = 0.008f
        for (i in words.indices) {
            val r = words[i].rect
            if (nx in (r.left - padX)..(r.right + padX) && ny in (r.top - padY)..(r.bottom + padY)) {
                return i
            }
        }

        // 2. Nearest word weighted more heavily on vertical (line) distance for natural sentence dragging
        var bestIdx = -1
        var bestScore = Float.MAX_VALUE
        for (i in words.indices) {
            val r = words[i].rect
            val dx = when {
                nx < r.left -> r.left - nx
                nx > r.right -> nx - r.right
                else -> 0f
            }
            val dy = when {
                ny < r.top -> r.top - ny
                ny > r.bottom -> ny - r.bottom
                else -> 0f
            }
            val score = dx * dx + (dy * 2.4f) * (dy * 2.4f)
            if (score < bestScore) {
                bestScore = score
                bestIdx = i
            }
        }

        if (strictTolerance && bestIdx >= 0) {
            val r = words[bestIdx].rect
            val dx = when {
                nx < r.left -> r.left - nx
                nx > r.right -> nx - r.right
                else -> 0f
            }
            val dy = when {
                ny < r.top -> r.top - ny
                ny > r.bottom -> ny - r.bottom
                else -> 0f
            }
            if (dx > 0.08f || dy > 0.06f) return -1
        }
        return bestIdx
    }

    /**
     * Extracts embedded PDF text words + exact normalized bounding boxes for a single page
     * from an already-loaded [PDDocument].
     */
    fun extractEmbeddedPageFromDocument(doc: PDDocument, pageIndex: Int): PdfPageTextLayer {
        if (pageIndex !in 0 until doc.numberOfPages) {
            return PdfPageTextLayer(pageIndex, emptyList(), "", isFromOcr = false)
        }
        val extractor = CoordinateWordStripper(pageIndex)
        extractor.sortByPosition = true
        extractor.startPage = pageIndex + 1
        extractor.endPage = pageIndex + 1
        runCatching {
            extractor.writeText(doc, StringWriter())
        }
        val words = extractor.buildWords()
        val fullText = buildSelectedText(words, 0, words.lastIndex)
        return PdfPageTextLayer(
            pageIndex = pageIndex,
            words = words,
            fullText = fullText,
            isFromOcr = false
        )
    }

    /**
     * Extracts embedded text for a single page by opening the PDF file safely on IO dispatcher.
     */
    suspend fun extractEmbeddedPage(file: File, password: String, pageIndex: Int): PdfPageTextLayer =
        withContext(Dispatchers.IO) {
            if (!file.exists()) {
                return@withContext PdfPageTextLayer(pageIndex, emptyList(), "", isFromOcr = false)
            }
            runCatching {
                PDDocument.load(file, password).use { doc ->
                    extractEmbeddedPageFromDocument(doc, pageIndex)
                }
            }.getOrElse {
                PdfPageTextLayer(pageIndex, emptyList(), "", isFromOcr = false)
            }
        }

    /**
     * Offline ML Kit OCR fallback for scanned / image-only PDF pages with no embedded text layer.
     * Supports Latin + Devanagari (Hindi) scripts completely offline.
     */
    suspend fun extractOcrPageLayer(
        engine: PdfRendererEngine,
        pageIndex: Int,
        preferDevanagari: Boolean = false
    ): PdfPageTextLayer = withContext(Dispatchers.Default) {
        val bitmap = engine.renderPage(pageIndex, targetWidthPx = 1200)
            ?: return@withContext PdfPageTextLayer(pageIndex, emptyList(), "", isFromOcr = true)

        val imgW = bitmap.width.coerceAtLeast(1).toFloat()
        val imgH = bitmap.height.coerceAtLeast(1).toFloat()
        val inputImage = InputImage.fromBitmap(bitmap, 0)

        val recognized = runCatching {
            if (preferDevanagari) {
                val devClient = TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())
                try {
                    devClient.process(inputImage).await()
                } finally {
                    devClient.close()
                }
            } else {
                val latinClient = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                val latinRes = try {
                    latinClient.process(inputImage).await()
                } finally {
                    latinClient.close()
                }
                if (latinRes.text.trim().length >= 3) {
                    latinRes
                } else {
                    val devClient = TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())
                    try {
                        devClient.process(inputImage).await()
                    } finally {
                        devClient.close()
                    }
                }
            }
        }.getOrNull() ?: return@withContext PdfPageTextLayer(pageIndex, emptyList(), "", isFromOcr = true)

        data class RawOcrWord(val text: String, val rect: PdfNormalizedRect)
        val rawWords = mutableListOf<RawOcrWord>()
        for (block in recognized.textBlocks) {
            for (line in block.lines) {
                val elements = line.elements
                if (elements.isNotEmpty()) {
                    for (el in elements) {
                        val box = el.boundingBox ?: continue
                        val normalizedWord = normalizeDisplayText(el.text).trim()
                        if (normalizedWord.isEmpty()) continue
                        rawWords.add(
                            RawOcrWord(
                                text = normalizedWord,
                                rect = PdfNormalizedRect(
                                    left = (box.left / imgW).coerceIn(0f, 1f),
                                    top = (box.top / imgH).coerceIn(0f, 1f),
                                    right = (box.right / imgW).coerceIn(0f, 1f),
                                    bottom = (box.bottom / imgH).coerceIn(0f, 1f)
                                )
                            )
                        )
                    }
                } else {
                    val box = line.boundingBox ?: continue
                    val normalizedLine = normalizeDisplayText(line.text).trim()
                    if (normalizedLine.isEmpty()) continue
                    rawWords.add(
                        RawOcrWord(
                            text = normalizedLine,
                            rect = PdfNormalizedRect(
                                left = (box.left / imgW).coerceIn(0f, 1f),
                                top = (box.top / imgH).coerceIn(0f, 1f),
                                right = (box.right / imgW).coerceIn(0f, 1f),
                                bottom = (box.bottom / imgH).coerceIn(0f, 1f)
                            )
                        )
                    )
                }
            }
        }

        if (rawWords.isEmpty()) {
            return@withContext PdfPageTextLayer(pageIndex, emptyList(), "", isFromOcr = true)
        }

        // Sort OCR words into clean top-to-bottom reading lines, then left-to-right
        val sortedByY = rawWords.sortedBy { it.rect.centerY }
        val groupedLines = mutableListOf<MutableList<RawOcrWord>>()
        for (rw in sortedByY) {
            val targetLine = groupedLines.lastOrNull()?.takeIf { line ->
                val ref = line.first().rect
                val threshold = max(ref.height, rw.rect.height).coerceAtLeast(0.012f) * 0.6f
                abs(rw.rect.centerY - ref.centerY) <= threshold
            }
            if (targetLine != null) {
                targetLine.add(rw)
            } else {
                groupedLines.add(mutableListOf(rw))
            }
        }

        val words = mutableListOf<PdfTextWord>()
        var wordCounter = 0
        groupedLines.forEachIndexed { lineIdx, lineWords ->
            lineWords.sortBy { it.rect.left }
            for (rw in lineWords) {
                val len = rw.text.length.coerceAtLeast(1)
                val step = rw.rect.width / len
                val charBoxes = rw.text.mapIndexed { idx, ch ->
                    PdfCharBox(
                        char = ch,
                        left = (rw.rect.left + idx * step).coerceIn(0f, 1f),
                        top = rw.rect.top,
                        right = (rw.rect.left + (idx + 1) * step).coerceIn(0f, 1f),
                        bottom = rw.rect.bottom
                    )
                }
                words.add(
                    PdfTextWord(
                        text = rw.text,
                        rect = rw.rect,
                        charBoxes = charBoxes,
                        lineIndex = lineIdx,
                        wordIndex = wordCounter++
                    )
                )
            }
        }

        val fullText = buildSelectedText(words, 0, words.lastIndex)
        PdfPageTextLayer(
            pageIndex = pageIndex,
            words = words,
            fullText = fullText,
            isFromOcr = true
        )
    }

    /**
     * Searches a single [PdfPageTextLayer] for all occurrences of [normalizedQuery] (case-insensitive)
     * and computes exact normalized highlight rectangles (including sub-word and multi-word spans).
     */
    fun findOccurrencesInPage(
        layer: PdfPageTextLayer,
        normalizedQuery: String,
        startingOccurrenceIndex: Int
    ): List<PdfSearchOccurrence> {
        if (layer.words.isEmpty() || normalizedQuery.isBlank()) return emptyList()

        // Build flat searchable text along with exact mapping back to (wordIndex, charIndex)
        // Separators between words map to (-1, -1)
        val flatChars = StringBuilder()
        val wordIdxMap = ArrayList<Int>()
        val charIdxMap = ArrayList<Int>()

        for (wIdx in layer.words.indices) {
            val w = layer.words[wIdx]
            if (wIdx > 0) {
                flatChars.append(' ')
                wordIdxMap.add(-1)
                charIdxMap.add(-1)
            }
            for (cIdx in w.text.indices) {
                flatChars.append(w.text[cIdx])
                wordIdxMap.add(wIdx)
                charIdxMap.add(cIdx)
            }
        }

        val displayFlat = flatChars.toString()
        val lowerFlat = displayFlat.lowercase(Locale.ROOT)
        val lowerQuery = normalizedQuery.lowercase(Locale.ROOT).replace(Regex("\\s+"), " ").trim()
        if (lowerQuery.isEmpty()) return emptyList()

        val occurrences = mutableListOf<PdfSearchOccurrence>()
        var searchFrom = 0
        var nextOccIndex = startingOccurrenceIndex

        while (searchFrom <= lowerFlat.length - lowerQuery.length) {
            val foundAt = lowerFlat.indexOf(lowerQuery, searchFrom)
            if (foundAt < 0) break
            val foundEnd = foundAt + lowerQuery.length

            // Collect exact bounding rectangles for every word slice touched by [foundAt, foundEnd)
            val spanRectsByLine = mutableListOf<Pair<Int, PdfNormalizedRect>>()
            var cursor = foundAt
            while (cursor < foundEnd) {
                val wIdx = wordIdxMap[cursor]
                if (wIdx < 0) {
                    cursor++
                    continue
                }
                val startChar = charIdxMap[cursor]
                var endChar = startChar
                while (cursor + 1 < foundEnd && wordIdxMap[cursor + 1] == wIdx) {
                    cursor++
                    endChar = charIdxMap[cursor]
                }
                val word = layer.words[wIdx]
                val subRect = computeWordSliceRect(word, startChar, endChar)
                spanRectsByLine.add(word.lineIndex to subRect)
                cursor++
            }

            val mergedRects = mergeRectsByLine(spanRectsByLine)
            if (mergedRects.isNotEmpty()) {
                val firstRect = mergedRects.first()
                val snippet = buildSafeSnippet(displayFlat, foundAt, foundEnd)
                val matchedText = displayFlat.substring(foundAt, foundEnd.coerceAtMost(displayFlat.length))
                occurrences.add(
                    PdfSearchOccurrence(
                        occurrenceIndex = nextOccIndex++,
                        pageIndex = layer.pageIndex,
                        matchedText = matchedText,
                        snippet = snippet,
                        rects = mergedRects,
                        focusX = firstRect.centerX,
                        focusY = firstRect.centerY
                    )
                )
            }

            searchFrom = foundAt + lowerQuery.length.coerceAtLeast(1)
        }

        return occurrences
    }

    private fun computeWordSliceRect(
        word: PdfTextWord,
        startChar: Int,
        endChar: Int
    ): PdfNormalizedRect {
        val len = word.text.length
        if (len <= 0 || (startChar <= 0 && endChar >= len - 1)) {
            return word.rect
        }
        val safeStart = startChar.coerceIn(0, len - 1)
        val safeEnd = endChar.coerceIn(safeStart, len - 1)

        if (word.charBoxes.size == len) {
            var minL = 1f
            var minT = 1f
            var maxR = 0f
            var maxB = 0f
            for (i in safeStart..safeEnd) {
                val cb = word.charBoxes[i]
                if (cb.left < minL) minL = cb.left
                if (cb.top < minT) minT = cb.top
                if (cb.right > maxR) maxR = cb.right
                if (cb.bottom > maxB) maxB = cb.bottom
            }
            if (maxR > minL && maxB > minT) {
                return PdfNormalizedRect(minL, minT, maxR, maxB)
            }
        }

        // Proportional fallback if Unicode normalization changed glyph count vs char count
        val startFrac = safeStart.toFloat() / len.toFloat()
        val endFrac = (safeEnd + 1).toFloat() / len.toFloat()
        val w = word.rect.width
        return PdfNormalizedRect(
            left = (word.rect.left + w * startFrac).coerceIn(0f, 1f),
            top = word.rect.top,
            right = (word.rect.left + w * endFrac).coerceIn(0f, 1f),
            bottom = word.rect.bottom
        )
    }

    private fun mergeRectsByLine(items: List<Pair<Int, PdfNormalizedRect>>): List<PdfNormalizedRect> {
        if (items.isEmpty()) return emptyList()
        val result = mutableListOf<PdfNormalizedRect>()
        var currentLine = items.first().first
        var cur = items.first().second

        for (i in 1 until items.size) {
            val (lineIdx, rect) = items[i]
            val sameVisualLine = lineIdx == currentLine &&
                abs(rect.centerY - cur.centerY) <= max(cur.height, rect.height).coerceAtLeast(0.01f) * 0.85f &&
                rect.left <= cur.right + 0.08f
            if (sameVisualLine) {
                cur = PdfNormalizedRect(
                    left = min(cur.left, rect.left),
                    top = min(cur.top, rect.top),
                    right = max(cur.right, rect.right),
                    bottom = max(cur.bottom, rect.bottom)
                )
            } else {
                result.add(cur)
                currentLine = lineIdx
                cur = rect
            }
        }
        result.add(cur)
        return result
    }

    fun containsDevanagari(text: String): Boolean = devanagariRangeRegex.containsMatchIn(text)

    /**
     * Custom PDFBox stripper that collects glyph [TextPosition] coordinates per page
     * and groups them into reading-order [PdfTextWord]s with normalized [0f..1f] rects.
     */
    private class CoordinateWordStripper(private val pageIndex: Int) : PDFTextStripper() {

        private data class GlyphEntry(
            val unicode: String,
            val left: Float,
            val top: Float,
            val right: Float,
            val bottom: Float,
            val baselineY: Float,
            val height: Float,
            val width: Float
        )

        private val linesOfGlyphs = mutableListOf<MutableList<GlyphEntry>>()

        override fun writeString(text: String?, textPositions: MutableList<TextPosition>?) {
            if (textPositions.isNullOrEmpty()) return
            val lineEntries = mutableListOf<GlyphEntry>()

            for (tp in textPositions) {
                val u = tp.unicode ?: continue
                if (u.isEmpty()) continue
                val pageW = tp.pageWidth.takeIf { it > 0f } ?: continue
                val pageH = tp.pageHeight.takeIf { it > 0f } ?: continue

                val x = tp.xDirAdj
                val w = tp.widthDirAdj.coerceAtLeast(0f)
                val baseline = tp.yDirAdj
                val rawH = max(tp.heightDir, tp.fontSizeInPt * 0.72f).coerceAtLeast(4f)

                val leftNorm = (x / pageW).coerceIn(0f, 1f)
                val rightNorm = ((x + w) / pageW).coerceIn(leftNorm, 1f)
                val topNorm = ((baseline - rawH * 0.92f) / pageH).coerceIn(0f, 1f)
                val bottomNorm = ((baseline + rawH * 0.24f) / pageH).coerceIn(topNorm, 1f)

                lineEntries.add(
                    GlyphEntry(
                        unicode = u,
                        left = leftNorm,
                        top = topNorm,
                        right = rightNorm,
                        bottom = bottomNorm,
                        baselineY = (baseline / pageH).coerceIn(0f, 1f),
                        height = (bottomNorm - topNorm).coerceAtLeast(0.004f),
                        width = (rightNorm - leftNorm).coerceAtLeast(0f)
                    )
                )
            }

            if (lineEntries.isNotEmpty()) {
                // Append to current line if baseline matches, otherwise start a new line
                val lastLine = linesOfGlyphs.lastOrNull()
                val lastGlyph = lastLine?.lastOrNull()
                val firstGlyph = lineEntries.first()
                val sameLine = lastGlyph != null &&
                    abs(firstGlyph.baselineY - lastGlyph.baselineY) <=
                    max(lastGlyph.height, firstGlyph.height) * 0.55f

                if (sameLine && lastLine != null) {
                    lastLine.addAll(lineEntries)
                } else {
                    linesOfGlyphs.add(lineEntries)
                }
            }
        }

        fun buildWords(): List<PdfTextWord> {
            val result = mutableListOf<PdfTextWord>()
            var wordCounter = 0

            linesOfGlyphs.forEachIndexed { lineIdx, glyphs ->
                val rawBuffer = StringBuilder()
                val charBoxes = mutableListOf<PdfCharBox>()
                var minL = 1f
                var minT = 1f
                var maxR = 0f
                var maxB = 0f

                fun flushWord() {
                    if (rawBuffer.isEmpty()) return
                    val normalized = normalizeDisplayText(rawBuffer.toString()).trim()
                    if (normalized.isNotEmpty() && maxR > minL && maxB > minT) {
                        val boxesCopy = if (charBoxes.size == normalized.length) {
                            charBoxes.toList()
                        } else {
                            emptyList()
                        }
                        result.add(
                            PdfTextWord(
                                text = normalized,
                                rect = PdfNormalizedRect(minL, minT, maxR, maxB),
                                charBoxes = boxesCopy,
                                lineIndex = lineIdx,
                                wordIndex = wordCounter++
                            )
                        )
                    }
                    rawBuffer.setLength(0)
                    charBoxes.clear()
                    minL = 1f
                    minT = 1f
                    maxR = 0f
                    maxB = 0f
                }

                var prevGlyph: GlyphEntry? = null
                for (g in glyphs) {
                    val isSpace = g.unicode.all { it.isWhitespace() || it == '\u00A0' }
                    if (isSpace) {
                        flushWord()
                        prevGlyph = null
                        continue
                    }

                    // Split words on clear horizontal gap (e.g., columns or implicit word space)
                    val prev = prevGlyph
                    if (prev != null) {
                        val gap = g.left - prev.right
                        val avgCharW = max(prev.width, g.width).coerceAtLeast(0.004f)
                        val gapThreshold = max(avgCharW * 0.55f, prev.height * 0.28f)
                        if (gap > gapThreshold || g.left < prev.left - avgCharW * 1.5f) {
                            flushWord()
                        }
                    }

                    val piece = g.unicode
                    val pieceLen = piece.length.coerceAtLeast(1)
                    val step = (g.right - g.left) / pieceLen
                    for (ci in piece.indices) {
                        val ch = piece[ci]
                        if (ch.isWhitespace()) {
                            flushWord()
                        } else {
                            val cl = (g.left + ci * step).coerceIn(0f, 1f)
                            val cr = (g.left + (ci + 1) * step).coerceIn(cl, 1f)
                            rawBuffer.append(ch)
                            charBoxes.add(PdfCharBox(ch, cl, g.top, cr, g.bottom))
                            if (cl < minL) minL = cl
                            if (g.top < minT) minT = g.top
                            if (cr > maxR) maxR = cr
                            if (g.bottom > maxB) maxB = g.bottom
                        }
                    }
                    prevGlyph = g
                }
                flushWord()
            }
            return result
        }
    }
}
