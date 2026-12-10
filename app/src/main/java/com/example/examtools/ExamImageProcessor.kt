package com.example.examtools

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 100% offline deterministic image processing & print-sheet PDF engine
 * for Exam & Application Tools (Photo, Signature, Left/Right Thumb, Passport Photo).
 */
object ExamImageProcessor {

    fun processImage(source: Bitmap, config: ExamImageConfig): ProcessedImageResult {
        val safeW = config.targetWidthPx.coerceIn(48, 2400)
        val safeH = config.targetHeightPx.coerceIn(48, 2400)
        val maxBytes = max(4, config.maxKb) * 1024

        // 1. Rotate if requested
        val rotated = rotateBitmap(source, config.rotationDegrees)

        // 2. Compose onto target dimensions (center-crop or fit-within on white/studio canvas)
        val composed = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(composed)
        val bgColor = config.backgroundStyle.argbColor ?: Color.WHITE
        canvas.drawColor(bgColor)

        val hasCaptionStrip = config.captionName.isNotBlank() || config.captionDate.isNotBlank()
        val stripHeight = if (hasCaptionStrip) max(26, (safeH * 0.14f).roundToInt()) else 0
        val photoAreaH = max(24, safeH - stripHeight)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if (config.contrastBoost != 1.0f && !config.enhanceInkAndWhitenBg) {
            val c = config.contrastBoost.coerceIn(0.6f, 2.0f)
            val t = (-0.5f * c + 0.5f) * 255f
            paint.colorFilter = ColorMatrixColorFilter(
                ColorMatrix(
                    floatArrayOf(
                        c, 0f, 0f, 0f, t,
                        0f, c, 0f, 0f, t,
                        0f, 0f, c, 0f, t,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
        }

        if (config.centerCropToAspect) {
            val targetAspect = safeW.toFloat() / photoAreaH.toFloat()
            val srcAspect = rotated.width.toFloat() / max(1, rotated.height).toFloat()
            val srcRect = if (srcAspect > targetAspect) {
                val cropW = (rotated.height * targetAspect).roundToInt().coerceIn(1, rotated.width)
                val left = (rotated.width - cropW) / 2
                Rect(left, 0, left + cropW, rotated.height)
            } else {
                val cropH = (rotated.width / targetAspect).roundToInt().coerceIn(1, rotated.height)
                val top = (rotated.height - cropH) / 2
                Rect(0, top, rotated.width, top + cropH)
            }
            canvas.drawBitmap(rotated, srcRect, Rect(0, 0, safeW, photoAreaH), paint)
        } else {
            val scale = min(
                safeW.toFloat() / max(1, rotated.width).toFloat(),
                photoAreaH.toFloat() / max(1, rotated.height).toFloat()
            )
            val dstW = (rotated.width * scale).roundToInt()
            val dstH = (rotated.height * scale).roundToInt()
            val left = (safeW - dstW) / 2f
            val top = (photoAreaH - dstH) / 2f
            canvas.drawBitmap(
                rotated,
                null,
                RectF(left, top, left + dstW, top + dstH),
                paint
            )
        }

        if (rotated !== source) {
            rotated.recycle()
        }

        // 3. Optional background whitening & ink enhancement (Signature / Thumb impression)
        if (config.enhanceInkAndWhitenBg) {
            enhanceInkAndCleanBackground(
                bitmap = composed,
                heightLimit = photoAreaH,
                preserveColorInk = config.toolType == ExamImageToolType.THUMB_RESIZER
            )
        }

        // 4. Optional Name & Date strip (common on Indian Govt / SSC / Passport forms)
        if (hasCaptionStrip) {
            drawCaptionStrip(
                canvas = canvas,
                width = safeW,
                photoAreaHeight = photoAreaH,
                stripHeight = stripHeight,
                name = config.captionName.trim(),
                date = config.captionDate.trim()
            )
        }

        // 5. Optional crisp studio border
        if (config.addStudioBorder) {
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                color = Color.rgb(30, 41, 59)
                strokeWidth = max(2f, min(safeW, safeH) * 0.008f)
            }
            val half = borderPaint.strokeWidth / 2f
            canvas.drawRect(half, half, safeW - half, safeH - half, borderPaint)
        }

        // 6. Binary search JPEG quality to fit cleanly under maxKb with highest visual fidelity
        val (jpegBytes, qualityUsed) = compressToTargetMaxBytes(composed, maxBytes)

        // Decode actual compressed bytes for true WYSIWYG preview
        val preview = BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size) ?: composed
        if (preview !== composed) {
            composed.recycle()
        }

        return ProcessedImageResult(
            previewBitmap = preview,
            jpegBytes = jpegBytes,
            widthPx = safeW,
            heightPx = safeH,
            qualityUsed = qualityUsed
        )
    }

    /**
     * Generates a print-ready A4 or 4x6 PDF sheet containing neatly tiled passport photos
     * with subtle dashed/thin cutting guides at exact millimeter dimensions.
     */
    fun generatePassportSheetPdf(
        photoBytes: ByteArray,
        layout: PassportSheetLayout,
        outputFile: File
    ): File {
        val bitmap = BitmapFactory.decodeByteArray(photoBytes, 0, photoBytes.size)
            ?: throw IllegalStateException("Unable to decode processed photo for PDF sheet.")

        PDDocument().use { document ->
            val pageRect = PDRectangle(layout.pageWidthPt, layout.pageHeightPt)
            val page = PDPage(pageRect)
            document.addPage(page)

            val pdImage = JPEGFactory.createFromImage(document, bitmap, 0.94f)
            val photoW = layout.photoWidthMm * 72f / 25.4f
            val photoH = layout.photoHeightMm * 72f / 25.4f
            val gap = 10f

            val totalGridW = layout.columns * photoW + (layout.columns - 1) * gap
            val totalGridH = layout.rows * photoH + (layout.rows - 1) * gap
            val startX = max(12f, (layout.pageWidthPt - totalGridW) / 2f)
            val startY = max(12f, (layout.pageHeightPt - totalGridH) / 2f)

            PDPageContentStream(document, page).use { cs ->
                // Clean white page background
                cs.setNonStrokingColor(255, 255, 255)
                cs.addRect(0f, 0f, layout.pageWidthPt, layout.pageHeightPt)
                cs.fill()

                cs.setStrokingColor(180, 190, 205)
                cs.setLineWidth(0.5f)

                for (r in 0 until layout.rows) {
                    for (c in 0 until layout.columns) {
                        val x = startX + c * (photoW + gap)
                        val y = startY + (layout.rows - 1 - r) * (photoH + gap)
                        cs.drawImage(pdImage, x, y, photoW, photoH)
                        // Subtle cutting outline
                        cs.addRect(x, y, photoW, photoH)
                        cs.stroke()
                    }
                }
            }
            document.save(outputFile)
        }
        bitmap.recycle()
        return outputFile
    }

    private fun rotateBitmap(source: Bitmap, degrees: Int): Bitmap {
        val normalized = ((degrees % 360) + 360) % 360
        if (normalized == 0) return source
        val matrix = Matrix().apply { postRotate(normalized.toFloat()) }
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }

    /**
     * Cleans off-white / gray paper backgrounds to crisp #FFFFFF while darkening
     * ink strokes (black or blue ink) for clear portal signatures & thumb impressions.
     */
    private fun enhanceInkAndCleanBackground(
        bitmap: Bitmap,
        heightLimit: Int,
        preserveColorInk: Boolean
    ) {
        val w = bitmap.width
        val h = heightLimit.coerceIn(1, bitmap.height)
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

        // Compute adaptive paper background threshold from top luminance quartile
        var lumSum = 0L
        val step = max(1, pixels.size / 1500)
        var samples = 0
        var i = 0
        while (i < pixels.size) {
            val px = pixels[i]
            val r = (px shr 16) and 0xFF
            val g = (px shr 8) and 0xFF
            val b = px and 0xFF
            lumSum += (r * 299 + g * 587 + b * 114) / 1000
            samples++
            i += step
        }
        val avgLum = if (samples > 0) (lumSum / samples).toInt() else 200
        val whiteCutoff = (avgLum - 18).coerceIn(145, 225)

        for (idx in pixels.indices) {
            val px = pixels[idx]
            val r = (px shr 16) and 0xFF
            val g = (px shr 8) and 0xFF
            val b = px and 0xFF
            val lum = (r * 299 + g * 587 + b * 114) / 1000
            val maxChannel = max(r, max(g, b))
            val minChannel = min(r, min(g, b))
            val saturation = maxChannel - minChannel

            if (lum >= whiteCutoff && saturation < 28) {
                pixels[idx] = Color.WHITE
            } else {
                // Deepen ink strokes
                val factor = 0.72f
                val nr = (r * factor).toInt().coerceIn(0, 255)
                val ng = (g * factor).toInt().coerceIn(0, 255)
                val nb = (b * factor).toInt().coerceIn(0, 255)
                pixels[idx] = if (preserveColorInk) {
                    Color.rgb(nr, ng, nb)
                } else {
                    // Crisp signature ink (keep deep blue/black tint)
                    val gray = ((nr * 299 + ng * 587 + nb * 114) / 1000).coerceIn(0, 220)
                    if (nb > nr + 25) Color.rgb(nr, ng, nb) else Color.rgb(gray, gray, gray)
                }
            }
        }
        bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
    }

    private fun drawCaptionStrip(
        canvas: Canvas,
        width: Int,
        photoAreaHeight: Int,
        stripHeight: Int,
        name: String,
        date: String
    ) {
        val bgPaint = Paint().apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        canvas.drawRect(
            0f,
            photoAreaHeight.toFloat(),
            width.toFloat(),
            (photoAreaHeight + stripHeight).toFloat(),
            bgPaint
        )

        val linePaint = Paint().apply {
            color = Color.rgb(203, 213, 225)
            strokeWidth = 1.5f
        }
        canvas.drawLine(0f, photoAreaHeight.toFloat(), width.toFloat(), photoAreaHeight.toFloat(), linePaint)

        val lines = listOfNotNull(
            name.takeIf { it.isNotBlank() }?.uppercase(),
            date.takeIf { it.isNotBlank() }
        )
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textSize = if (lines.size == 1) {
                (stripHeight * 0.48f).coerceIn(11f, 30f)
            } else {
                (stripHeight * 0.36f).coerceIn(10f, 24f)
            }
        }

        // Fit text width cleanly inside frame
        val maxTextW = width * 0.92f
        lines.forEach { text ->
            while (textPaint.measureText(text) > maxTextW && textPaint.textSize > 8f) {
                textPaint.textSize -= 1f
            }
        }

        val cx = width / 2f
        if (lines.size == 1) {
            val fm = textPaint.fontMetrics
            val cy = photoAreaHeight + stripHeight / 2f - (fm.ascent + fm.descent) / 2f
            canvas.drawText(lines[0], cx, cy, textPaint)
        } else if (lines.size == 2) {
            val fm = textPaint.fontMetrics
            val offset = (fm.ascent + fm.descent) / 2f
            canvas.drawText(lines[0], cx, photoAreaHeight + stripHeight * 0.32f - offset, textPaint)
            textPaint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            canvas.drawText(lines[1], cx, photoAreaHeight + stripHeight * 0.74f - offset, textPaint)
        }
    }

    private fun compressToTargetMaxBytes(bitmap: Bitmap, maxBytes: Int): Pair<ByteArray, Int> {
        fun encodeAt(q: Int): ByteArray {
            val out = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, q, out)
            return out.toByteArray()
        }

        val bestAt96 = encodeAt(96)
        if (bestAt96.size <= maxBytes) {
            return bestAt96 to 96
        }

        var low = 10
        var high = 95
        var bestBytes: ByteArray? = null
        var bestQuality = 10

        while (low <= high) {
            val mid = (low + high) / 2
            val candidate = encodeAt(mid)
            if (candidate.size <= maxBytes) {
                bestBytes = candidate
                bestQuality = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }

        return if (bestBytes != null) {
            bestBytes to bestQuality
        } else {
            encodeAt(10) to 10
        }
    }
}
