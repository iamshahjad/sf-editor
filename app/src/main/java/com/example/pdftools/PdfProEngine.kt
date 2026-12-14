package com.example.pdftools

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDCheckBox
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDChoice
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDRadioButton
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDTextField
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.min

/** Normalized [0f..1f] rectangle in top-left screen coordinates. */
data class NormalizedRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    fun normalized(): NormalizedRect {
        val l = min(left, right).coerceIn(0f, 1f)
        val r = max(left, right).coerceIn(0f, 1f)
        val t = min(top, bottom).coerceIn(0f, 1f)
        val b = max(top, bottom).coerceIn(0f, 1f)
        return NormalizedRect(l, t, r, b)
    }

    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
}

enum class PdfFormFieldType { TEXT, CHECKBOX, RADIO, CHOICE }

data class PdfFormFieldItem(
    val fullyQualifiedName: String,
    val label: String,
    val type: PdfFormFieldType,
    val value: String,
    val isChecked: Boolean = false,
    val options: List<String> = emptyList(),
    val readOnly: Boolean = false
)

data class FreeFormTextPlacement(
    val pageIndex: Int,
    val text: String,
    val xFraction: Float,
    val yFraction: Float,
    val fontSizePt: Float = 13f
)

enum class BatchPdfOperation(val label: String, val subtitle: String) {
    MERGE("Batch Merge", "Combine all selected PDFs into 1 file"),
    COMPRESS("Batch Compress", "Reduce size of every selected PDF"),
    ROTATE("Batch Rotate", "Rotate all pages of every selected PDF"),
    WATERMARK("Batch Watermark", "Stamp watermark on every selected PDF"),
    RENAME("Batch Rename", "Cleanly prefix & number every selected PDF")
}

object PdfProEngine {

    /**
     * Inspects interactive AcroForm fields (text boxes, checkboxes, radio buttons, dropdowns).
     */
    suspend fun inspectFormFields(pdfFile: File): List<PdfFormFieldItem> = withContext(Dispatchers.IO) {
        PDDocument.load(pdfFile).use { doc ->
            val acroForm = doc.documentCatalog.acroForm ?: return@withContext emptyList()
            val result = mutableListOf<PdfFormFieldItem>()
            for (field in acroForm.fieldTree) {
                val fqName = field.fullyQualifiedName ?: continue
                val label = field.alternateFieldName?.takeIf { it.isNotBlank() }
                    ?: field.partialName?.takeIf { it.isNotBlank() }
                    ?: fqName
                when (field) {
                    is PDTextField -> {
                        result.add(
                            PdfFormFieldItem(
                                fullyQualifiedName = fqName,
                                label = label,
                                type = PdfFormFieldType.TEXT,
                                value = field.valueAsString.orEmpty(),
                                readOnly = field.isReadOnly
                            )
                        )
                    }
                    is PDCheckBox -> {
                        result.add(
                            PdfFormFieldItem(
                                fullyQualifiedName = fqName,
                                label = label,
                                type = PdfFormFieldType.CHECKBOX,
                                value = if (field.isChecked) "Yes" else "Off",
                                isChecked = field.isChecked,
                                readOnly = field.isReadOnly
                            )
                        )
                    }
                    is PDRadioButton -> {
                        val opts = runCatching { field.onValues.toList() }.getOrDefault(emptyList())
                        result.add(
                            PdfFormFieldItem(
                                fullyQualifiedName = fqName,
                                label = label,
                                type = PdfFormFieldType.RADIO,
                                value = field.valueAsString.orEmpty(),
                                options = opts,
                                readOnly = field.isReadOnly
                            )
                        )
                    }
                    is PDChoice -> {
                        val opts = runCatching { field.options.orEmpty() }.getOrDefault(emptyList())
                        result.add(
                            PdfFormFieldItem(
                                fullyQualifiedName = fqName,
                                label = label,
                                type = PdfFormFieldType.CHOICE,
                                value = field.valueAsString.orEmpty(),
                                options = opts,
                                readOnly = field.isReadOnly
                            )
                        )
                    }
                }
            }
            result
        }
    }

