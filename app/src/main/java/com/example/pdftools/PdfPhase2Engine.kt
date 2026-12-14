package com.example.pdftools

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.interactive.viewerpreferences.PDViewerPreferences
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min

enum class DiffLineKind { EQUAL, ADDED, REMOVED }

data class DiffLineItem(
    val kind: DiffLineKind,
    val lineNumberA: Int?,
    val lineNumberB: Int?,
    val text: String
)

data class PageDiffResult(
    val pageNumber: Int,
    val hasDifferences: Boolean,
    val addedCount: Int,
    val removedCount: Int,
    val lines: List<DiffLineItem>
)

data class PdfComparisonReport(
    val fileAName: String,
    val fileBName: String,
    val pageCountA: Int,
    val pageCountB: Int,
    val identicalPages: Int,
    val changedPages: Int,
    val totalAddedLines: Int,
    val totalRemovedLines: Int,
    val pageDiffs: List<PageDiffResult>
)

enum class BatesPosition(val label: String) {
    TOP_LEFT("Top Left"),
    TOP_CENTER("Top Center"),
    TOP_RIGHT("Top Right"),
    BOTTOM_LEFT("Bottom Left"),
    BOTTOM_CENTER("Bottom Center"),
    BOTTOM_RIGHT("Bottom Right")
}

data class BatesConfig(
    val prefix: String = "BATES-",
    val suffix: String = "",
    val startNumber: Int = 1,
    val digits: Int = 6,
    val fontSizePt: Float = 10f,
    val position: BatesPosition = BatesPosition.BOTTOM_RIGHT,
    val marginPt: Float = 24f,
    val colorArgb: Int = 0xFF1E293B.toInt()
)

data class BatesResult(
    val outputFiles: List<File>,
    val firstStamp: String,
    val lastStamp: String,
    val totalPagesStamped: Int
)

data class BookletSpreadPreview(
    val sheetNumber: Int,
    val isFront: Boolean,
    val leftPage: Int?,
    val rightPage: Int?
)

enum class AccessibilityStatus { PASS, WARNING, FAIL }

data class AccessibilityCheckItem(
    val id: String,
    val title: String,
    val status: AccessibilityStatus,
    val detail: String,
    val recommendation: String
)

data class PdfAccessibilityReport(
    val fileName: String,
    val pageCount: Int,
    val scorePercent: Int,
    val hasTextLayer: Boolean,
    val scannedPageCount: Int,
    val currentTitle: String,
    val currentAuthor: String,
    val currentLanguage: String,
    val checks: List<AccessibilityCheckItem>
)

object PdfPhase2Engine {

    /**
     * Compares two PDF files page-by-page using PDFBox text extraction and LCS line-diffing.
     */
    suspend fun comparePdfs(fileA: File, fileB: File): PdfComparisonReport = withContext(Dispatchers.IO) {
        val pagesA = extractPagesText(fileA)
        val pagesB = extractPagesText(fileB)
        val maxPages = max(pagesA.size, pagesB.size)

        val pageDiffs = mutableListOf<PageDiffResult>()
        var identicalPages = 0
        var changedPages = 0
        var totalAdded = 0
        var totalRemoved = 0

        for (i in 0 until maxPages) {
            val linesA = pagesA.getOrNull(i).orEmpty()
                .lines()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            val linesB = pagesB.getOrNull(i).orEmpty()
                .lines()
                .map { it.trim() }
                .filter { it.isNotEmpty() }

            val diff = computeLineDiff(linesA, linesB)
            val added = diff.count { it.kind == DiffLineKind.ADDED }
            val removed = diff.count { it.kind == DiffLineKind.REMOVED }
            val hasDiff = added > 0 || removed > 0 || (i >= pagesA.size) || (i >= pagesB.size)
            if (hasDiff) changedPages++ else identicalPages++
            totalAdded += added
            totalRemoved += removed

            pageDiffs.add(
                PageDiffResult(
                    pageNumber = i + 1,
                    hasDifferences = hasDiff,
                    addedCount = added,
                    removedCount = removed,
                    lines = diff
                )
            )
        }

        PdfComparisonReport(
            fileAName = fileA.name,
            fileBName = fileB.name,
            pageCountA = pagesA.size,
            pageCountB = pagesB.size,
            identicalPages = identicalPages,
            changedPages = changedPages,
            totalAddedLines = totalAdded,
            totalRemovedLines = totalRemoved,
            pageDiffs = pageDiffs
        )
    }

