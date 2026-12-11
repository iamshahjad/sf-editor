package com.example.pdftools

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.Xml
import com.example.pdfeditor.PdfEditorEngine
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDDocumentInformation
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.util.Matrix
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlin.math.min

enum class CompressionLevel(val label: String, val targetWidthPx: Int, val jpegQuality: Float) {
    LOW("Light (High Quality)", 1350, 0.80f),
    MEDIUM("Balanced (Recommended)", 1020, 0.65f),
    HIGH("Maximum Compression", 760, 0.45f)
}

enum class PageNumberPosition(val label: String) {
    BOTTOM_CENTER("Bottom Center"),
    BOTTOM_RIGHT("Bottom Right"),
    TOP_RIGHT("Top Right")
}

data class PdfMetadataSnapshot(
    val title: String = "",
    val author: String = "",
    val subject: String = "",
    val keywords: String = "",
    val creator: String = ""
)

data class PdfSecurityInspectionResult(
    val isEncrypted: Boolean,
    val requiresOpenPassword: Boolean,
    val pageCount: Int?,
    val metadata: PdfMetadataSnapshot = PdfMetadataSnapshot()
)

object PdfToolkitEngine {

    // ===================== PDF MANAGEMENT =====================

    suspend fun mergePdfs(inputFiles: List<File>, outputFile: File): Int = withContext(Dispatchers.IO) {
        require(inputFiles.size >= 2) { "Select at least 2 PDF files to merge." }
        val merger = PDFMergerUtility()
        inputFiles.forEach { merger.addSource(it) }
        merger.destinationFileName = outputFile.absolutePath
        merger.mergeDocuments(MemoryUsageSetting.setupTempFileOnly())
        PDDocument.load(outputFile).use { it.numberOfPages }
    }

    suspend fun splitPdf(inputFile: File, startPage1Based: Int, endPage1Based: Int, outputFile: File): Int =
        withContext(Dispatchers.IO) {
            PDDocument.load(inputFile).use { src ->
                val maxP = src.numberOfPages
                val s = startPage1Based.coerceIn(1, maxP)
                val e = endPage1Based.coerceIn(s, maxP)
                PDDocument().use { dst ->
                    for (p in s..e) {
                        dst.importPage(src.getPage(p - 1))
                    }
                    dst.save(outputFile)
                    dst.numberOfPages
                }
            }
        }

    suspend fun extractPages(inputFile: File, pages1Based: List<Int>, outputFile: File): Int =
        withContext(Dispatchers.IO) {
            PDDocument.load(inputFile).use { src ->
                val valid = pages1Based.filter { it in 1..src.numberOfPages }.distinct()
                require(valid.isNotEmpty()) { "No valid page numbers specified." }
                PDDocument().use { dst ->
                    valid.forEach { p -> dst.importPage(src.getPage(p - 1)) }
                    dst.save(outputFile)
                    dst.numberOfPages
                }
            }
        }

    suspend fun deletePages(inputFile: File, pagesToDelete1Based: Set<Int>, outputFile: File): Int =
        withContext(Dispatchers.IO) {
            PDDocument.load(inputFile).use { doc ->
                val remaining = (1..doc.numberOfPages).filterNot { it in pagesToDelete1Based }
                require(remaining.isNotEmpty()) { "Cannot delete all pages from a PDF." }
                PDDocument().use { dst ->
                    remaining.forEach { p -> dst.importPage(doc.getPage(p - 1)) }
                    dst.save(outputFile)
                    dst.numberOfPages
                }
            }
        }

    suspend fun reorderPages(inputFile: File, newOrder1Based: List<Int>, outputFile: File): Int =
        withContext(Dispatchers.IO) {
            PDDocument.load(inputFile).use { src ->
                val valid = newOrder1Based.filter { it in 1..src.numberOfPages }
                require(valid.isNotEmpty()) { "Provide valid page numbers (e.g., 3,1,2)." }
                PDDocument().use { dst ->
                    valid.forEach { p -> dst.importPage(src.getPage(p - 1)) }
                    dst.save(outputFile)
                    dst.numberOfPages
                }
            }
        }

