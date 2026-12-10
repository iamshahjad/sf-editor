package com.example.scanner

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PointF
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
    COLOR_ENHANCED("Color Enhance"),
    GRAYSCALE("Grayscale"),
    BLACK_AND_WHITE("B&W Crisp"),
    SHADOW_REMOVAL("No Shadow"),
    BACKGROUND_CLEANUP("Clean Paper")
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
     * Automatic document boundary detector using Sobel edge energy & extreme-corner projection.
     * Runs fast on a 256px working buffer on Dispatchers.Default.
     */
    suspend fun detectDocumentQuad(bitmap: Bitmap): DocumentQuad = withContext(Dispatchers.Default) {
        val targetW = 240
        val scale = targetW.toFloat() / max(1, bitmap.width)
        val targetH = max(60, (bitmap.height * scale).roundToInt())
        val small = Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
        val pixels = IntArray(targetW * targetH)
        small.getPixels(pixels, 0, targetW, 0, 0, targetW, targetH)
        if (small != bitmap) small.recycle()

        val gray = IntArray(targetW * targetH)
        for (i in pixels.indices) {
            val c = pixels[i]
            gray[i] = ((Color.red(c) * 299 + Color.green(c) * 587 + Color.blue(c) * 114) / 1000)
        }

        // Compute Sobel gradient magnitude
        val edgePoints = ArrayList<Pair<Int, Int>>(1024)
        var maxMag = 1
        val mag = IntArray(targetW * targetH)
        for (y in 1 until targetH - 1) {
            for (x in 1 until targetW - 1) {
                val gx = -gray[(y - 1) * targetW + (x - 1)] + gray[(y - 1) * targetW + (x + 1)] -
                    2 * gray[y * targetW + (x - 1)] + 2 * gray[y * targetW + (x + 1)] -
                    gray[(y + 1) * targetW + (x - 1)] + gray[(y + 1) * targetW + (x + 1)]
                val gy = -gray[(y - 1) * targetW + (x - 1)] - 2 * gray[(y - 1) * targetW + x] - gray[(y - 1) * targetW + (x + 1)] +
                    gray[(y + 1) * targetW + (x - 1)] + 2 * gray[(y + 1) * targetW + x] + gray[(y + 1) * targetW + (x + 1)]
                val m = abs(gx) + abs(gy)
                mag[y * targetW + x] = m
                if (m > maxMag) maxMag = m
            }
        }

        val threshold = (maxMag * 0.28f).roundToInt().coerceAtLeast(50)
        val marginX = (targetW * 0.03f).roundToInt()
        val marginY = (targetH * 0.03f).roundToInt()
        for (y in marginY until targetH - marginY) {
            for (x in marginX until targetW - marginX) {
                if (mag[y * targetW + x] >= threshold) {
                    edgePoints.add(x to y)
                }
            }
        }

        if (edgePoints.size < 40) {
            return@withContext DocumentQuad()
        }

        // Find extreme corners via diagonal projections: min(x+y), max(x-y), max(x+y), min(x-y)
        var tl = edgePoints.first()
        var tr = edgePoints.first()
        var br = edgePoints.first()
        var bl = edgePoints.first()
        var minSum = Int.MAX_VALUE
        var maxSum = Int.MIN_VALUE
        var maxDiff = Int.MIN_VALUE
        var minDiff = Int.MAX_VALUE

        for (pt in edgePoints) {
            val sum = pt.first + pt.second
            val diff = pt.first - pt.second
            if (sum < minSum) { minSum = sum; tl = pt }
            if (sum > maxSum) { maxSum = sum; br = pt }
            if (diff > maxDiff) { maxDiff = diff; tr = pt }
            if (diff < minDiff) { minDiff = diff; bl = pt }
        }

        val nTl = PointF((tl.first.toFloat() / targetW).coerceIn(0.02f, 0.45f), (tl.second.toFloat() / targetH).coerceIn(0.02f, 0.45f))
        val nTr = PointF((tr.first.toFloat() / targetW).coerceIn(0.55f, 0.98f), (tr.second.toFloat() / targetH).coerceIn(0.02f, 0.45f))
        val nBr = PointF((br.first.toFloat() / targetW).coerceIn(0.55f, 0.98f), (br.second.toFloat() / targetH).coerceIn(0.55f, 0.98f))
        val nBl = PointF((bl.first.toFloat() / targetW).coerceIn(0.02f, 0.45f), (bl.second.toFloat() / targetH).coerceIn(0.55f, 0.98f))

        // Validate minimum sensible area (> 20% of image)
        val widthApprox = ((nTr.x - nTl.x) + (nBr.x - nBl.x)) * 0.5f
        val heightApprox = ((nBl.y - nTl.y) + (nBr.y - nTr.y)) * 0.5f
        if (widthApprox < 0.35f || heightApprox < 0.35f) {
            DocumentQuad()
        } else {
            DocumentQuad(nTl, nTr, nBr, nBl)
        }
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
        val srcPts = floatArrayOf(
            quad.topLeft.x * w, quad.topLeft.y * h,
            quad.topRight.x * w, quad.topRight.y * h,
            quad.bottomRight.x * w, quad.bottomRight.y * h,
            quad.bottomLeft.x * w, quad.bottomLeft.y * h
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
        matrix.setPolyToPoly(srcPts, 0, dstPts, 0, 4)

        val output = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        canvas.drawColor(Color.WHITE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(source, matrix, paint)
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
            ScanFilterType.COLOR_ENHANCED -> applyColorMatrix(source, adj.brightness + 10f, adj.contrast * 1.18f, saturation = 1.25f)
            ScanFilterType.GRAYSCALE -> applyColorMatrix(source, adj.brightness + 6f, adj.contrast * 1.12f, saturation = 0f)
            ScanFilterType.BLACK_AND_WHITE -> applyAdaptiveThresholdBw(source, adj.brightness)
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

    suspend fun exportBitmapsToPdf(
        bitmaps: List<Bitmap>,
        outputPdfFile: File,
        jpegQuality: Float = 0.88f
    ): Int = withContext(Dispatchers.IO) {
        require(bitmaps.isNotEmpty()) { "At least one page is required to create a PDF." }
        PDDocument().use { document ->
            for (bitmap in bitmaps) {
                val isLandscape = bitmap.width > bitmap.height
                val pageRect = if (isLandscape) {
                    PDRectangle(PDRectangle.A4.height, PDRectangle.A4.width)
                } else {
                    PDRectangle.A4
                }
                val page = PDPage(pageRect)
                document.addPage(page)

                val pdImage = JPEGFactory.createFromImage(document, bitmap, jpegQuality)
                val scale = min(pageRect.width / bitmap.width, pageRect.height / bitmap.height)
                val drawW = bitmap.width * scale
                val drawH = bitmap.height * scale
                val offsetX = (pageRect.width - drawW) / 2f
                val offsetY = (pageRect.height - drawH) / 2f

                PDPageContentStream(document, page).use { stream ->
                    stream.drawImage(pdImage, offsetX, offsetY, drawW, drawH)
                }
            }
            document.save(outputPdfFile)
            document.numberOfPages
        }
    }
}