    /**
     * Writes updated interactive AcroForm values + optional free-text placements into the PDF,
     * with optional permanent flattening.
     */
    suspend fun fillPdfForm(
        inputFile: File,
        textValues: Map<String, String>,
        checkboxValues: Map<String, Boolean>,
        freeTexts: List<FreeFormTextPlacement>,
        flattenAfterFill: Boolean,
        outputFile: File
    ): Int = withContext(Dispatchers.IO) {
        PDDocument.load(inputFile).use { doc ->
            val acroForm = doc.documentCatalog.acroForm
            if (acroForm != null) {
                acroForm.needAppearances = true
                for (field in acroForm.fieldTree) {
                    val fqName = field.fullyQualifiedName ?: continue
                    if (field.isReadOnly) continue
                    runCatching {
                        when (field) {
                            is PDTextField -> {
                                textValues[fqName]?.let { field.value = it }
                            }
                            is PDCheckBox -> {
                                checkboxValues[fqName]?.let { checked ->
                                    if (checked) field.check() else field.unCheck()
                                }
                            }
                            is PDRadioButton -> {
                                textValues[fqName]?.takeIf { it.isNotBlank() }?.let { field.setValue(it) }
                            }
                            is PDChoice -> {
                                textValues[fqName]?.takeIf { it.isNotBlank() }?.let { field.setValue(it) }
                            }
                        }
                    }
                }
                if (flattenAfterFill) {
                    runCatching { acroForm.flatten() }
                }
            }

            // Apply optional free-text placements (useful for non-AcroForm flat PDF forms)
            freeTexts.groupBy { it.pageIndex }.forEach { (pageIdx, items) ->
                if (pageIdx in 0 until doc.numberOfPages) {
                    val page = doc.getPage(pageIdx)
                    val box = page.cropBox ?: page.mediaBox
                    PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                        for (item in items) {
                            val clean = item.text.replace(Regex("[^\\x20-\\x7E]"), " ").trim()
                            if (clean.isEmpty()) continue
                            val pdfX = box.lowerLeftX + (item.xFraction.coerceIn(0.02f, 0.92f) * box.width)
                            val pdfY = box.lowerLeftY + ((1f - item.yFraction.coerceIn(0.04f, 0.96f)) * box.height)
                            cs.beginText()
                            cs.setNonStrokingColor(17, 24, 39)
                            cs.setFont(PDType1Font.HELVETICA_BOLD, item.fontSizePt.coerceIn(8f, 28f))
                            cs.newLineAtOffset(pdfX, pdfY)
                            cs.showText(clean)
                            cs.endText()
                        }
                    }
                }
            }

            doc.save(outputFile)
            doc.numberOfPages
        }
    }

    /**
     * Locates normalized bounding boxes for every occurrence of a sensitive keyword across all PDF pages.
     */
    suspend fun findTextRedactionBoxes(
        inputFile: File,
        keyword: String
    ): Map<Int, List<NormalizedRect>> = withContext(Dispatchers.IO) {
        val needle = keyword.trim()
        if (needle.isEmpty()) return@withContext emptyMap()
        val found = mutableMapOf<Int, MutableList<NormalizedRect>>()

        PDDocument.load(inputFile).use { doc ->
            for (pageIndex in 0 until doc.numberOfPages) {
                val page = doc.getPage(pageIndex)
                val box = page.cropBox ?: page.mediaBox
                val pageW = box.width.coerceAtLeast(1f)
                val pageH = box.height.coerceAtLeast(1f)
                val pageHits = mutableListOf<NormalizedRect>()

                val stripper = object : PDFTextStripper() {
                    override fun writeString(text: String?, textPositions: MutableList<TextPosition>?) {
                        if (text.isNullOrEmpty() || textPositions.isNullOrEmpty()) return
                        val lowerLine = text.lowercase()
                        val lowerNeedle = needle.lowercase()
                        var startIdx = lowerLine.indexOf(lowerNeedle)
                        while (startIdx >= 0) {
                            val endIdx = (startIdx + lowerNeedle.length - 1).coerceAtMost(textPositions.lastIndex)
                            if (startIdx <= endIdx) {
                                var minX = Float.MAX_VALUE
                                var maxX = Float.MIN_VALUE
                                var minY = Float.MAX_VALUE
                                var maxY = Float.MIN_VALUE
                                for (i in startIdx..endIdx) {
                                    val tp = textPositions[i]
                                    minX = min(minX, tp.xDirAdj)
                                    maxX = max(maxX, tp.xDirAdj + tp.widthDirAdj)
                                    minY = min(minY, tp.yDirAdj - tp.heightDir)
                                    maxY = max(maxY, tp.yDirAdj + tp.heightDir * 0.35f)
                                }
                                if (minX < maxX && minY < maxY) {
                                    val padX = 3f
                                    val padY = 2.5f
                                    pageHits.add(
                                        NormalizedRect(
                                            left = ((minX - padX) / pageW).coerceIn(0f, 1f),
                                            top = ((minY - padY) / pageH).coerceIn(0f, 1f),
                                            right = ((maxX + padX) / pageW).coerceIn(0f, 1f),
                                            bottom = ((maxY + padY) / pageH).coerceIn(0f, 1f)
                                        )
                                    )
                                }
                            }
                            startIdx = lowerLine.indexOf(lowerNeedle, startIdx + lowerNeedle.length)
                        }
                    }
                }
                stripper.startPage = pageIndex + 1
                stripper.endPage = pageIndex + 1
                stripper.getText(doc)
                if (pageHits.isNotEmpty()) {
                    found[pageIndex] = pageHits
                }
            }
        }
        found
    }

    /**
     * TRUE PERMANENT PDF REDACTION:
     * Renders every redacted page at high DPI, burns opaque black pixels over every redaction box,
     * and rebuilds the page as a static image-only PDF page so hidden text is completely stripped
     * and CANNOT be selected, copied, or extracted from the PDF content stream.
     */
    suspend fun applyPermanentRedaction(
        inputFile: File,
        redactionsByPage: Map<Int, List<NormalizedRect>>,
        scrubKeywords: List<String> = emptyList(),
        outputFile: File
    ): Int = withContext(Dispatchers.IO) {
        val activePages = redactionsByPage.filterValues { it.isNotEmpty() }
        require(activePages.isNotEmpty()) { "Mark at least one region or keyword to redact." }

        ParcelFileDescriptor.open(inputFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                PDDocument.load(inputFile).use { srcDoc ->
                    PDDocument().use { outDoc ->
                        // Scrub sensitive keywords from document metadata too
                        val srcInfo = srcDoc.documentInformation
                        if (srcInfo != null) {
                            fun scrub(s: String?): String {
                                var cur = s.orEmpty()
                                scrubKeywords.filter { it.isNotBlank() }.forEach { kw ->
                                    cur = cur.replace(kw, "[REDACTED]", ignoreCase = true)
                                }
                                return cur
                            }
                            outDoc.documentInformation.title = scrub(srcInfo.title)
                            outDoc.documentInformation.author = scrub(srcInfo.author)
                            outDoc.documentInformation.subject = scrub(srcInfo.subject)
                            outDoc.documentInformation.keywords = scrub(srcInfo.keywords)
                        }

                        val blackPaint = Paint().apply {
                            color = Color.BLACK
                            style = Paint.Style.FILL
                            isAntiAlias = false
                        }

                        for (pageIdx in 0 until srcDoc.numberOfPages) {
                            val pageRects = activePages[pageIdx]
                            if (pageRects.isNullOrEmpty() || pageIdx >= renderer.pageCount) {
                                // Unredacted page: preserve original vector quality
                                outDoc.importPage(srcDoc.getPage(pageIdx))
                            } else {
                                // Redacted page: rasterize + permanently burn black boxes + strip all text streams
                                renderer.openPage(pageIdx).use { rPage ->
                                    val srcPage = srcDoc.getPage(pageIdx)
                                    val origRect = srcPage.cropBox ?: srcPage.mediaBox
                                    val targetW = 1650
                                    val aspect = rPage.height.toFloat() / rPage.width.coerceAtLeast(1)
                                    val targetH = (targetW * aspect).toInt().coerceAtLeast(240)
                                    val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                                    try {
                                        val canvas = Canvas(bmp)
                                        canvas.drawColor(Color.WHITE)
                                        rPage.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                                        for (norm in pageRects) {
                                            val r = norm.normalized()
                                            canvas.drawRect(
                                                r.left * targetW,
                                                r.top * targetH,
                                                r.right * targetW,
                                                r.bottom * targetH,
                                                blackPaint
                                            )
                                        }
                                        val pageW = if (srcPage.rotation % 180 == 90) origRect.height else origRect.width
                                        val pageH = if (srcPage.rotation % 180 == 90) origRect.width else origRect.height
                                        val staticPage = PDPage(PDRectangle(pageW, pageH))
                                        outDoc.addPage(staticPage)
                                        val pdImage = JPEGFactory.createFromImage(outDoc, bmp, 0.92f)
                                        PDPageContentStream(outDoc, staticPage).use { cs ->
                                            cs.drawImage(pdImage, 0f, 0f, pageW, pageH)
                                        }
                                    } finally {
                                        bmp.recycle()
                                    }
                                }
                            }
                        }
                        outDoc.save(outputFile)
                        outDoc.numberOfPages
                    }
                }
            }
        }
    }

    /**
     * Crops single or all PDF pages to custom normalized bounding box [0..1] in top-left visual coordinates.
     */
    suspend fun cropPdfPages(
        inputFile: File,
        cropRect: NormalizedRect,
        applyToAllPages: Boolean,
        targetPageIndices0Based: Set<Int>,
        outputFile: File
    ): Int = withContext(Dispatchers.IO) {
        val norm = cropRect.normalized()
        require(norm.width >= 0.08f && norm.height >= 0.08f) {
            "Crop area is too small. Select at least 10% of the page."
        }
        PDDocument.load(inputFile).use { doc ->
            for (i in 0 until doc.numberOfPages) {
                if (!applyToAllPages && i !in targetPageIndices0Based) continue
                val page = doc.getPage(i)
                val base = page.cropBox ?: page.mediaBox
                val rot = ((page.rotation % 360) + 360) % 360
                // Convert visual top-left normalized rect to PDF bottom-left coordinates
                val newBox = when (rot) {
                    90 -> {
                        val llx = base.lowerLeftX + norm.top * base.width
                        val urx = base.lowerLeftX + norm.bottom * base.width
                        val lly = base.lowerLeftY + norm.left * base.height
                        val ury = base.lowerLeftY + norm.right * base.height
                        PDRectangle(llx, lly, (urx - llx).coerceAtLeast(24f), (ury - lly).coerceAtLeast(24f))
                    }
                    180 -> {
                        val llx = base.lowerLeftX + (1f - norm.right) * base.width
                        val urx = base.lowerLeftX + (1f - norm.left) * base.width
                        val lly = base.lowerLeftY + norm.top * base.height
                        val ury = base.lowerLeftY + norm.bottom * base.height
                        PDRectangle(llx, lly, (urx - llx).coerceAtLeast(24f), (ury - lly).coerceAtLeast(24f))
                    }
                    270 -> {
                        val llx = base.lowerLeftX + (1f - norm.bottom) * base.width
                        val urx = base.lowerLeftX + (1f - norm.top) * base.width
                        val lly = base.lowerLeftY + (1f - norm.right) * base.height
                        val ury = base.lowerLeftY + (1f - norm.left) * base.height
                        PDRectangle(llx, lly, (urx - llx).coerceAtLeast(24f), (ury - lly).coerceAtLeast(24f))
                    }
                    else -> {
                        val llx = base.lowerLeftX + norm.left * base.width
                        val urx = base.lowerLeftX + norm.right * base.width
                        val lly = base.lowerLeftY + (1f - norm.bottom) * base.height
                        val ury = base.lowerLeftY + (1f - norm.top) * base.height
                        PDRectangle(llx, lly, (urx - llx).coerceAtLeast(24f), (ury - lly).coerceAtLeast(24f))
                    }
                }
                page.cropBox = newBox
                page.mediaBox = newBox
            }
            doc.save(outputFile)
            doc.numberOfPages
        }
    }

    /**
     * Permanently flattens PDF form fields, annotations, and signatures into static pages.
     * - deepRasterize = false: flattens AcroForm widgets & removes interactive annotations while keeping vector text.
     * - deepRasterize = true: renders every page to high-DPI static print-safe image pages so nothing is editable.
     */
    suspend fun flattenPdf(
        inputFile: File,
        deepRasterize: Boolean,
        outputFile: File
    ): Int = withContext(Dispatchers.IO) {
        if (!deepRasterize) {
            PDDocument.load(inputFile).use { doc ->
                doc.documentCatalog.acroForm?.let { acroForm ->
                    runCatching { acroForm.flatten() }
                }
                for (i in 0 until doc.numberOfPages) {
                    val page = doc.getPage(i)
                    // Strip remaining interactive widget/comment annotations after appearance bake
                    val nonWidgets = page.annotations.filter { it.subtype.equals("Link", ignoreCase = true) }
                    page.annotations = nonWidgets
                }
                doc.save(outputFile)
                return@withContext doc.numberOfPages
            }
        }

        // Deep print-safe static rasterize flatten (bakes all forms, annotations, highlights & signatures permanently)
        ParcelFileDescriptor.open(inputFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                PDDocument().use { outDoc ->
                    for (i in 0 until renderer.pageCount) {
                        renderer.openPage(i).use { rPage ->
                            val targetW = 1650
                            val aspect = rPage.height.toFloat() / rPage.width.coerceAtLeast(1)
                            val targetH = (targetW * aspect).toInt().coerceAtLeast(240)
                            val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.RGB_565)
                            try {
                                Canvas(bmp).drawColor(Color.WHITE)
                                rPage.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                                val pageRect = PDRectangle(rPage.width.toFloat(), rPage.height.toFloat())
                                val page = PDPage(pageRect)
                                outDoc.addPage(page)
                                val pdImage = JPEGFactory.createFromImage(outDoc, bmp, 0.90f)
                                PDPageContentStream(outDoc, page).use { cs ->
                                    cs.drawImage(pdImage, 0f, 0f, pageRect.width, pageRect.height)
                                }
                            } finally {
                                bmp.recycle()
                            }
                        }
                    }
                    outDoc.save(outputFile)
                    outDoc.numberOfPages
                }
            }
        }
    }

    /**
     * Renders a single PDF page preview bitmap safely for Form Filler / Redaction / Crop workspaces.
     */
    suspend fun renderPdfPagePreview(
        pdfFile: File,
        pageIndex: Int,
        maxWidthPx: Int = 1100
    ): Pair<Bitmap?, Int> = withContext(Dispatchers.IO) {
        ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                val total = renderer.pageCount
                if (total <= 0) return@withContext null to 0
                val safeIdx = pageIndex.coerceIn(0, total - 1)
                renderer.openPage(safeIdx).use { page ->
                    val aspect = page.height.toFloat() / page.width.coerceAtLeast(1)
                    val w = maxWidthPx
                    val h = (w * aspect).toInt().coerceAtLeast(200)
                    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    Canvas(bmp).drawColor(Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bmp to total
                }
            }
        }
    }
}
