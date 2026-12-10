package com.example.scanner

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PointF
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import java.util.ArrayDeque
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Snapshot emitted by [LiveDocumentAnalyzer] on every processed camera frame.
 */
data class LiveDetectionState(
    val quad: DocumentQuad? = null,
    val guidanceText: String = "Looking for document...",
    val isDocumentDetected: Boolean = false,
    val stabilityProgress: Float = 0f,
    val uprightFrameWidth: Int = 1,
    val uprightFrameHeight: Int = 1,
    val autoCaptureTriggerId: Long = 0L
)

/**
 * High-speed document boundary detector using downscaled grayscale frames,
 * 3x3 Gaussian blur, Sobel/Canny gradient & adaptive thresholding,
 * connected edge contour extraction, convex hull, and Douglas-Peucker (approxPolyDP)
 * 4-point quadrilateral approximation.
 */
object DocumentDetector {

    /**
     * Neat 6% inset fallback quad when no clear paper boundary is detected.
     */
    fun defaultInsetQuad(): DocumentQuad = DocumentQuad(
        topLeft = PointF(0.06f, 0.06f),
        topRight = PointF(0.94f, 0.06f),
        bottomRight = PointF(0.94f, 0.94f),
        bottomLeft = PointF(0.06f, 0.94f)
    )

    /**
     * Static photo detection (used on captured/imported bitmaps and "Auto Detect").
     * Always returns a valid quad, falling back to a 6% inset rectangle if no clear edges exist.
     */
    fun detectQuadFromBitmap(bitmap: Bitmap): DocumentQuad {
        if (bitmap.isRecycled || bitmap.width < 16 || bitmap.height < 16) {
            return defaultInsetQuad()
        }
        val maxSide = 220
        val scale = maxSide.toFloat() / max(bitmap.width, bitmap.height)
        val w = max(40, (bitmap.width * scale).roundToInt())
        val h = max(40, (bitmap.height * scale).roundToInt())

        val scaled = Bitmap.createScaledBitmap(bitmap, w, h, true)
        val pixels = IntArray(w * h)
        scaled.getPixels(pixels, 0, w, 0, 0, w, h)
        if (scaled !== bitmap) scaled.recycle()

        val luma = IntArray(w * h)
        for (i in pixels.indices) {
            val c = pixels[i]
            luma[i] = (Color.red(c) * 299 + Color.green(c) * 587 + Color.blue(c) * 114) / 1000
        }
        return detectQuadFromLuma(luma, w, h, strictLiveMode = false) ?: defaultInsetQuad()
    }

