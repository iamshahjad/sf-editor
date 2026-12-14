package com.example.ocr

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.example.pdfeditor.PdfEditorEngine
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.state.RenderingMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import kotlin.math.min

enum class OcrLanguage(val label: String) {
    ENGLISH_LATIN("English / Latin"),
    HINDI_DEVANAGARI("Hindi (हिन्दी)"),
    MULTILINGUAL("Multilingual (EN + HI)"),
    HANDWRITING_NOTES("Handwriting (Notes)")
}

data class OcrLineBox(
    val text: String,
    val rect: Rect
)

data class OcrPageResult(
    val fullText: String,
    val lines: List<OcrLineBox>,
    val imageWidth: Int,
    val imageHeight: Int
)

/**
 * 100% On-Device Offline OCR powered by bundled Google ML Kit Latin + Devanagari recognizers.
 */
object OcrEngine {

    suspend fun recognizeBitmap(bitmap: Bitmap, language: OcrLanguage): OcrPageResult =
        withContext(Dispatchers.Default) {
            val image = InputImage.fromBitmap(bitmap, 0)
            when (language) {
                OcrLanguage.ENGLISH_LATIN -> runLatin(image, bitmap.width, bitmap.height)
                OcrLanguage.HINDI_DEVANAGARI -> runDevanagari(image, bitmap.width, bitmap.height)
                OcrLanguage.MULTILINGUAL -> {
                    val latin = runLatin(image, bitmap.width, bitmap.height)
                    val hindi = runDevanagari(image, bitmap.width, bitmap.height)
                    val combinedText = buildString {
                        if (latin.fullText.isNotBlank()) append(latin.fullText)
                        if (hindi.fullText.isNotBlank() && hindi.fullText != latin.fullText) {
                            if (isNotEmpty()) append("\n\n--- Devanagari / Hindi ---\n")
                            append(hindi.fullText)
                        }
                    }
                    OcrPageResult(
                        fullText = combinedText,
                        lines = (latin.lines + hindi.lines).distinctBy { it.text },
                        imageWidth = bitmap.width,
                        imageHeight = bitmap.height
                    )
                }
                OcrLanguage.HANDWRITING_NOTES -> {
                    val enhanced = preprocessHandwritingBitmap(bitmap)
                    try {
                        val handImg = InputImage.fromBitmap(enhanced, 0)
                        val latin = runLatin(handImg, bitmap.width, bitmap.height)
                        val hindi = runDevanagari(handImg, bitmap.width, bitmap.height)
                        val combinedText = buildString {
                            if (latin.fullText.isNotBlank()) append(latin.fullText)
                            if (hindi.fullText.isNotBlank() && hindi.fullText != latin.fullText) {
                                if (isNotEmpty()) append("\n\n--- Devanagari / Hindi ---\n")
                                append(hindi.fullText)
                            }
                        }
                        OcrPageResult(
                            fullText = combinedText,
                            lines = (latin.lines + hindi.lines).distinctBy { it.text },
                            imageWidth = bitmap.width,
                            imageHeight = bitmap.height
                        )
                    } finally {
                        if (enhanced !== bitmap && !enhanced.isRecycled) enhanced.recycle()
                    }
                }
            }
        }