    private fun extractPagesText(file: File): List<String> {
        return PDDocument.load(file).use { doc ->
            val result = mutableListOf<String>()
            val stripper = PDFTextStripper().apply { sortByPosition = true }
            for (p in 1..doc.numberOfPages) {
                stripper.startPage = p
                stripper.endPage = p
                result.add(runCatching { stripper.getText(doc) }.getOrDefault(""))
            }
            result
        }
    }

    private fun computeLineDiff(a: List<String>, b: List<String>): List<DiffLineItem> {
        // Bound LCS table size for very long pages to keep UI instant and memory low
        if (a.size * b.size > 120_000) {
            return computeFastSetDiff(a, b)
        }
        val n = a.size
        val m = b.size
        val dp = Array(n + 1) { IntArray(m + 1) }
        for (i in n - 1 downTo 0) {
            for (j in m - 1 downTo 0) {
                dp[i][j] = if (a[i] == b[j]) {
                    dp[i + 1][j + 1] + 1
                } else {
                    max(dp[i + 1][j], dp[i][j + 1])
                }
            }
        }
        val out = mutableListOf<DiffLineItem>()
        var i = 0
        var j = 0
        while (i < n && j < m) {
            when {
                a[i] == b[j] -> {
                    out.add(DiffLineItem(DiffLineKind.EQUAL, i + 1, j + 1, a[i]))
                    i++
                    j++
                }
                dp[i + 1][j] >= dp[i][j + 1] -> {
                    out.add(DiffLineItem(DiffLineKind.REMOVED, i + 1, null, a[i]))
                    i++
                }
                else -> {
                    out.add(DiffLineItem(DiffLineKind.ADDED, null, j + 1, b[j]))
                    j++
                }
            }
        }
        while (i < n) {
            out.add(DiffLineItem(DiffLineKind.REMOVED, i + 1, null, a[i]))
            i++
        }
        while (j < m) {
            out.add(DiffLineItem(DiffLineKind.ADDED, null, j + 1, b[j]))
            j++
        }
        return out
    }

    private fun computeFastSetDiff(a: List<String>, b: List<String>): List<DiffLineItem> {
        val bSet = b.toHashSet()
        val aSet = a.toHashSet()
        val out = mutableListOf<DiffLineItem>()
        a.forEachIndexed { idx, line ->
            if (line in bSet) {
                out.add(DiffLineItem(DiffLineKind.EQUAL, idx + 1, null, line))
            } else {
                out.add(DiffLineItem(DiffLineKind.REMOVED, idx + 1, null, line))
            }
        }
        b.forEachIndexed { idx, line ->
            if (line !in aSet) {
                out.add(DiffLineItem(DiffLineKind.ADDED, null, idx + 1, line))
            }
        }
        return out
    }