    /**
     * Core real-time grayscale quadrilateral detector.
     * Returns normalized [0f..1f] corners in TL, TR, BR, BL order, or null if no document is found.
     */
    fun detectQuadFromLuma(
        luma: IntArray,
        w: Int,
        h: Int,
        strictLiveMode: Boolean
    ): DocumentQuad? {
        if (w < 32 || h < 32 || luma.size < w * h) return null

        // 1. 3x3 Gaussian blur to suppress sensor noise & small text detail
        val blurred = IntArray(w * h)
        for (y in 1 until h - 1) {
            val row = y * w
            val prev = row - w
            val next = row + w
            for (x in 1 until w - 1) {
                val sum = luma[prev + x - 1] + 2 * luma[prev + x] + luma[prev + x + 1] +
                    2 * luma[row + x - 1] + 4 * luma[row + x] + 2 * luma[row + x + 1] +
                    luma[next + x - 1] + 2 * luma[next + x] + luma[next + x + 1]
                blurred[row + x] = sum shr 4
            }
        }

        // 2. Sobel gradients + orientation bins for Canny-style Non-Maximum Suppression
        val mag = IntArray(w * h)
        val dir = ByteArray(w * h) // 0=horiz, 1=diag45, 2=vert, 3=diag135
        var maxMag = 1
        var magSum = 0L
        var magCount = 0

        for (y in 2 until h - 2) {
            val row = y * w
            val prev = row - w
            val next = row + w
            for (x in 2 until w - 2) {
                val gx = -blurred[prev + x - 1] + blurred[prev + x + 1] -
                    2 * blurred[row + x - 1] + 2 * blurred[row + x + 1] -
                    blurred[next + x - 1] + blurred[next + x + 1]
                val gy = -blurred[prev + x - 1] - 2 * blurred[prev + x] - blurred[prev + x + 1] +
                    blurred[next + x - 1] + 2 * blurred[next + x] + blurred[next + x + 1]
                val m = abs(gx) + abs(gy)
                mag[row + x] = m
                if (m > maxMag) maxMag = m
                if (m > 20) {
                    magSum += m
                    magCount++
                }
                val ax = abs(gx)
                val ay = abs(gy)
                dir[row + x] = when {
                    ax > ay * 2 -> 0
                    ay > ax * 2 -> 2
                    (gx >= 0) == (gy >= 0) -> 1
                    else -> 3
                }
            }
        }

        if (maxMag < 48 || magCount < 40) return null
        val meanMag = (magSum / max(1, magCount)).toInt()
        val highThresh = max(55, min((maxMag * 0.30f).roundToInt(), (meanMag * 1.45f).roundToInt()))
        val lowThresh = (highThresh * 0.48f).roundToInt().coerceAtLeast(28)

        // 3. Non-maximum suppression + hysteresis edge map
        val edgeMap = ByteArray(w * h) // 2 = strong, 1 = weak
        for (y in 2 until h - 2) {
            val row = y * w
            for (x in 2 until w - 2) {
                val idx = row + x
                val m = mag[idx]
                if (m < lowThresh) continue
                val isPeak = when (dir[idx].toInt()) {
                    0 -> m >= mag[idx - 1] && m >= mag[idx + 1]
                    2 -> m >= mag[idx - w] && m >= mag[idx + w]
                    1 -> m >= mag[idx - w - 1] && m >= mag[idx + w + 1]
                    else -> m >= mag[idx - w + 1] && m >= mag[idx + w - 1]
                }
                if (isPeak) {
                    edgeMap[idx] = if (m >= highThresh) 2 else 1
                }
            }
        }

        // Hysteresis promotion + 3x3 dilation to bridge small gaps along paper borders
        val dilated = BooleanArray(w * h)
        for (y in 2 until h - 2) {
            val row = y * w
            for (x in 2 until w - 2) {
                val idx = row + x
                val keep = edgeMap[idx].toInt() == 2 || (edgeMap[idx].toInt() == 1 && (
                    edgeMap[idx - 1].toInt() == 2 || edgeMap[idx + 1].toInt() == 2 ||
                        edgeMap[idx - w].toInt() == 2 || edgeMap[idx + w].toInt() == 2
                    ))
                if (keep) {
                    dilated[idx] = true
                    dilated[idx - 1] = true
                    dilated[idx + 1] = true
                    dilated[idx - w] = true
                    dilated[idx + w] = true
                }
            }
        }

        // 4. Connected component contour extraction (find largest rectangular/quad contour)
        val visited = BooleanArray(w * h)
        val queue = IntArray(w * h)
        var bestQuad: DocumentQuad? = null
        var bestScore = 0f
        val marginX = max(2, (w * 0.02f).roundToInt())
        val marginY = max(2, (h * 0.02f).roundToInt())
        val totalArea = (w * h).toFloat()

        for (y in marginY until h - marginY) {
            for (x in marginX until w - marginX) {
                val startIdx = y * w + x
                if (!dilated[startIdx] || visited[startIdx]) continue

                var head = 0
                var tail = 0
                queue[tail++] = startIdx
                visited[startIdx] = true

                var minX = x
                var maxX = x
                var minY = y
                var maxY = y
                val compPoints = ArrayList<PointF>(256)

                while (head < tail) {
                    val cur = queue[head++]
                    val cx = cur % w
                    val cy = cur / w
                    if (cx < minX) minX = cx
                    if (cx > maxX) maxX = cx
                    if (cy < minY) minY = cy
                    if (cy > maxY) maxY = cy
                    // Sample boundary pixels to keep hull super fast
                    if ((cx + cy) and 1 == 0 || compPoints.size < 120) {
                        compPoints.add(PointF(cx.toFloat(), cy.toFloat()))
                    }

                    // 8-neighbors
                    for (dy in -1..1) {
                        val ny = cy + dy
                        if (ny < marginY || ny >= h - marginY) continue
                        val nRow = ny * w
                        for (dx in -1..1) {
                            if (dx == 0 && dy == 0) continue
                            val nx = cx + dx
                            if (nx < marginX || nx >= w - marginX) continue
                            val nIdx = nRow + nx
                            if (dilated[nIdx] && !visited[nIdx]) {
                                visited[nIdx] = true
                                queue[tail++] = nIdx
                            }
                        }
                    }
                }

                val bboxArea = (maxX - minX) * (maxY - minY)
                if (bboxArea < totalArea * 0.08f || compPoints.size < 16) continue

                val candidate = approximateQuadFromPoints(compPoints, w, h, strictLiveMode) ?: continue
                val areaRatio = quadAreaNormalized(candidate)
                val score = areaRatio * (if (strictLiveMode) 1.0f else 1.1f)
                if (score > bestScore) {
                    bestScore = score
                    bestQuad = candidate
                }
            }
        }

        if (bestQuad != null) return bestQuad

        // 5. Fallback: Bright paper segmentation vs darker background (Otsu-style adaptive threshold)
        // Handles cases where paper borders have small gaps across lighting gradients
        val brightQuad = detectBrightPaperRegion(blurred, w, h, strictLiveMode)
        if (brightQuad != null) return brightQuad

        return null
    }