    /**
     * Enhances handwritten pen ink against paper background (and suppresses light notebook lines)
     * before feeding the bitmap into on-device ML Kit recognizers.
     */
    private fun preprocessHandwritingBitmap(src: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val cm = ColorMatrix().apply {
            setSaturation(0f) // Convert to clean grayscale
            val contrast = 1.48f
            val brightness = -38f
            postConcat(
                ColorMatrix(
                    floatArrayOf(
                        contrast, 0f, 0f, 0f, brightness,
                        0f, contrast, 0f, 0f, brightness,
                        0f, 0f, contrast, 0f, brightness,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(cm)
        }
        canvas.drawBitmap(src, 0f, 0f, paint)
        return out
    }

    private suspend fun runLatin(image: InputImage, w: Int, h: Int): OcrPageResult {
        val client = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        return try {
            val res = client.process(image).await()
            val lines = res.textBlocks.flatMap { block ->
                block.lines.mapNotNull { line ->
                    line.boundingBox?.let { OcrLineBox(line.text, it) }
                }
            }
            OcrPageResult(res.text.trim(), lines, w, h)
        } finally {
            client.close()
        }
    }

    private suspend fun runDevanagari(image: InputImage, w: Int, h: Int): OcrPageResult {
        val client = TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())
        return try {
            val res = client.process(image).await()
            val lines = res.textBlocks.flatMap { block ->
                block.lines.mapNotNull { line ->
                    line.boundingBox?.let { OcrLineBox(line.text, it) }
                }
            }
            OcrPageResult(res.text.trim(), lines, w, h)
        } finally {
            client.close()
        }
    }

    suspend fun recognizePdfPages(
        pdfFile: File,
        language: OcrLanguage,
        maxPages: Int = 25
    ): Pair<String, List<Pair<Bitmap, OcrPageResult>>> = withContext(Dispatchers.IO) {
        val fullBuilder = StringBuilder()
        val renderedPages = mutableListOf<Pair<Bitmap, OcrPageResult>>()
        ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                val count = min(renderer.pageCount, maxPages)
                for (i in 0 until count) {
                    renderer.openPage(i).use { page ->
                        val w = 1200
                        val h = (w * (page.height.toFloat() / page.width.coerceAtLeast(1))).toInt().coerceAtLeast(200)
                        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        Canvas(bmp).drawColor(Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        val ocr = recognizeBitmap(bmp, language)
                        renderedPages.add(bmp to ocr)
                        if (fullBuilder.isNotEmpty()) fullBuilder.append("\n\n")
                        fullBuilder.append("=== Page ${i + 1} ===\n")
                        fullBuilder.append(ocr.fullText.ifBlank { "(No text detected)" })
                    }
                }
            }
        }
        fullBuilder.toString() to renderedPages
    }

    /**
     * Generates a real Searchable PDF by drawing the scanned page image and overlaying
     * an invisible PDF text layer (RenderingMode.NEITHER) aligned to ML Kit OCR bounding boxes.
     */
    suspend fun createSearchablePdf(
        pages: List<Pair<Bitmap, OcrPageResult>>,
        outputPdfFile: File
    ): Int = withContext(Dispatchers.IO) {
        require(pages.isNotEmpty()) { "No OCR pages available to build searchable PDF." }
        PDDocument().use { doc ->
            for ((bmp, ocr) in pages) {
                val pageRect = PDRectangle.A4
                val page = PDPage(pageRect)
                doc.addPage(page)

                val scale = min(pageRect.width / bmp.width, pageRect.height / bmp.height)
                val drawW = bmp.width * scale
                val drawH = bmp.height * scale
                val offsetX = (pageRect.width - drawW) / 2f
                val offsetY = (pageRect.height - drawH) / 2f

                val pdImg = JPEGFactory.createFromImage(doc, bmp, 0.88f)
                PDPageContentStream(doc, page).use { cs ->
                    cs.drawImage(pdImg, offsetX, offsetY, drawW, drawH)

                    // Invisible searchable text layer aligned to recognized line boxes
                    cs.setRenderingMode(RenderingMode.NEITHER)
                    ocr.lines.forEach { line ->
                        val clean = PdfEditorEngine.sanitizeWinAnsi(line.text).trim()
                        if (clean.isNotEmpty()) {
                            val pdfX = offsetX + line.rect.left * scale
                            val pdfY = offsetY + (bmp.height - line.rect.bottom) * scale
                            val estFontSize = (line.rect.height() * scale * 0.85f).coerceIn(6f, 28f)
                            cs.beginText()
                            cs.setFont(PDType1Font.HELVETICA, estFontSize)
                            cs.newLineAtOffset(pdfX, pdfY)
                            cs.showText(clean)
                            cs.endText()
                        }
                    }
                }
            }
            doc.save(outputPdfFile)
            doc.numberOfPages
        }
    }
}