    /**
     * Exports a multi-page A4 PDF comparison report using Android PdfDocument + StaticLayout.
     */
    suspend fun exportComparisonReportPdf(
        report: PdfComparisonReport,
        outputFile: File
    ): Int = withContext(Dispatchers.IO) {
        val summaryText = buildString {
            appendLine("SF PDF Tools — PDF Comparison Report")
            appendLine("Document A: ${report.fileAName} (${report.pageCountA} pages)")
            appendLine("Document B: ${report.fileBName} (${report.pageCountB} pages)")
            appendLine("Identical Pages: ${report.identicalPages} | Changed Pages: ${report.changedPages}")
            appendLine("Added Lines: +${report.totalAddedLines} | Removed Lines: -${report.totalRemovedLines}")
            appendLine("------------------------------------------------------------")
            report.pageDiffs.forEach { pd ->
                appendLine()
                val status = if (pd.hasDifferences) "CHANGED (+${pd.addedCount} / -${pd.removedCount})" else "IDENTICAL"
                appendLine("Page ${pd.pageNumber}: $status")
                if (pd.hasDifferences) {
                    pd.lines.filter { it.kind != DiffLineKind.EQUAL }.take(80).forEach { line ->
                        val prefix = if (line.kind == DiffLineKind.ADDED) "[+] " else "[-] "
                        appendLine("$prefix${line.text}")
                    }
                }
            }
        }
        renderUnicodeTextToPdf(
            title = "PDF Comparison Report",
            bodyText = summaryText,
            outputFile = outputFile
        )
    }

    /**
     * Applies sequential Bates numbering across one or multiple PDF files.
     * Numbering continues seamlessly across files in order.
     */
    suspend fun applyBatesNumbering(
        inputFiles: List<File>,
        config: BatesConfig,
        outputDir: File,
        mergeIntoSingleFile: Boolean = false
    ): BatesResult = withContext(Dispatchers.IO) {
        require(inputFiles.isNotEmpty()) { "Select at least one PDF file." }
        outputDir.mkdirs()

        val safeDigits = config.digits.coerceIn(3, 9)
        var counter = config.startNumber.coerceAtLeast(1)
        val firstStamp = formatBatesStamp(config.prefix, counter, safeDigits, config.suffix)
        var lastStamp = firstStamp
        var totalPages = 0
        val outputs = mutableListOf<File>()

        if (mergeIntoSingleFile && inputFiles.size > 1) {
            val mergedDoc = PDDocument()
            val openDocs = mutableListOf<PDDocument>()
            try {
                for (file in inputFiles) {
                    val src = PDDocument.load(file)
                    openDocs.add(src)
                    for (p in 0 until src.numberOfPages) {
                        val imported = mergedDoc.importPage(src.getPage(p))
                        val stamp = formatBatesStamp(config.prefix, counter, safeDigits, config.suffix)
                        stampBatesOnPage(mergedDoc, imported, stamp, config)
                        lastStamp = stamp
                        counter++
                        totalPages++
                    }
                }
                val outFile = File(outputDir, "Bates_Combined_${System.currentTimeMillis()}.pdf")
                mergedDoc.save(outFile)
                outputs.add(outFile)
            } finally {
                mergedDoc.close()
                openDocs.forEach { runCatching { it.close() } }
            }
        } else {
            for (file in inputFiles) {
                val outName = "${file.nameWithoutExtension}_Bates_${System.currentTimeMillis()}.pdf"
                val outFile = File(outputDir, outName)
                PDDocument.load(file).use { doc ->
                    for (p in 0 until doc.numberOfPages) {
                        val page = doc.getPage(p)
                        val stamp = formatBatesStamp(config.prefix, counter, safeDigits, config.suffix)
                        stampBatesOnPage(doc, page, stamp, config)
                        lastStamp = stamp
                        counter++
                        totalPages++
                    }
                    doc.save(outFile)
                }
                outputs.add(outFile)
            }
        }

        BatesResult(
            outputFiles = outputs,
            firstStamp = firstStamp,
            lastStamp = lastStamp,
            totalPagesStamped = totalPages
        )
    }

    fun formatBatesStamp(prefix: String, number: Int, digits: Int, suffix: String): String {
        val numStr = number.toString().padStart(digits.coerceIn(1, 10), '0')
        return "${prefix}${numStr}${suffix}"
    }