    suspend fun duplicatePage(inputFile: File, page1Based: Int, outputFile: File): Int =
        withContext(Dispatchers.IO) {
            PDDocument.load(inputFile).use { src ->
                val target = page1Based.coerceIn(1, src.numberOfPages)
                PDDocument().use { dst ->
                    for (p in 1..src.numberOfPages) {
                        dst.importPage(src.getPage(p - 1))
                        if (p == target) {
                            dst.importPage(src.getPage(p - 1))
                        }
                    }
                    dst.save(outputFile)
                    dst.numberOfPages
                }
            }
        }

    suspend fun insertBlankPage(inputFile: File, insertAfter1Based: Int, outputFile: File): Int =
        withContext(Dispatchers.IO) {
            PDDocument.load(inputFile).use { src ->
                val pos = insertAfter1Based.coerceIn(0, src.numberOfPages)
                PDDocument().use { dst ->
                    if (pos == 0) dst.addPage(PDPage(PDRectangle.A4))
                    for (p in 1..src.numberOfPages) {
                        dst.importPage(src.getPage(p - 1))
                        if (p == pos) dst.addPage(PDPage(PDRectangle.A4))
                    }
                    dst.save(outputFile)
                    dst.numberOfPages
                }
            }
        }

    suspend fun insertPagesFromPdf(
        baseFile: File,
        donorFile: File,
        insertAfterPage1Based: Int,
        outputFile: File
    ): Int = withContext(Dispatchers.IO) {
        PDDocument.load(baseFile).use { base ->
            PDDocument.load(donorFile).use { donor ->
                val pos = insertAfterPage1Based.coerceIn(0, base.numberOfPages)
                PDDocument().use { dst ->
                    if (pos == 0) {
                        for (d in 0 until donor.numberOfPages) dst.importPage(donor.getPage(d))
                    }
                    for (p in 1..base.numberOfPages) {
                        dst.importPage(base.getPage(p - 1))
                        if (p == pos) {
                            for (d in 0 until donor.numberOfPages) dst.importPage(donor.getPage(d))
                        }
                    }
                    dst.save(outputFile)
                    dst.numberOfPages
                }
            }
        }
    }

    suspend fun rotatePdf(inputFile: File, degrees: Int, outputFile: File): Int =
        withContext(Dispatchers.IO) {
            PDDocument.load(inputFile).use { doc ->
                for (i in 0 until doc.numberOfPages) {
                    val page = doc.getPage(i)
                    page.rotation = (page.rotation + degrees) % 360
                }
                doc.save(outputFile)
                doc.numberOfPages
            }
        }