    private fun detectBrightPaperRegion(
        blurred: IntArray,
        w: Int,
        h: Int,
        strictLiveMode: Boolean
    ): DocumentQuad? {
        // Compute Otsu threshold
        val hist = IntArray(256)
        var total = 0
        for (y in 2 until h - 2) {
            val row = y * w
            for (x in 2 until w - 2) {
                hist[blurred[row + x].coerceIn(0, 255)]++
                total++
            }
        }
        if (total == 0) return null

        var sumAll = 0L
        for (i in 0..255) sumAll += i.toLong() * hist[i]

        var sumB = 0L
        var wB = 0
        var maxVar = -1.0
        var bestT = 140
        for (t in 40..225) {
            wB += hist[t]
            if (wB == 0) continue
            val wF = total - wB
            if (wF == 0) break
            sumB += t.toLong() * hist[t]
            val mB = sumB.toDouble() / wB
            val mF = (sumAll - sumB).toDouble() / wF
            val diff = mB - mF
            val betweenVar = wB.toDouble() * wF.toDouble() * diff * diff
            if (betweenVar > maxVar) {
                maxVar = betweenVar
                bestT = t
            }
        }

        // Check separation contrast between foreground & background
        val mask = BooleanArray(w * h)
        var borderBright = 0
        var borderTotal = 0
        for (y in 2 until h - 2) {
            val row = y * w
            for (x in 2 until w - 2) {
                val isBright = blurred[row + x] >= bestT
                mask[row + x] = isBright
                if (x == 2 || x == w - 3 || y == 2 || y == h - 3) {
                    borderTotal++
                    if (isBright) borderBright++
                }
            }
        }
        // If most of the outer border is already bright, paper contrast against desk isn't clear
        if (borderTotal > 0 && borderBright.toFloat() / borderTotal > 0.65f) return null

        // Collect boundary points of the largest bright connected component
        val visited = BooleanArray(w * h)
        val queue = ArrayDeque<Int>()
        var bestBoundary: List<PointF>? = null
        var bestCount = 0

        for (y in 3 until h - 3 step 2) {
            for (x in 3 until w - 3 step 2) {
                val idx = y * w + x
                if (!mask[idx] || visited[idx]) continue

                queue.clear()
                queue.add(idx)
                visited[idx] = true
                var count = 0
                val boundary = ArrayList<PointF>(256)

                while (queue.isNotEmpty()) {
                    val cur = queue.removeFirst()
                    val cx = cur % w
                    val cy = cur / w
                    count++

                    val isEdge = !mask[cur - 1] || !mask[cur + 1] || !mask[cur - w] || !mask[cur + w]
                    if (isEdge) {
                        boundary.add(PointF(cx.toFloat(), cy.toFloat()))
                    }

                    val neighbors = intArrayOf(cur - 1, cur + 1, cur - w, cur + w)
                    for (n in neighbors) {
                        val nx = n % w
                        val ny = n / w
                        if (nx in 2 until (w - 2) && ny in 2 until (h - 2) && mask[n] && !visited[n]) {
                            visited[n] = true
                            queue.add(n)
                        }
                    }
                }

                if (count > bestCount && count > (w * h * 0.12f).toInt()) {
                    bestCount = count
                    bestBoundary = boundary
                }
            }
        }

        val pts = bestBoundary ?: return null
        return approximateQuadFromPoints(pts, w, h, strictLiveMode)
    }

