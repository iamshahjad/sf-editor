package com.example.scanner

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PointF
import android.os.Build
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class ScanFilterType(val label: String) {
    ORIGINAL("Original"),
    COLOR_ENHANCED("Magic Color"),
    BLACK_AND_WHITE("B&W Document"),
    GRAYSCALE("Grayscale"),
    HIGH_CONTRAST("High Contrast"),
    SHADOW_REMOVAL("No Shadow"),
    BACKGROUND_CLEANUP("Clean Paper");

    companion object {
        val quickToolbarFilters: List<ScanFilterType> = listOf(
            ORIGINAL,
            COLOR_ENHANCED,
            BLACK_AND_WHITE,
            GRAYSCALE,
            HIGH_CONTRAST
        )
    }
}

enum class ExportFormat(val label: String, val extension: String, val mimeType: String) {
    PDF("PDF", "pdf", "application/pdf"),
    JPG("JPG", "jpg", "image/jpeg"),
    JPEG("JPEG", "jpeg", "image/jpeg"),
    PNG("PNG", "png", "image/png"),
    WEBP("WEBP", "webp", "image/webp")
}

enum class ExportQuality(
    val label: String,
    val subtitle: String,
    val compressQuality: Int,
    val pdfQuality: Float,
    val maxDimension: Int
) {
    HIGH("High", "Sharp print & archival clarity", 95, 0.94f, 2000),
    MEDIUM("Medium", "Balanced quality & file size", 82, 0.80f, 1500),
    COMPRESSED("Compressed", "Compact size for quick sharing", 60, 0.62f, 1100)
}

enum class ScanMode(val label: String, val hint: String) {
    DOCUMENT("Document", "Auto-edge single or multi-page document scan"),
    BATCH("Batch", "Rapidly capture multiple pages continuously"),
    ID_CARD("ID Card", "Capture front & back onto one A4 sheet"),
    RECEIPT("Receipt", "High-contrast capture tuned for thermal receipts"),
    BOOK("Book", "Capture open book spread & split left/right pages")
}

/** Normalized [0f..1f] quadrilateral corners in TL, TR, BR, BL order. */
data class DocumentQuad(
    val topLeft: PointF = PointF(0.06f, 0.06f),
    val topRight: PointF = PointF(0.94f, 0.06f),
    val bottomRight: PointF = PointF(0.94f, 0.94f),
    val bottomLeft: PointF = PointF(0.06f, 0.94f)
) {
    fun asList(): List<PointF> = listOf(topLeft, topRight, bottomRight, bottomLeft)
}

data class ImageAdjustments(
    val filter: ScanFilterType = ScanFilterType.COLOR_ENHANCED,
    val brightness: Float = 0f,     // -60f..60f
    val contrast: Float = 1.05f,    // 0.6f..1.8f
    val sharpness: Float = 0.2f,    // 0f..1f
    val rotationDegrees: Int = 0    // 0, 90, 180, 270
)

object ImageProcessingEngine {

    /**
     * Automatic document boundary detector using Gaussian blur, Canny/Sobel edges,
     * convex hull + Douglas-Peucker (approxPolyDP) quadrilateral approximation.
     * Falls back to a neat 6% inset rectangle if no clear edges are found.
     */
    suspend fun detectDocumentQuad(bitmap: Bitmap): DocumentQuad = withContext(Dispatchers.Default) {
        DocumentDetector.detectQuadFromBitmap(bitmap)
    }

    /**
     * Exact 4-point perspective warp (homography) + rotation + enhancement filter pipeline.
     */
    suspend fun processDocumentBitmap(
        source: Bitmap,
        quad: DocumentQuad,
        adjustments: ImageAdjustments
    ): Bitmap = withContext(Dispatchers.Default) {
        val warped = applyPerspectiveCrop(source, quad)
        val rotated = rotateBitmap(warped, adjustments.rotationDegrees)
        if (rotated !== warped) warped.recycle()

        val filtered = applyFilterAndAdjustments(rotated, adjustments)
        if (filtered !== rotated) rotated.recycle()
        filtered
    }