    /**
     * Real PDF file size compression by rasterizing pages at controlled resolution & JPEG quality.
     */
    suspend fun compressPdf(
        inputFile: File,
        outputFile: File,
        level: CompressionLevel
    ): Pair<Long, Long> = withContext(Dispatchers.IO) {
        val beforeBytes = inputFile.length()
        ParcelFileDescriptor.open(inputFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                PDDocument().use { outDoc ->
                    for (i in 0 until renderer.pageCount) {
                        renderer.openPage(i).use { page ->
                            val targetW = level.targetWidthPx
                            val aspect = page.height.toFloat() / page.width.coerceAtLeast(1)
                            val targetH = (targetW * aspect).toInt().coerceAtLeast(200)
                            val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.RGB_565)
                            try {
                                Canvas(bmp).drawColor(Color.WHITE)
                                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                val rect = PDRectangle(page.width.toFloat(), page.height.toFloat())
                                val pdPage = PDPage(rect)
                                outDoc.addPage(pdPage)
                                val img = JPEGFactory.createFromImage(outDoc, bmp, level.jpegQuality)
                                PDPageContentStream(outDoc, pdPage).use { cs ->
                                    cs.drawImage(img, 0f, 0f, rect.width, rect.height)
                                }
                            } finally {
                                bmp.recycle()
                            }
                        }
                    }
                    outDoc.save(outputFile)
                }
            }
        }
        beforeBytes to outputFile.length()
    }

    // ===================== PDF CONVERSION =====================

    suspend fun pdfToImages(
        pdfFile: File,
        outputDir: File,
        baseName: String,
        asPng: Boolean
    ): List<File> = withContext(Dispatchers.IO) {
        val results = mutableListOf<File>()
        val ext = if (asPng) "png" else "jpg"
        val compressFmt = if (asPng) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
        ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                for (i in 0 until renderer.pageCount) {
                    renderer.openPage(i).use { page ->
                        val w = 1240
                        val h = (w * (page.height.toFloat() / page.width.coerceAtLeast(1))).toInt().coerceAtLeast(200)
                        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        try {
                            Canvas(bmp).drawColor(Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            val outFile = File(outputDir, "${baseName}_page_${i + 1}.$ext")
                            FileOutputStream(outFile).use { out ->
                                bmp.compress(compressFmt, 92, out)
                            }
                            results.add(outFile)
                        } finally {
                            bmp.recycle()
                        }
                    }
                }
            }
        }
        results
    }

    suspend fun pdfToText(pdfFile: File, outputTxtFile: File): String = withContext(Dispatchers.IO) {
        val text = PDDocument.load(pdfFile).use { doc ->
            PDFTextStripper().getText(doc)
        }
        outputTxtFile.writeText(text, Charsets.UTF_8)
        text
    }

    /**
     * Converts PDF text paragraphs into a real valid OpenXML (.docx) Word document.
     * Note: Preserves extracted paragraphs and page breaks; complex vector graphics and multi-column layouts are flattened.
     */
    suspend fun pdfToWordDocx(pdfFile: File, outputDocxFile: File): Int = withContext(Dispatchers.IO) {
        val pagesText = PDDocument.load(pdfFile).use { doc ->
            val stripper = PDFTextStripper()
            (1..doc.numberOfPages).map { p ->
                stripper.startPage = p
                stripper.endPage = p
                stripper.getText(doc)
            }
        }

        val bodyXml = buildString {
            pagesText.forEachIndexed { idx, pageText ->
                val lines = pageText.split("\n")
                for (line in lines) {
                    val escaped = xmlEscape(line.trimEnd())
                    append("<w:p><w:r><w:t xml:space=\"preserve\">$escaped</w:t></w:r></w:p>")
                }
                if (idx < pagesText.lastIndex) {
                    append("<w:p><w:r><w:br w:type=\"page\"/></w:r></w:p>")
                }
            }
        }

        val documentXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:body>$bodyXml<w:sectPr/></w:body>
</w:document>"""

        val contentTypesXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
</Types>"""

        val relsXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>"""

        ZipOutputStream(FileOutputStream(outputDocxFile)).use { zip ->
            zip.putEntryText("[Content_Types].xml", contentTypesXml)
            zip.putEntryText("_rels/.rels", relsXml)
            zip.putEntryText("word/document.xml", documentXml)
        }
        pagesText.size
    }

    /**
     * Converts extracted PDF rows into a real valid OpenXML (.xlsx) Excel workbook.
     * Splits lines on tabs, multiple spaces, or commas into tabular cells.
     */
    suspend fun pdfToExcelXlsx(pdfFile: File, outputXlsxFile: File): Int = withContext(Dispatchers.IO) {
        val rawText = PDDocument.load(pdfFile).use { doc -> PDFTextStripper().getText(doc) }
        val rows = rawText.lines().filter { it.isNotBlank() }

        val sheetRowsXml = buildString {
            rows.forEachIndexed { rowIdx, line ->
                val rowNum = rowIdx + 1
                val cells = line.split(Regex("\\t|\\s{2,}|,\\s*")).filter { it.isNotBlank() }
                append("<row r=\"$rowNum\">")
                cells.forEachIndexed { colIdx, value ->
                    val colLetter = excelColLetter(colIdx)
                    val safe = xmlEscape(value.trim())
                    append("<c r=\"$colLetter$rowNum\" t=\"inlineStr\"><is><t>$safe</t></is></c>")
                }
                append("</row>")
            }
        }

        val sheetXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <sheetData>$sheetRowsXml</sheetData>
</worksheet>"""

        val workbookXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets><sheet name="ExtractedData" sheetId="1" r:id="rId1"/></sheets>
</workbook>"""

        val workbookRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
</Relationships>"""

        val rootRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""

        val contentTypes = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
</Types>"""

        ZipOutputStream(FileOutputStream(outputXlsxFile)).use { zip ->
            zip.putEntryText("[Content_Types].xml", contentTypes)
            zip.putEntryText("_rels/.rels", rootRels)
            zip.putEntryText("xl/workbook.xml", workbookXml)
            zip.putEntryText("xl/_rels/workbook.xml.rels", workbookRels)
            zip.putEntryText("xl/worksheets/sheet1.xml", sheetXml)
        }
        rows.size
    }

    /**
     * Converts a real Word (.docx) document into a clean paginated PDF by parsing word/document.xml.
     */
    suspend fun wordDocxToPdf(docxFile: File, outputPdfFile: File): Int = withContext(Dispatchers.IO) {
        val paragraphs = mutableListOf<String>()
        ZipFile(docxFile).use { zip ->
            val entry = zip.getEntry("word/document.xml")
                ?: throw IllegalArgumentException("Selected file is not a valid .docx document.")
            zip.getInputStream(entry).use { stream ->
                val parser = Xml.newPullParser()
                parser.setInput(stream, "UTF-8")
                var event = parser.eventType
                var currentParagraph = StringBuilder()
                while (event != XmlPullParser.END_DOCUMENT) {
                    when (event) {
                        XmlPullParser.START_TAG -> {
                            if (parser.name == "p") currentParagraph = StringBuilder()
                        }
                        XmlPullParser.TEXT -> {
                            currentParagraph.append(parser.text)
                        }
                        XmlPullParser.END_TAG -> {
                            if (parser.name == "p") {
                                paragraphs.add(currentParagraph.toString())
                            }
                        }
                    }
                    event = parser.next()
                }
            }
        }
        if (paragraphs.isEmpty()) paragraphs.add("(Empty document)")

        PDDocument().use { doc ->
            val margin = 52f
            val fontSize = 11.5f
            val leading = 16.5f
            val pageW = PDRectangle.A4.width
            val pageH = PDRectangle.A4.height
            val maxCharsPerLine = 82

            val wrappedLines = mutableListOf<String>()
            paragraphs.forEach { para ->
                val clean = PdfEditorEngine.sanitizeWinAnsi(para).trim()
                if (clean.isEmpty()) {
                    wrappedLines.add("")
                } else {
                    var start = 0
                    while (start < clean.length) {
                        val end = min(start + maxCharsPerLine, clean.length)
                        wrappedLines.add(clean.substring(start, end))
                        start = end
                    }
                }
            }

            var lineIdx = 0
            while (lineIdx < wrappedLines.size) {
                val page = PDPage(PDRectangle.A4)
                doc.addPage(page)
                var y = pageH - margin
                PDPageContentStream(doc, page).use { cs ->
                    cs.setNonStrokingColor(15, 23, 42)
                    cs.beginText()
                    cs.setFont(PDType1Font.HELVETICA, fontSize)
                    cs.newLineAtOffset(margin, y)
                    while (lineIdx < wrappedLines.size && y > margin) {
                        cs.showText(wrappedLines[lineIdx])
                        cs.newLineAtOffset(0f, -leading)
                        y -= leading
                        lineIdx++
                    }
                    cs.endText()
                }
            }
            doc.save(outputPdfFile)
            doc.numberOfPages
        }
    }

    // ===================== PDF SECURITY =====================

    // ===================== SECURITY & METADATA =====================

    suspend fun inspectPdfSecurityAndMetadata(
        inputFile: File
    ): PdfSecurityInspectionResult = withContext(Dispatchers.IO) {
        try {
            PDDocument.load(inputFile).use { doc ->
                val info = doc.documentInformation
                PdfSecurityInspectionResult(
                    isEncrypted = doc.isEncrypted,
                    requiresOpenPassword = false,
                    pageCount = doc.numberOfPages,
                    metadata = PdfMetadataSnapshot(
                        title = info?.title.orEmpty(),
                        author = info?.author.orEmpty(),
                        subject = info?.subject.orEmpty(),
                        keywords = info?.keywords.orEmpty(),
                        creator = info?.creator.orEmpty()
                    )
                )
            }
        } catch (_: InvalidPasswordException) {
            PdfSecurityInspectionResult(
                isEncrypted = true,
                requiresOpenPassword = true,
                pageCount = null,
                metadata = PdfMetadataSnapshot()
            )
        }
    }

    suspend fun addPasswordProtection(
        inputFile: File,
        userPassword: String,
        ownerPassword: String,
        allowPrint: Boolean,
        allowCopy: Boolean,
        allowModify: Boolean,
        outputFile: File,
        encryptionKeyLengthBits: Int = 128
    ): Int = withContext(Dispatchers.IO) {
        require(userPassword.isNotEmpty()) { "Password cannot be empty." }
        val keyLen = if (encryptionKeyLengthBits == 256) 256 else 128
        try {
            PDDocument.load(inputFile).use { doc ->
                val pages = doc.numberOfPages
                val ap = AccessPermission().apply {
                    setCanPrint(allowPrint)
                    setCanPrintDegraded(allowPrint)
                    setCanExtractContent(allowCopy)
                    setCanExtractForAccessibility(allowCopy || allowPrint)
                    setCanModify(allowModify)
                    setCanModifyAnnotations(allowModify)
                    setCanFillInForm(allowModify)
                    setCanAssembleDocument(allowModify)
                }
                val resolvedOwner = ownerPassword.ifBlank { userPassword }
                val spp = StandardProtectionPolicy(resolvedOwner, userPassword, ap).apply {
                    encryptionKeyLength = keyLen
                    isPreferAES = true
                    permissions = ap
                }
                doc.protect(spp)
                doc.save(outputFile)
                pages
            }
        } catch (_: InvalidPasswordException) {
            throw IllegalStateException("This PDF is already password-protected. Unlock it first before setting a new password.")
        }
    }

    suspend fun removePasswordProtection(
        inputFile: File,
        currentPassword: String,
        outputFile: File
    ): Int = withContext(Dispatchers.IO) {
        try {
            PDDocument.load(inputFile, currentPassword).use { doc ->
                val pages = doc.numberOfPages
                doc.isAllSecurityToBeRemoved = true
                doc.save(outputFile)
                pages
            }
        } catch (_: InvalidPasswordException) {
            throw IllegalArgumentException("Incorrect PDF password. Please check and try again.")
        }
    }

    suspend fun updateMetadata(
        inputFile: File,
        title: String,
        author: String,
        subject: String,
        keywords: String,
        outputFile: File,
        creator: String = "SF PDF Tools"
    ): Int = withContext(Dispatchers.IO) {
        try {
            PDDocument.load(inputFile).use { doc ->
                val pages = doc.numberOfPages
                val info = doc.documentInformation ?: PDDocumentInformation()
                info.title = title.trim().ifEmpty { null }
                info.author = author.trim().ifEmpty { null }
                info.subject = subject.trim().ifEmpty { null }
                info.keywords = keywords.trim().ifEmpty { null }
                info.creator = creator.trim().ifEmpty { null }
                doc.documentInformation = info
                doc.save(outputFile)
                pages
            }
        } catch (_: InvalidPasswordException) {
            throw IllegalStateException("This PDF is password-protected. Unlock it first before editing metadata.")
        }
    }

    // ===================== PDF UTILITIES =====================

    suspend fun addPageNumbers(
        inputFile: File,
        position: PageNumberPosition,
        outputFile: File
    ): Int = withContext(Dispatchers.IO) {
        PDDocument.load(inputFile).use { doc ->
            val total = doc.numberOfPages
            for (i in 0 until total) {
                val page = doc.getPage(i)
                val rect = page.mediaBox
                val label = "Page ${i + 1} of $total"
                val x = when (position) {
                    PageNumberPosition.BOTTOM_CENTER -> rect.width / 2f - 30f
                    PageNumberPosition.BOTTOM_RIGHT, PageNumberPosition.TOP_RIGHT -> rect.width - 96f
                }
                val y = when (position) {
                    PageNumberPosition.BOTTOM_CENTER, PageNumberPosition.BOTTOM_RIGHT -> 24f
                    PageNumberPosition.TOP_RIGHT -> rect.height - 28f
                }
                PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                    cs.setNonStrokingColor(71, 85, 105)
                    cs.beginText()
                    cs.setFont(PDType1Font.HELVETICA, 10f)
                    cs.newLineAtOffset(x, y)
                    cs.showText(label)
                    cs.endText()
                }
            }
            doc.save(outputFile)
            total
        }
    }

    suspend fun addWatermark(
        inputFile: File,
        watermarkText: String,
        opacity: Float = 0.25f,
        outputFile: File
    ): Int = withContext(Dispatchers.IO) {
        val safeText = PdfEditorEngine.sanitizeWinAnsi(watermarkText.ifBlank { "CONFIDENTIAL" })
        PDDocument.load(inputFile).use { doc ->
            for (i in 0 until doc.numberOfPages) {
                val page = doc.getPage(i)
                val rect = page.mediaBox
                PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                    cs.saveGraphicsState()
                    val gs = PDExtendedGraphicsState().apply {
                        nonStrokingAlphaConstant = opacity.coerceIn(0.08f, 0.8f)
                    }
                    cs.setGraphicsStateParameters(gs)
                    cs.setNonStrokingColor(29, 99, 237)
                    cs.beginText()
                    cs.setFont(PDType1Font.HELVETICA_BOLD, 44f)
                    cs.setTextMatrix(
                        Matrix.getRotateInstance(
                            Math.toRadians(42.0),
                            rect.width * 0.22f,
                            rect.height * 0.34f
                        )
                    )
                    cs.showText(safeText)
                    cs.endText()
                    cs.restoreGraphicsState()
                }
            }
            doc.save(outputFile)
            doc.numberOfPages
        }
    }

    suspend fun addHeaderAndFooter(
        inputFile: File,
        headerText: String,
        footerText: String,
        outputFile: File
    ): Int = withContext(Dispatchers.IO) {
        val safeHeader = PdfEditorEngine.sanitizeWinAnsi(headerText)
        val safeFooter = PdfEditorEngine.sanitizeWinAnsi(footerText)
        PDDocument.load(inputFile).use { doc ->
            for (i in 0 until doc.numberOfPages) {
                val page = doc.getPage(i)
                val rect = page.mediaBox
                PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                    cs.setNonStrokingColor(51, 65, 85)
                    if (safeHeader.isNotBlank()) {
                        cs.beginText()
                        cs.setFont(PDType1Font.HELVETICA_BOLD, 9.5f)
                        cs.newLineAtOffset(42f, rect.height - 26f)
                        cs.showText(safeHeader)
                        cs.endText()
                    }
                    if (safeFooter.isNotBlank()) {
                        cs.beginText()
                        cs.setFont(PDType1Font.HELVETICA, 9f)
                        cs.newLineAtOffset(42f, 22f)
                        cs.showText(safeFooter)
                        cs.endText()
                    }
                }
            }
            doc.save(outputFile)
            doc.numberOfPages
        }
    }

    /**
     * Attempts lenient PDF cross-reference repair by rebuilding pages into a clean fresh PDDocument.
     */
    suspend fun repairPdf(inputFile: File, outputFile: File): Int = withContext(Dispatchers.IO) {
        PDDocument.load(inputFile, MemoryUsageSetting.setupTempFileOnly()).use { src ->
            PDDocument().use { clean ->
                for (i in 0 until src.numberOfPages) {
                    clean.importPage(src.getPage(i))
                }
                clean.save(outputFile)
                clean.numberOfPages
            }
        }
    }

    fun parsePageSpec(spec: String, maxPage: Int): List<Int> {
        val result = mutableListOf<Int>()
        spec.split(",").map { it.trim() }.filter { it.isNotEmpty() }.forEach { part ->
            if ("-" in part) {
                val bounds = part.split("-").mapNotNull { it.trim().toIntOrNull() }
                if (bounds.size == 2) {
                    val s = bounds[0].coerceIn(1, maxPage)
                    val e = bounds[1].coerceIn(s, maxPage)
                    for (p in s..e) result.add(p)
                }
            } else {
                part.toIntOrNull()?.takeIf { it in 1..maxPage }?.let { result.add(it) }
            }
        }
        return result
    }

    private fun ZipOutputStream.putEntryText(name: String, content: String) {
        putNextEntry(ZipEntry(name))
        write(content.toByteArray(Charsets.UTF_8))
        closeEntry()
    }

    private fun xmlEscape(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    private fun excelColLetter(index: Int): String {
        var n = index
        val sb = StringBuilder()
        while (n >= 0) {
            sb.append(('A' + (n % 26)))
            n = n / 26 - 1
        }
        return sb.reverse().toString()
    }
}