    /**
     * Computes Convex Hull + Ramer-Douglas-Peucker (`approxPolyDP`) polygon reduction down to 4 corners,
     * validates geometry, and returns ordered normalized [DocumentQuad].
     */
    private fun approximateQuadFromPoints(
        points: List<PointF>,
        w: Int,
        h: Int,
        strictLiveMode: Boolean
    ): DocumentQuad? {
        if (points.size < 4) return null
        val hull = convexHull(points)
        if (hull.size < 4) return null

        val perimeter = polygonPerimeter(hull)
        if (perimeter < min(w, h) * 0.6f) return null

        // Run approxPolyDP with progressively increasing epsilon to find a clean 4-point polygon
        var quadPts: List<PointF>? = null
        val epsFactors = floatArrayOf(0.02f, 0.03f, 0.045f, 0.06f, 0.08f, 0.10f)
        for (factor in epsFactors) {
            val approx = approxPolyDPClosed(hull, perimeter * factor)
            if (approx.size == 4) {
                quadPts = approx
                break
            }
        }

        // If approxPolyDP produced > 4 vertices, iteratively prune the vertex contributing the smallest triangle area
        if (quadPts == null) {
            var poly = approxPolyDPClosed(hull, perimeter * 0.025f).toMutableList()
            while (poly.size > 4) {
                var minTriArea = Float.MAX_VALUE
                var removeIdx = 0
                for (i in poly.indices) {
                    val prev = poly[(i - 1 + poly.size) % poly.size]
                    val curr = poly[i]
                    val next = poly[(i + 1) % poly.size]
                    val area = triangleArea(prev, curr, next)
                    if (area < minTriArea) {
                        minTriArea = area
                        removeIdx = i
                    }
                }
                poly.removeAt(removeIdx)
            }
            if (poly.size == 4) {
                quadPts = poly
            }
        }

        val rawCorners = quadPts ?: return null
        val ordered = orderCorners(rawCorners)
        val normalized = DocumentQuad(
            topLeft = PointF((ordered[0].x / w).coerceIn(0.01f, 0.99f), (ordered[0].y / h).coerceIn(0.01f, 0.99f)),
            topRight = PointF((ordered[1].x / w).coerceIn(0.01f, 0.99f), (ordered[1].y / h).coerceIn(0.01f, 0.99f)),
            bottomRight = PointF((ordered[2].x / w).coerceIn(0.01f, 0.99f), (ordered[2].y / h).coerceIn(0.01f, 0.99f)),
            bottomLeft = PointF((ordered[3].x / w).coerceIn(0.01f, 0.99f), (ordered[3].y / h).coerceIn(0.01f, 0.99f))
        )

        return if (isValidDocumentQuad(normalized, strictLiveMode)) normalized else null
    }

    /** Andrew's Monotone Chain Convex Hull (returns counter-clockwise hull). */
    private fun convexHull(points: List<PointF>): List<PointF> {
        val sorted = points.sortedWith(compareBy<PointF> { it.x }.thenBy { it.y })
        val lower = ArrayList<PointF>()
        for (p in sorted) {
            while (lower.size >= 2 && cross(lower[lower.size - 2], lower[lower.size - 1], p) <= 0f) {
                lower.removeAt(lower.lastIndex)
            }
            lower.add(p)
        }
        val upper = ArrayList<PointF>()
        for (i in sorted.lastIndex downTo 0) {
            val p = sorted[i]
            while (upper.size >= 2 && cross(upper[upper.size - 2], upper[upper.size - 1], p) <= 0f) {
                upper.removeAt(upper.lastIndex)
            }
            upper.add(p)
        }
        if (lower.isNotEmpty()) lower.removeAt(lower.lastIndex)
        if (upper.isNotEmpty()) upper.removeAt(upper.lastIndex)
        lower.addAll(upper)
        return lower
    }