    private fun stampBatesOnPage(
        doc: PDDocument,
        page: PDPage,
        stamp: String,
        config: BatesConfig
    ) {
        val box = page.cropBox ?: page.mediaBox
        val font = PDType1Font.COURIER_BOLD
        val fontSize = config.fontSizePt.coerceIn(7f, 22f)
        val safeStamp = stamp.map { if (it.code in 32..126) it else '-' }.joinToString("")
        val textWidth = (font.getStringWidth(safeStamp) / 1000f) * fontSize
        val margin = config.marginPt.coerceIn(10f, 72f)

        val x = when (config.position) {
            BatesPosition.TOP_LEFT, BatesPosition.BOTTOM_LEFT -> box.lowerLeftX + margin
            BatesPosition.TOP_CENTER, BatesPosition.BOTTOM_CENTER ->
                box.lowerLeftX + (box.width - textWidth) / 2f
            BatesPosition.TOP_RIGHT, BatesPosition.BOTTOM_RIGHT ->
                box.upperRightX - margin - textWidth
        }
        val y = when (config.position) {
            BatesPosition.TOP_LEFT, BatesPosition.TOP_CENTER, BatesPosition.TOP_RIGHT ->
                box.upperRightY - margin - fontSize * 0.3f
            BatesPosition.BOTTOM_LEFT, BatesPosition.BOTTOM_CENTER, BatesPosition.BOTTOM_RIGHT ->
                box.lowerLeftY + margin
        }

        PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
            cs.saveGraphicsState()
            // Subtle white backing pill so Bates numbers remain legible over borders/footers
            cs.setNonStrokingColor(255, 255, 255)
            cs.addRect(x - 3f, y - 2.5f, textWidth + 6f, fontSize + 4.5f)
            cs.fill()

            cs.setNonStrokingColor(
                Color.red(config.colorArgb),
                Color.green(config.colorArgb),
                Color.blue(config.colorArgb)
            )
            cs.beginText()
            cs.setFont(font, fontSize)
            cs.newLineAtOffset(x, y)
            cs.showText(safeStamp)
            cs.endText()
            cs.restoreGraphicsState()
        }
    }

    /**
     * Computes saddle-stitch two-up booklet spread order (1-based page numbers; null = blank pad page).
     */
    fun previewBookletSpreads(pageCount: Int): List<BookletSpreadPreview> {
        if (pageCount <= 0) return emptyList()
        val padded = ((pageCount + 3) / 4) * 4
        val half = padded / 2
        val spreads = mutableListOf<BookletSpreadPreview>()
        for (i in 0 until half) {
            val isFront = (i % 2 == 0)
            val sheetNum = (i / 2) + 1
            val leftRaw = if (isFront) padded - i else i + 1
            val rightRaw = if (isFront) i + 1 else padded - i
            spreads.add(
                BookletSpreadPreview(
                    sheetNumber = sheetNum,
                    isFront = isFront,
                    leftPage = leftRaw.takeIf { it <= pageCount },
                    rightPage = rightRaw.takeIf { it <= pageCount }
                )
            )
        }
        return spreads
    }

    /**
     * Reorders and imposes PDF pages into a printable Landscape A4 two-up saddle-stitch booklet PDF.
     */
    suspend fun createPdfBooklet(
        inputFile: File,
        outputFile: File,
        showCenterFoldGuide: Boolean = true
    ): Int = withContext(Dispatchers.IO) {
        val pfd = ParcelFileDescriptor.open(inputFile, ParcelFileDescriptor.MODE_READ_ONLY)
        val renderer = PdfRenderer(pfd)
        val outDoc = PDDocument()
        try {
            val totalPages = renderer.pageCount
            val spreads = previewBookletSpreads(totalPages)
            val landscapeA4 = PDRectangle(842f, 595f) // 297mm x 210mm in points
            val halfW = landscapeA4.width / 2f
            val pageH = landscapeA4.height
            val margin = 12f
            val slotW = halfW - margin * 2f
            val slotH = pageH - margin * 2f

            for (spread in spreads) {
                val outPage = PDPage(landscapeA4)
                outDoc.addPage(outPage)

                PDPageContentStream(outDoc, outPage).use { cs ->
                    // Draw white sheet background
                    cs.setNonStrokingColor(255, 255, 255)
                    cs.addRect(0f, 0f, landscapeA4.width, landscapeA4.height)
                    cs.fill()

                    // Left half
                    spread.leftPage?.let { oneBased ->
                        drawRenderedPageIntoSlot(
                            renderer = renderer,
                            pageIndex = oneBased - 1,
                            outDoc = outDoc,
                            cs = cs,
                            slotX = margin,
                            slotY = margin,
                            slotW = slotW,
                            slotH = slotH
                        )
                    }
                    // Right half
                    spread.rightPage?.let { oneBased ->
                        drawRenderedPageIntoSlot(
                            renderer = renderer,
                            pageIndex = oneBased - 1,
                            outDoc = outDoc,
                            cs = cs,
                            slotX = halfW + margin,
                            slotY = margin,
                            slotW = slotW,
                            slotH = slotH
                        )
                    }
                    // Optional subtle fold guide along center spine
                    if (showCenterFoldGuide) {
                        cs.setStrokingColor(203, 213, 225)
                        cs.setLineWidth(0.6f)
                        cs.setLineDashPattern(floatArrayOf(4f, 4f), 0f)
                        cs.moveTo(halfW, 10f)
                        cs.lineTo(halfW, pageH - 10f)
                        cs.stroke()
                    }
                }
            }
            outDoc.save(outputFile)
            spreads.size
        } finally {
            runCatching { outDoc.close() }
            runCatching { renderer.close() }
            runCatching { pfd.close() }
        }
    }

    private fun drawRenderedPageIntoSlot(
        renderer: PdfRenderer,
        pageIndex: Int,
        outDoc: PDDocument,
        cs: PDPageContentStream,
        slotX: Float,
        slotY: Float,
        slotW: Float,
        slotH: Float
    ) {
        if (pageIndex !in 0 until renderer.pageCount) return
        val page = renderer.openPage(pageIndex)
        val bmp = try {
            val scale = min(1100f / max(page.width, 1), 1500f / max(page.height, 1)).coerceIn(1.0f, 2.2f)
            val w = (page.width * scale).toInt().coerceAtLeast(1)
            val h = (page.height * scale).toInt().coerceAtLeast(1)
            val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            b.eraseColor(Color.WHITE)
            page.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
            b
        } finally {
            page.close()
        }

        try {
            val pdImg = JPEGFactory.createFromImage(outDoc, bmp, 0.88f)
            val aspect = bmp.width.toFloat() / bmp.height.coerceAtLeast(1).toFloat()
            val slotAspect = slotW / slotH
            val drawW: Float
            val drawH: Float
            if (aspect > slotAspect) {
                drawW = slotW
                drawH = slotW / aspect
            } else {
                drawH = slotH
                drawW = slotH * aspect
            }
            val dx = slotX + (slotW - drawW) / 2f
            val dy = slotY + (slotH - drawH) / 2f
            cs.drawImage(pdImg, dx, dy, drawW, drawH)
        } finally {
            bmp.recycle()
        }
    }

    /**
     * Audits a PDF for accessibility compliance: text layer, document title, language tag,
     * tagged structure tree, screen-reader extraction permissions, and metadata readability.
     */
    suspend fun checkPdfAccessibility(file: File): PdfAccessibilityReport = withContext(Dispatchers.IO) {
        PDDocument.load(file).use { doc ->
            val pageCount = doc.numberOfPages
            val stripper = PDFTextStripper()
            var pagesWithText = 0
            var totalWords = 0
            val sampleLimit = min(pageCount, 40)
            for (p in 1..sampleLimit) {
                stripper.startPage = p
                stripper.endPage = p
                val text = runCatching { stripper.getText(doc).trim() }.getOrDefault("")
                if (text.length >= 15) {
                    pagesWithText++
                    totalWords += text.split(Regex("\\s+")).count { it.isNotBlank() }
                }
            }
            val scannedPages = (sampleLimit - pagesWithText).coerceAtLeast(0)
            val hasTextLayer = pagesWithText > 0

            val info = doc.documentInformation
            val title = info?.title?.trim().orEmpty()
            val author = info?.author?.trim().orEmpty()
            val lang = doc.documentCatalog?.language?.trim().orEmpty()
            val displayDocTitle = doc.documentCatalog?.viewerPreferences?.displayDocTitle() == true
            val hasStructureTree = doc.documentCatalog?.structureTreeRoot != null
            val isMarked = doc.documentCatalog?.markInfo?.isMarked == true
            val canExtractForAccessibility = doc.currentAccessPermission?.canExtractForAccessibility() != false

            val checks = mutableListOf<AccessibilityCheckItem>()
            var earnedPoints = 0
            val maxPoints = 100

            // 1. Searchable Text Layer (30 pts)
            val textStatus = when {
                scannedPages == 0 && sampleLimit > 0 -> {
                    earnedPoints += 30
                    AccessibilityStatus.PASS
                }
                pagesWithText > 0 -> {
                    earnedPoints += 15
                    AccessibilityStatus.WARNING
                }
                else -> AccessibilityStatus.FAIL
            }
            checks.add(
                AccessibilityCheckItem(
                    id = "text_layer",
                    title = "Searchable Text Layer",
                    status = textStatus,
                    detail = when (textStatus) {
                        AccessibilityStatus.PASS -> "All $sampleLimit checked pages contain selectable text for screen readers."
                        AccessibilityStatus.WARNING -> "$scannedPages of $sampleLimit checked pages appear to be scanned images without text."
                        AccessibilityStatus.FAIL -> "No selectable text found. Screen readers cannot read scanned image-only PDFs."
                    },
                    recommendation = if (textStatus == AccessibilityStatus.PASS) {
                        "No action required."
                    } else {
                        "Run Offline OCR -> Create Searchable PDF to embed an invisible searchable text layer."
                    }
                )
            )

            // 2. Document Title & Display Setting (20 pts)
            val titleStatus = when {
                title.isNotBlank() && displayDocTitle -> {
                    earnedPoints += 20
                    AccessibilityStatus.PASS
                }
                title.isNotBlank() -> {
                    earnedPoints += 12
                    AccessibilityStatus.WARNING
                }
                else -> AccessibilityStatus.FAIL
            }
            checks.add(
                AccessibilityCheckItem(
                    id = "doc_title",
                    title = "Document Title Metadata",
                    status = titleStatus,
                    detail = if (title.isBlank()) {
                        "Missing PDF Title metadata. Assistive tools fall back to raw filenames."
                    } else if (!displayDocTitle) {
                        "Title is \"$title\", but DisplayDocTitle viewer preference is disabled."
                    } else {
                        "Title set to \"$title\" with DisplayDocTitle enabled."
                    },
                    recommendation = if (titleStatus == AccessibilityStatus.PASS) {
                        "No action required."
                    } else {
                        "Use Auto-Fix Accessibility Metadata below to set a clear document title."
                    }
                )
            )

            // 3. Primary Language Tag (15 pts)
            val langStatus = if (lang.isNotBlank()) {
                earnedPoints += 15
                AccessibilityStatus.PASS
            } else {
                AccessibilityStatus.FAIL
            }
            checks.add(
                AccessibilityCheckItem(
                    id = "language_tag",
                    title = "Primary Document Language",
                    status = langStatus,
                    detail = if (lang.isNotBlank()) {
                        "Primary language declared as \"$lang\"."
                    } else {
                        "No /Lang tag found in PDF catalog (required for proper screen-reader pronunciation)."
                    },
                    recommendation = if (langStatus == AccessibilityStatus.PASS) {
                        "No action required."
                    } else {
                        "Set a language code (e.g., en-US or hi-IN) using Auto-Fix Metadata."
                    }
                )
            )

            // 4. Tagged PDF Structure Tree (15 pts)
            val tagStatus = when {
                hasStructureTree && isMarked -> {
                    earnedPoints += 15
                    AccessibilityStatus.PASS
                }
                hasStructureTree || isMarked -> {
                    earnedPoints += 8
                    AccessibilityStatus.WARNING
                }
                else -> AccessibilityStatus.WARNING
            }
            checks.add(
                AccessibilityCheckItem(
                    id = "tagged_structure",
                    title = "Tagged Structure Tree (PDF/UA)",
                    status = tagStatus,
                    detail = if (hasStructureTree) {
                        "PDF contains a logical Structure Tree for headings and reading order."
                    } else {
                        "No logical Structure Tree (/StructTreeRoot) present; screen readers will use visual reading order."
                    },
                    recommendation = if (hasStructureTree) {
                        "Verify reading order when exporting future revisions."
                    } else {
                        "When authoring from Word/Docs, export with 'Tagged PDF' enabled for full PDF/UA structure."
                    }
                )
            )

            // 5. Screen Reader Extraction Permission (10 pts)
            val permStatus = if (canExtractForAccessibility) {
                earnedPoints += 10
                AccessibilityStatus.PASS
            } else {
                AccessibilityStatus.FAIL
            }
            checks.add(
                AccessibilityCheckItem(
                    id = "access_perm",
                    title = "Assistive Technology Permissions",
                    status = permStatus,
                    detail = if (canExtractForAccessibility) {
                        "PDF security permissions allow screen readers and Braille displays to read text."
                    } else {
                        "Document security flags restrict accessibility text extraction."
                    },
                    recommendation = if (canExtractForAccessibility) {
                        "No action required."
                    } else {
                        "Use Unlock PDF to remove restrictive accessibility permission flags."
                    }
                )
            )

            // 6. Metadata & Readability Density (10 pts)
            val avgWords = if (pagesWithText > 0) totalWords / pagesWithText else 0
            val metaStatus = when {
                author.isNotBlank() && avgWords in 10..900 -> {
                    earnedPoints += 10
                    AccessibilityStatus.PASS
                }
                author.isNotBlank() || avgWords > 0 -> {
                    earnedPoints += 6
                    AccessibilityStatus.WARNING
                }
                else -> AccessibilityStatus.WARNING
            }
            checks.add(
                AccessibilityCheckItem(
                    id = "readability_meta",
                    title = "Author Metadata & Page Readability",
                    status = metaStatus,
                    detail = "Author: ${author.ifBlank { "Not set" }} • Avg words/text-page: $avgWords",
                    recommendation = if (author.isBlank()) {
                        "Add Author metadata for clearer document identification."
                    } else {
                        "Document text density looks clean and readable."
                    }
                )
            )

            PdfAccessibilityReport(
                fileName = file.name,
                pageCount = pageCount,
                scorePercent = (earnedPoints * 100 / maxPoints).coerceIn(0, 100),
                hasTextLayer = hasTextLayer,
                scannedPageCount = scannedPages,
                currentTitle = title,
                currentAuthor = author,
                currentLanguage = lang,
                checks = checks
            )
        }
    }

    /**
     * Fixes PDF accessibility metadata (Title, Author, /Lang tag, DisplayDocTitle preference)
     * and writes an updated PDF file.
     */
    suspend fun fixPdfAccessibilityMetadata(
        sourceFile: File,
        outputFile: File,
        title: String,
        author: String,
        languageTag: String
    ): Int = withContext(Dispatchers.IO) {
        PDDocument.load(sourceFile).use { doc ->
            val info = doc.documentInformation
            if (title.isNotBlank()) info.title = title.trim()
            if (author.isNotBlank()) info.author = author.trim()
            doc.documentInformation = info

            if (languageTag.isNotBlank()) {
                doc.documentCatalog.language = languageTag.trim()
            }
            val vp = doc.documentCatalog.viewerPreferences
                ?: PDViewerPreferences(com.tom_roush.pdfbox.cos.COSDictionary())
            vp.setDisplayDocTitle(true)
            doc.documentCatalog.viewerPreferences = vp

            doc.save(outputFile)
            doc.numberOfPages
        }
    }

    /**
     * Shared Unicode-safe (English + Hindi Devanagari) multi-page A4 PDF renderer using Android PdfDocument.
     */
    suspend fun renderUnicodeTextToPdf(
        title: String,
        bodyText: String,
        outputFile: File,
        subtitle: String? = null
    ): Int = withContext(Dispatchers.IO) {
        val pageWidth = 595
        val pageHeight = 842
        val marginH = 42f
        val marginTop = 48f
        val marginBottom = 46f
        val contentWidth = (pageWidth - marginH * 2).toInt()

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(30, 27, 75)
            textSize = 16f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subtitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(100, 116, 139)
            textSize = 10f
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(15, 23, 42)
            textSize = 11.5f
        }
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(148, 163, 184)
            textSize = 9f
        }
        val dividerPaint = Paint().apply {
            color = Color.rgb(226, 232, 240)
            strokeWidth = 1f
        }

        val fullLayout = StaticLayout.Builder
            .obtain(bodyText.ifBlank { " " }, 0, bodyText.ifBlank { " " }.length, bodyPaint, contentWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(4f, 1.0f)
            .setIncludePad(false)
            .build()

        val pdfDoc = PdfDocument()
        var currentLine = 0
        var pageNum = 0
        try {
            while (currentLine < fullLayout.lineCount || pageNum == 0) {
                pageNum++
                val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create()
                val page = pdfDoc.startPage(pageInfo)
                val canvas: Canvas = page.canvas
                canvas.drawColor(Color.WHITE)

                var cursorY = marginTop
                if (pageNum == 1) {
                    canvas.drawText(title.take(72), marginH, cursorY, titlePaint)
                    cursorY += 18f
                    if (!subtitle.isNullOrBlank()) {
                        canvas.drawText(subtitle.take(90), marginH, cursorY, subtitlePaint)
                        cursorY += 14f
                    }
                    canvas.drawLine(marginH, cursorY, pageWidth - marginH, cursorY, dividerPaint)
                    cursorY += 16f
                }

                val maxContentY = pageHeight - marginBottom
                while (currentLine < fullLayout.lineCount) {
                    val lineTop = fullLayout.getLineTop(currentLine)
                    val lineBottom = fullLayout.getLineBottom(currentLine)
                    val lineHeight = (lineBottom - lineTop).toFloat()
                    if (cursorY + lineHeight > maxContentY && cursorY > marginTop + 10f) {
                        break
                    }
                    val start = fullLayout.getLineStart(currentLine)
                    val end = fullLayout.getLineEnd(currentLine)
                    val lineStr = bodyText.ifBlank { " " }.substring(start, end).trimEnd('\n', '\r')
                    canvas.drawText(lineStr, marginH, cursorY - fullLayout.getLineAscent(currentLine), bodyPaint)
                    cursorY += lineHeight
                    currentLine++
                }

                canvas.drawText(
                    "SF PDF Tools  •  Page $pageNum",
                    marginH,
                    pageHeight - 20f,
                    footerPaint
                )
                pdfDoc.finishPage(page)
            }
            FileOutputStream(outputFile).use { pdfDoc.writeTo(it) }
            pageNum
        } finally {
            pdfDoc.close()
        }
    }
}