    fun applyPerspectiveCrop(source: Bitmap, quad: DocumentQuad): Bitmap {
        val w = source.width.toFloat()
        val h = source.height.toFloat()
        val ordered = DocumentDetector.orderCorners(quad.asList())
        val srcPts = floatArrayOf(
            ordered[0].x * w, ordered[0].y * h,
            ordered[1].x * w, ordered[1].y * h,
            ordered[2].x * w, ordered[2].y * h,
            ordered[3].x * w, ordered[3].y * h
        )
        val topW = hypot((srcPts[2] - srcPts[0]).toDouble(), (srcPts[3] - srcPts[1]).toDouble())
        val botW = hypot((srcPts[4] - srcPts[6]).toDouble(), (srcPts[5] - srcPts[7]).toDouble())
        val leftH = hypot((srcPts[6] - srcPts[0]).toDouble(), (srcPts[7] - srcPts[1]).toDouble())
        val rightH = hypot((srcPts[4] - srcPts[2]).toDouble(), (srcPts[5] - srcPts[3]).toDouble())

        var outW = max(topW, botW).roundToInt().coerceAtLeast(64)
        var outH = max(leftH, rightH).roundToInt().coerceAtLeast(64)

        // Cap output dimension to prevent OOM on low-RAM devices
        val maxDim = 1800
        if (outW > maxDim || outH > maxDim) {
            val factor = maxDim.toFloat() / max(outW, outH)
            outW = (outW * factor).roundToInt().coerceAtLeast(64)
            outH = (outH * factor).roundToInt().coerceAtLeast(64)
        }

        val dstPts = floatArrayOf(
            0f, 0f,
            outW.toFloat(), 0f,
            outW.toFloat(), outH.toFloat(),
            0f, outH.toFloat()
        )

        val matrix = Matrix()
        val mapped = matrix.setPolyToPoly(srcPts, 0, dstPts, 0, 4)

        val output = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        canvas.drawColor(Color.WHITE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if (mapped) {
            canvas.drawBitmap(source, matrix, paint)
        } else {
            val scaled = Bitmap.createScaledBitmap(source, outW, outH, true)
            canvas.drawBitmap(scaled, 0f, 0f, paint)
            if (scaled !== source) scaled.recycle()
        }
        return output
    }

    fun rotateBitmap(source: Bitmap, degrees: Int): Bitmap {
        val norm = ((degrees % 360) + 360) % 360
        if (norm == 0) return source
        val matrix = Matrix().apply { postRotate(norm.toFloat()) }
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }

    /**
     * Splits an open book capture into two separate left and right page bitmaps.
     */
    fun splitBookSpread(source: Bitmap): Pair<Bitmap, Bitmap> {
        val midX = source.width / 2
        val left = Bitmap.createBitmap(source, 0, 0, midX, source.height)
        val right = Bitmap.createBitmap(source, midX, 0, source.width - midX, source.height)
        return left to right
    }

    /**
     * Composes front and back ID card scans onto a single clean white A4 portrait bitmap.
     */
    fun composeIdCardSheet(front: Bitmap, back: Bitmap): Bitmap {
        val sheetW = 1240
        val sheetH = 1754
        val result = Bitmap.createBitmap(sheetW, sheetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        canvas.drawColor(Color.WHITE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        val maxCardW = (sheetW * 0.78f).roundToInt()
        val maxCardH = (sheetH * 0.36f).roundToInt()

        fun drawCentered(bmp: Bitmap, centerY: Float) {
            val scale = min(maxCardW.toFloat() / bmp.width, maxCardH.toFloat() / bmp.height)
            val drawW = (bmp.width * scale).roundToInt()
            val drawH = (bmp.height * scale).roundToInt()
            val scaled = Bitmap.createScaledBitmap(bmp, drawW, drawH, true)
            val left = (sheetW - drawW) / 2f
            val top = centerY - drawH / 2f
            canvas.drawBitmap(scaled, left, top, paint)
            if (scaled !== bmp) scaled.recycle()
        }

        drawCentered(front, sheetH * 0.28f)
        drawCentered(back, sheetH * 0.70f)
        return result
    }

    private fun applyFilterAndAdjustments(source: Bitmap, adj: ImageAdjustments): Bitmap {
        val base = when (adj.filter) {
            ScanFilterType.ORIGINAL -> applyColorMatrix(source, adj.brightness, adj.contrast, saturation = 1f)
            ScanFilterType.COLOR_ENHANCED -> applyColorMatrix(source, adj.brightness + 12f, adj.contrast * 1.22f, saturation = 1.28f)
            ScanFilterType.GRAYSCALE -> applyColorMatrix(source, adj.brightness + 6f, adj.contrast * 1.15f, saturation = 0f)
            ScanFilterType.BLACK_AND_WHITE -> applyAdaptiveThresholdBw(source, adj.brightness)
            ScanFilterType.HIGH_CONTRAST -> applyBackgroundCleanup(source, adj.brightness + 12f, adj.contrast * 1.45f)
            ScanFilterType.SHADOW_REMOVAL -> applyShadowRemoval(source, adj.brightness, adj.contrast)
            ScanFilterType.BACKGROUND_CLEANUP -> applyBackgroundCleanup(source, adj.brightness, adj.contrast)
        }
        return if (adj.sharpness > 0.05f && adj.filter != ScanFilterType.BLACK_AND_WHITE) {
            val sharpened = applyUnsharpMask(base, adj.sharpness)
            if (sharpened !== base) base.recycle()
            sharpened
        } else {
            base
        }
    }

    private fun applyColorMatrix(source: Bitmap, brightness: Float, contrast: Float, saturation: Float): Bitmap {
        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val satMatrix = ColorMatrix().apply { setSaturation(saturation) }
        val translate = (-.5f * contrast + .5f) * 255f + brightness
        val bcMatrix = ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, translate,
                0f, contrast, 0f, 0f, translate,
                0f, 0f, contrast, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )
        )
        satMatrix.postConcat(bcMatrix)
        val paint = Paint().apply { colorFilter = ColorMatrixColorFilter(satMatrix) }
        canvas.drawBitmap(source, 0f, 0f, paint)
        return out
    }

    /**
     * Integral-image Bradley adaptive thresholding for crisp black-on-white document scans.
     */
    private fun applyAdaptiveThresholdBw(source: Bitmap, brightnessOffset: Float): Bitmap {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        val gray = IntArray(w * h)
        val integral = LongArray((w + 1) * (h + 1))
        val stride = w + 1
        for (y in 0 until h) {
            var rowSum = 0L
            for (x in 0 until w) {
                val c = pixels[y * w + x]
                val g = (Color.red(c) * 299 + Color.green(c) * 587 + Color.blue(c) * 114) / 1000
                gray[y * w + x] = g
                rowSum += g
                integral[(y + 1) * stride + (x + 1)] = integral[y * stride + (x + 1)] + rowSum
            }
        }

        val radius = max(12, min(w, h) / 24)
        val sensitivity = (0.88f - (brightnessOffset / 400f)).coerceIn(0.72f, 0.96f)
        val outPixels = IntArray(w * h)
        for (y in 0 until h) {
            val y1 = max(0, y - radius)
            val y2 = min(h - 1, y + radius)
            for (x in 0 until w) {
                val x1 = max(0, x - radius)
                val x2 = min(w - 1, x + radius)
                val area = (x2 - x1 + 1) * (y2 - y1 + 1)
                val sum = integral[(y2 + 1) * stride + (x2 + 1)] -
                    integral[y1 * stride + (x2 + 1)] -
                    integral[(y2 + 1) * stride + x1] +
                    integral[y1 * stride + x1]
                val localMean = sum.toFloat() / area
                val g = gray[y * w + x]
                outPixels[y * w + x] = if (g < localMean * sensitivity) Color.BLACK else Color.WHITE
            }
        }
        return Bitmap.createBitmap(outPixels, w, h, Bitmap.Config.ARGB_8888)
    }

    /**
     * Illumination division shadow removal: estimates smooth background via downscaled blur and divides.
     */
    private fun applyShadowRemoval(source: Bitmap, brightness: Float, contrast: Float): Bitmap {
        val w = source.width
        val h = source.height
        val smallW = max(16, w / 24)
        val smallH = max(16, h / 24)
        val bgSmall = Bitmap.createScaledBitmap(source, smallW, smallH, true)
        val bgFull = Bitmap.createScaledBitmap(bgSmall, w, h, true)
        bgSmall.recycle()

        val srcPx = IntArray(w * h)
        val bgPx = IntArray(w * h)
        source.getPixels(srcPx, 0, w, 0, 0, w, h)
        bgFull.getPixels(bgPx, 0, w, 0, 0, w, h)
        bgFull.recycle()

        val outPx = IntArray(w * h)
        val bShift = brightness.roundToInt()
        for (i in srcPx.indices) {
            val s = srcPx[i]
            val b = bgPx[i]
            val r = (((Color.red(s) * 255f) / max(32, Color.red(b))) * contrast + bShift - 128f * (contrast - 1f)).roundToInt().coerceIn(0, 255)
            val g = (((Color.green(s) * 255f) / max(32, Color.green(b))) * contrast + bShift - 128f * (contrast - 1f)).roundToInt().coerceIn(0, 255)
            val bl = (((Color.blue(s) * 255f) / max(32, Color.blue(b))) * contrast + bShift - 128f * (contrast - 1f)).roundToInt().coerceIn(0, 255)
            outPx[i] = Color.rgb(r, g, bl)
        }
        return Bitmap.createBitmap(outPx, w, h, Bitmap.Config.ARGB_8888)
    }

    /**
     * Background cleanup: pushes light near-white paper pixels to pure crisp white while keeping ink sharp.
     */
    private fun applyBackgroundCleanup(source: Bitmap, brightness: Float, contrast: Float): Bitmap {
        val w = source.width
        val h = source.height
        val px = IntArray(w * h)
        source.getPixels(px, 0, w, 0, 0, w, h)
        val whiteCutoff = (195 - brightness * 0.6f).roundToInt().coerceIn(150, 230)
        for (i in px.indices) {
            val c = px[i]
            val r = Color.red(c)
            val g = Color.green(c)
            val b = Color.blue(c)
            val lum = (r * 299 + g * 587 + b * 114) / 1000
            if (lum >= whiteCutoff) {
                px[i] = Color.WHITE
            } else {
                val nr = ((r - 128) * contrast + 128 + brightness * 0.5f).roundToInt().coerceIn(0, 255)
                val ng = ((g - 128) * contrast + 128 + brightness * 0.5f).roundToInt().coerceIn(0, 255)
                val nb = ((b - 128) * contrast + 128 + brightness * 0.5f).roundToInt().coerceIn(0, 255)
                px[i] = Color.rgb(nr, ng, nb)
            }
        }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }

    /**
     * 3x3 Unsharp mask kernel for crisp text edges.
     */
    private fun applyUnsharpMask(source: Bitmap, amount: Float): Bitmap {
        val w = source.width
        val h = source.height
        val src = IntArray(w * h)
        source.getPixels(src, 0, w, 0, 0, w, h)
        val dst = src.copyOf()
        val k = amount.coerceIn(0f, 1f) * 0.85f
        for (y in 1 until h - 1) {
            for (x in 1 until w - 1) {
                val idx = y * w + x
                val c = src[idx]
                val u = src[idx - w]
                val d = src[idx + w]
                val l = src[idx - 1]
                val r = src[idx + 1]

                val avgR = (Color.red(u) + Color.red(d) + Color.red(l) + Color.red(r)) / 4
                val avgG = (Color.green(u) + Color.green(d) + Color.green(l) + Color.green(r)) / 4
                val avgB = (Color.blue(u) + Color.blue(d) + Color.blue(l) + Color.blue(r)) / 4

                val nr = (Color.red(c) + (Color.red(c) - avgR) * k).roundToInt().coerceIn(0, 255)
                val ng = (Color.green(c) + (Color.green(c) - avgG) * k).roundToInt().coerceIn(0, 255)
                val nb = (Color.blue(c) + (Color.blue(c) - avgB) * k).roundToInt().coerceIn(0, 255)
                dst[idx] = Color.rgb(nr, ng, nb)
            }
        }
        return Bitmap.createBitmap(dst, w, h, Bitmap.Config.ARGB_8888)
    }

    suspend fun saveBitmapAsJpg(bitmap: Bitmap, destFile: File, quality: Int = 92) =
        withContext(Dispatchers.IO) {
            FileOutputStream(destFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
            }
        }

    /**
     * Scales down [bitmap] if needed for [quality] and writes it in [format] (JPG, JPEG, PNG, or WEBP).
     */
    suspend fun exportBitmapToFormat(
        bitmap: Bitmap,
        destFile: File,
        format: ExportFormat,
        quality: ExportQuality = ExportQuality.HIGH
    ) = withContext(Dispatchers.IO) {
        val scaled = scaleDownIfNeeded(bitmap, quality.maxDimension)
        try {
            val compressFormat = when (format) {
                ExportFormat.JPG, ExportFormat.JPEG, ExportFormat.PDF -> Bitmap.CompressFormat.JPEG
                ExportFormat.PNG -> Bitmap.CompressFormat.PNG
                ExportFormat.WEBP -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        Bitmap.CompressFormat.WEBP_LOSSY
                    } else {
                        @Suppress("DEPRECATION")
                        Bitmap.CompressFormat.WEBP
                    }
                }
            }
            val q = if (format == ExportFormat.PNG) 100 else quality.compressQuality
            FileOutputStream(destFile).use { out ->
                scaled.compress(compressFormat, q, out)
            }
        } finally {
            if (scaled !== bitmap) scaled.recycle()
        }
    }

    private fun scaleDownIfNeeded(source: Bitmap, maxDim: Int): Bitmap {
        if (source.width <= maxDim && source.height <= maxDim) return source
        val factor = maxDim.toFloat() / max(source.width, source.height)
        val w = (source.width * factor).roundToInt().coerceAtLeast(64)
        val h = (source.height * factor).roundToInt().coerceAtLeast(64)
        return Bitmap.createScaledBitmap(source, w, h, true)
    }

    suspend fun exportBitmapsToPdf(
        bitmaps: List<Bitmap>,
        outputPdfFile: File,
        jpegQuality: Float = 0.88f,
        maxDimension: Int = 2000
    ): Int = withContext(Dispatchers.IO) {
        require(bitmaps.isNotEmpty()) { "At least one page is required to create a PDF." }
        PDDocument().use { document ->
            for (bitmap in bitmaps) {
                val prepared = scaleDownIfNeeded(bitmap, maxDimension)
                try {
                    val isLandscape = prepared.width > prepared.height
                    val pageRect = if (isLandscape) {
                        PDRectangle(PDRectangle.A4.height, PDRectangle.A4.width)
                    } else {
                        PDRectangle.A4
                    }
                    val page = PDPage(pageRect)
                    document.addPage(page)

                    val pdImage = JPEGFactory.createFromImage(document, prepared, jpegQuality)
                    val scale = min(pageRect.width / prepared.width, pageRect.height / prepared.height)
                    val drawW = prepared.width * scale
                    val drawH = prepared.height * scale
                    val offsetX = (pageRect.width - drawW) / 2f
                    val offsetY = (pageRect.height - drawH) / 2f

                    PDPageContentStream(document, page).use { stream ->
                        stream.drawImage(pdImage, offsetX, offsetY, drawW, drawH)
                    }
                } finally {
                    if (prepared !== bitmap) prepared.recycle()
                }
            }
            document.save(outputPdfFile)
            document.numberOfPages
        }
    }
}