    /** Closed-polygon Ramer-Douglas-Peucker simplification (approxPolyDP). */
    private fun approxPolyDPClosed(polygon: List<PointF>, epsilon: Float): List<PointF> {
        if (polygon.size <= 4) return polygon
        // Split closed ring at the two farthest vertices to avoid arbitrary seam artifacts
        var maxDist = -1f
        var idxA = 0
        var idxB = polygon.size / 2
        for (i in polygon.indices) {
            for (j in i + 1 until polygon.size) {
                val d = distSq(polygon[i], polygon[j])
                if (d > maxDist) {
                    maxDist = d
                    idxA = i
                    idxB = j
                }
            }
        }
        val firstHalf = ArrayList<PointF>()
        var cur = idxA
        while (true) {
            firstHalf.add(polygon[cur])
            if (cur == idxB) break
            cur = (cur + 1) % polygon.size
        }
        val secondHalf = ArrayList<PointF>()
        cur = idxB
        while (true) {
            secondHalf.add(polygon[cur])
            if (cur == idxA) break
            cur = (cur + 1) % polygon.size
        }
        val simp1 = rdpOpen(firstHalf, epsilon)
        val simp2 = rdpOpen(secondHalf, epsilon)
        val combined = ArrayList<PointF>(simp1.size + simp2.size)
        combined.addAll(simp1.dropLast(1))
        combined.addAll(simp2.dropLast(1))
        return combined
    }

    private fun rdpOpen(pts: List<PointF>, epsilon: Float): List<PointF> {
        if (pts.size < 3) return pts
        var maxDist = 0f
        var index = 0
        val start = pts.first()
        val end = pts.last()
        for (i in 1 until pts.lastIndex) {
            val d = pointToSegmentDistance(pts[i], start, end)
            if (d > maxDist) {
                maxDist = d
                index = i
            }
        }
        return if (maxDist > epsilon) {
            val left = rdpOpen(pts.subList(0, index + 1), epsilon)
            val right = rdpOpen(pts.subList(index, pts.size), epsilon)
            left.dropLast(1) + right
        } else {
            listOf(start, end)
        }
    }

    private fun pointToSegmentDistance(p: PointF, a: PointF, b: PointF): Float {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val lenSq = dx * dx + dy * dy
        if (lenSq < 1e-6f) return hypot((p.x - a.x).toDouble(), (p.y - a.y).toDouble()).toFloat()
        val t = (((p.x - a.x) * dx + (p.y - a.y) * dy) / lenSq).coerceIn(0f, 1f)
        val projX = a.x + t * dx
        val projY = a.y + t * dy
        return hypot((p.x - projX).toDouble(), (p.y - projY).toDouble()).toFloat()
    }

    /** Orders 4 arbitrary corners consistently into TL, TR, BR, BL. */
    fun orderCorners(pts: List<PointF>): List<PointF> {
        val sortedBySum = pts.sortedBy { it.x + it.y }
        val tl = sortedBySum.first()
        val br = sortedBySum.last()
        val remaining = pts.filter { it !== tl && it !== br }
        val sortedByDiff = remaining.sortedBy { it.x - it.y }
        val bl = sortedByDiff.first()
        val tr = sortedByDiff.last()
        return listOf(tl, tr, br, bl)
    }

    fun isValidDocumentQuad(quad: DocumentQuad, strictLiveMode: Boolean): Boolean {
        val pts = quad.asList()
        val area = quadAreaNormalized(quad)
        val minArea = if (strictLiveMode) 0.14f else 0.10f
        if (area < minArea || area > 0.97f) return false

        // Convexity check: all cross products of consecutive edges must have same sign
        var sign = 0
        for (i in 0 until 4) {
            val a = pts[i]
            val b = pts[(i + 1) % 4]
            val c = pts[(i + 2) % 4]
            val cp = cross(a, b, c)
            if (abs(cp) < 1e-4f) return false
            val curSign = if (cp > 0f) 1 else -1
            if (sign == 0) sign = curSign else if (sign != curSign) return false
        }

        // Minimum side length and reasonable perspective angles (cos between -0.82 and 0.82 -> ~35..145 deg)
        for (i in 0 until 4) {
            val prev = pts[(i + 3) % 4]
            val curr = pts[i]
            val next = pts[(i + 1) % 4]
            val v1x = prev.x - curr.x
            val v1y = prev.y - curr.y
            val v2x = next.x - curr.x
            val v2y = next.y - curr.y
            val len1 = hypot(v1x.toDouble(), v1y.toDouble()).toFloat()
            val len2 = hypot(v2x.toDouble(), v2y.toDouble()).toFloat()
            if (len1 < 0.14f || len2 < 0.14f) return false
            val cosAngle = (v1x * v2x + v1y * v2y) / (len1 * len2)
            if (abs(cosAngle) > 0.82f) return false
        }
        return true
    }

    private fun quadAreaNormalized(q: DocumentQuad): Float {
        val pts = q.asList()
        var sum = 0f
        for (i in 0 until 4) {
            val a = pts[i]
            val b = pts[(i + 1) % 4]
            sum += a.x * b.y - b.x * a.y
        }
        return abs(sum) * 0.5f
    }

    private fun polygonPerimeter(pts: List<PointF>): Float {
        var p = 0f
        for (i in pts.indices) {
            val a = pts[i]
            val b = pts[(i + 1) % pts.size]
            p += hypot((b.x - a.x).toDouble(), (b.y - a.y).toDouble()).toFloat()
        }
        return p
    }

    private fun cross(o: PointF, a: PointF, b: PointF): Float =
        (a.x - o.x) * (b.y - o.y) - (a.y - o.y) * (b.x - o.x)

    private fun triangleArea(a: PointF, b: PointF, c: PointF): Float =
        abs(cross(a, b, c)) * 0.5f

    private fun distSq(a: PointF, b: PointF): Float {
        val dx = a.x - b.x
        val dy = a.y - b.y
        return dx * dx + dy * dy
    }
}

/**
 * CameraX [ImageAnalysis.Analyzer] that extracts the downscaled Y-plane directly (zero RGB overhead),
 * runs [DocumentDetector.detectQuadFromLuma], applies exponential corner smoothing, and tracks
 * 1.2-second steadiness for hands-free Auto-Capture.
 */
class LiveDocumentAnalyzer(
    private val isAutoCaptureEnabled: () -> Boolean,
    private val isCaptureBusy: () -> Boolean,
    private val onStateUpdate: (LiveDetectionState) -> Unit
) : ImageAnalysis.Analyzer {

    private var smoothedQuad: DocumentQuad? = null
    private var anchorQuad: DocumentQuad? = null
    private var steadyStartMs: Long = 0L
    private var lastDetectedMs: Long = 0L
    private var lastAutoCaptureMs: Long = 0L
    private var autoCaptureCounter: Long = 0L
    private var lastFrameProcessMs: Long = 0L

    override fun analyze(image: ImageProxy) {
        try {
            val now = System.currentTimeMillis()
            // Cap analysis to ~30 fps for silky smooth performance and low battery draw
            if (now - lastFrameProcessMs < 30L) {
                return
            }
            lastFrameProcessMs = now

            val yPlane = image.planes.firstOrNull() ?: return
            val srcW = image.width
            val srcH = image.height
            if (srcW <= 0 || srcH <= 0) return

            val rotation = image.imageInfo.rotationDegrees
            val uprightW = if (rotation == 90 || rotation == 270) srcH else srcW
            val uprightH = if (rotation == 90 || rotation == 270) srcW else srcH

            val targetMax = 144
            val scale = targetMax.toFloat() / max(uprightW, uprightH)
            val dstW = max(48, (uprightW * scale).roundToInt())
            val dstH = max(48, (uprightH * scale).roundToInt())

            val luma = extractRotatedDownscaledLuma(
                buffer = yPlane.buffer,
                rowStride = yPlane.rowStride,
                pixelStride = yPlane.pixelStride,
                srcW = srcW,
                srcH = srcH,
                dstW = dstW,
                dstH = dstH,
                rotationDegrees = rotation
            )

            val rawQuad = DocumentDetector.detectQuadFromLuma(luma, dstW, dstH, strictLiveMode = true)

            if (rawQuad != null) {
                lastDetectedMs = now
                val prev = smoothedQuad
                val nextSmoothed = if (prev == null || maxCornerDelta(prev, rawQuad) > 0.22f) {
                    rawQuad
                } else {
                    lerpQuad(prev, rawQuad, 0.35f)
                }
                smoothedQuad = nextSmoothed

                val anchor = anchorQuad
                if (anchor == null || maxCornerDelta(anchor, nextSmoothed) > 0.035f) {
                    anchorQuad = nextSmoothed
                    steadyStartMs = now
                }

                val steadyElapsed = now - steadyStartMs
                val inCooldown = (now - lastAutoCaptureMs) < 2600L || isCaptureBusy()
                val autoOn = isAutoCaptureEnabled()

                val progress = if (autoOn && !inCooldown) {
                    (steadyElapsed.toFloat() / 1200f).coerceIn(0f, 1f)
                } else {
                    0f
                }

                var triggeredId = autoCaptureCounter
                if (autoOn && !inCooldown && steadyElapsed >= 1200L) {
                    lastAutoCaptureMs = now
                    steadyStartMs = now
                    autoCaptureCounter++
                    triggeredId = autoCaptureCounter
                }

                val guidance = when {
                    inCooldown && isCaptureBusy() -> "Capturing..."
                    autoOn && steadyElapsed >= 300L && !inCooldown -> "Hold steady..."
                    else -> "Document detected"
                }

                onStateUpdate(
                    LiveDetectionState(
                        quad = nextSmoothed,
                        guidanceText = guidance,
                        isDocumentDetected = true,
                        stabilityProgress = progress,
                        uprightFrameWidth = uprightW,
                        uprightFrameHeight = uprightH,
                        autoCaptureTriggerId = triggeredId
                    )
                )
            } else {
                // Keep brief 350ms grace period to prevent single-frame flicker
                val lostFor = now - lastDetectedMs
                if (lostFor > 350L) {
                    smoothedQuad = null
                    anchorQuad = null
                    steadyStartMs = 0L
                    onStateUpdate(
                        LiveDetectionState(
                            quad = null,
                            guidanceText = "Looking for document...",
                            isDocumentDetected = false,
                            stabilityProgress = 0f,
                            uprightFrameWidth = uprightW,
                            uprightFrameHeight = uprightH,
                            autoCaptureTriggerId = autoCaptureCounter
                        )
                    )
                } else {
                    onStateUpdate(
                        LiveDetectionState(
                            quad = smoothedQuad,
                            guidanceText = "Hold steady...",
                            isDocumentDetected = smoothedQuad != null,
                            stabilityProgress = 0f,
                            uprightFrameWidth = uprightW,
                            uprightFrameHeight = uprightH,
                            autoCaptureTriggerId = autoCaptureCounter
                        )
                    )
                }
            }
        } catch (_: Throwable) {
            // Keep analyzer resilient against occasional transient frames
        } finally {
            image.close()
        }
    }

    private fun extractRotatedDownscaledLuma(
        buffer: java.nio.ByteBuffer,
        rowStride: Int,
        pixelStride: Int,
        srcW: Int,
        srcH: Int,
        dstW: Int,
        dstH: Int,
        rotationDegrees: Int
    ): IntArray {
        val out = IntArray(dstW * dstH)
        val capacity = buffer.limit()
        for (dy in 0 until dstH) {
            val v = (dy + 0.5f) / dstH
            val rowOffset = dy * dstW
            for (dx in 0 until dstW) {
                val u = (dx + 0.5f) / dstW
                val sx: Int
                val sy: Int
                when (rotationDegrees) {
                    90 -> {
                        sx = (v * (srcW - 1)).toInt()
                        sy = ((1f - u) * (srcH - 1)).toInt()
                    }
                    180 -> {
                        sx = ((1f - u) * (srcW - 1)).toInt()
                        sy = ((1f - v) * (srcH - 1)).toInt()
                    }
                    270 -> {
                        sx = ((1f - v) * (srcW - 1)).toInt()
                        sy = (u * (srcH - 1)).toInt()
                    }
                    else -> {
                        sx = (u * (srcW - 1)).toInt()
                        sy = (v * (srcH - 1)).toInt()
                    }
                }
                val idx = sy * rowStride + sx * pixelStride
                out[rowOffset + dx] = if (idx in 0 until capacity) {
                    buffer.get(idx).toInt() and 0xFF
                } else {
                    0
                }
            }
        }
        return out
    }

    private fun maxCornerDelta(a: DocumentQuad, b: DocumentQuad): Float {
        val al = a.asList()
        val bl = b.asList()
        var maxD = 0f
        for (i in 0 until 4) {
            val d = hypot((al[i].x - bl[i].x).toDouble(), (al[i].y - bl[i].y).toDouble()).toFloat()
            if (d > maxD) maxD = d
        }
        return maxD
    }

    private fun lerpQuad(a: DocumentQuad, b: DocumentQuad, alpha: Float): DocumentQuad {
        fun lerpPt(p1: PointF, p2: PointF): PointF = PointF(
            p1.x + (p2.x - p1.x) * alpha,
            p1.y + (p2.y - p1.y) * alpha
        )
        return DocumentQuad(
            topLeft = lerpPt(a.topLeft, b.topLeft),
            topRight = lerpPt(a.topRight, b.topRight),
            bottomRight = lerpPt(a.bottomRight, b.bottomRight),
            bottomLeft = lerpPt(a.bottomLeft, b.bottomLeft)
        )
    }
}
