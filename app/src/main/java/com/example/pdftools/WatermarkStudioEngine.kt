package com.example.pdftools

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import com.example.pdfeditor.PdfEditorEngine
import com.tom_roush.pdfbox.contentstream.operator.Operator
import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSBase
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.cos.COSNumber
import com.tom_roush.pdfbox.cos.COSString
import com.tom_roush.pdfbox.pdfparser.PDFStreamParser
import com.tom_roush.pdfbox.pdfwriter.ContentStreamWriter
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDStream
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.form.PDFormXObject
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import com.tom_roush.pdfbox.util.Matrix
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min

/**
 * Apache PDFBox engine for Interactive Watermark Studio:
 * - Adds precision Text & Image/Logo watermarks with transparency, rotation, count/grid/tiled layout, and page scopes.
 * - Detects text stamps, rotated/low-opacity watermarks, Form XObjects, and watermark annotations.
 * - Removes matching watermarks across the entire PDF or current page at the PDF content-stream, XObject,
 *   OCG, and annotation level (with clean background-matched masking fallback for custom-encoded/flattened stamps).
 */
object WatermarkStudioEngine {

    private val WATERMARK_KEYWORDS = listOf(
        "CONFIDENTIAL", "DRAFT", "SAMPLE", "WATERMARK", "DO NOT COPY",
        "COPY ONLY", "PREVIEW", "TRIAL", "CAMSCANNER", "UNOFFICIAL",
        "INTERNAL USE", "SECRET", "DUPLICATE", "VOID", "PAID", "APPROVED"
    )

    private val REPEATED_ID_REGEX = Regex("^[A-Z0-9_-]{6,18}$")

    // =========================================================================
    // A. ADD WATERMARK (Text & Image/Logo, Single / Grid / Tiled, Page Scope)
    // =========================================================================

    suspend fun applyAddWatermark(
        sourceFile: File,
        outputFile: File,
        config: WatermarkAddConfig,
        currentPageIndex: Int
    ): Int = withContext(Dispatchers.IO) {
        PDDocument.load(sourceFile).use { doc ->
            val totalPages = doc.numberOfPages
            val targetPages = resolveWatermarkTargetPages(
                scope = config.pageScope,
                currentPageIndex = currentPageIndex,
                totalPages = totalPages,
                customSpec = config.customPagesSpec
            )
            val placements = computeWatermarkPlacements(config)
            val alpha = config.opacity.coerceIn(0.10f, 1.0f)

            val logoBitmap: Bitmap? = if (config.contentType == WatermarkContentType.IMAGE && !config.imagePath.isNullOrBlank()) {
                val f = File(config.imagePath)
                if (f.exists()) BitmapFactory.decodeFile(f.absolutePath) else null
            } else null

            try {
                val pdLogo = logoBitmap?.let { LosslessFactory.createFromImage(doc, it) }
                val logoAspect = if (logoBitmap != null && logoBitmap.width > 0) {
                    logoBitmap.height.toFloat() / logoBitmap.width.toFloat()
                } else 0.5f

                for (pageIdx in targetPages) {
                    if (pageIdx !in 0 until totalPages) continue
                    val page = doc.getPage(pageIdx)
                    val box = page.cropBox ?: page.mediaBox
                    val originX = box.lowerLeftX
                    val originY = box.lowerLeftY
                    val pageW = box.width
                    val pageH = box.height

                    PDPageContentStream(
                        doc,
                        page,
                        PDPageContentStream.AppendMode.APPEND,
                        true,
                        true
                    ).use { cs ->
                        cs.saveGraphicsState()
                        val gs = PDExtendedGraphicsState().apply {
                            nonStrokingAlphaConstant = alpha
                            strokingAlphaConstant = alpha
                        }
                        cs.setGraphicsStateParameters(gs)

                        when (config.contentType) {
                            WatermarkContentType.TEXT -> {
                                val safeText = PdfEditorEngine.sanitizeWinAnsi(config.text.ifBlank { "CONFIDENTIAL" })
                                val font = PDType1Font.HELVETICA_BOLD
                                val fontSize = config.fontSizePt.coerceIn(10f, 96f)
                                val lines = safeText.split("\n")
                                val lineHeight = fontSize * 1.22f
                                val r = Color.red(config.colorArgb)
                                val g = Color.green(config.colorArgb)
                                val b = Color.blue(config.colorArgb)
                                cs.setNonStrokingColor(r, g, b)

                                for (pt in placements) {
                                    val cx = originX + pt.xNorm * pageW
                                    val cy = originY + (1f - pt.yNorm) * pageH
                                    val rad = Math.toRadians(-pt.angleDeg.toDouble())
                                    val totalH = lines.size * lineHeight

                                    lines.forEachIndexed { lineIdx, line ->
                                        val textW = runCatching {
                                            font.getStringWidth(line) / 1000f * fontSize
                                        }.getOrDefault(line.length * fontSize * 0.55f)
                                        val localX = -textW / 2f
                                        val localY = (totalH / 2f) - (lineIdx * lineHeight) - fontSize * 0.82f

                                        val m = Matrix.getTranslateInstance(cx, cy)
                                        m.concatenate(Matrix.getRotateInstance(rad, 0f, 0f))
                                        m.concatenate(Matrix.getTranslateInstance(localX, localY))

                                        cs.beginText()
                                        cs.setFont(font, fontSize)
                                        cs.setTextMatrix(m)
                                        cs.showText(line)
                                        cs.endText()
                                    }
                                }
                            }

                            WatermarkContentType.IMAGE -> {
                                if (pdLogo != null) {
                                    val drawW = (config.imageSizeNorm.coerceIn(0.08f, 0.75f) * pageW)
                                    val drawH = (drawW * logoAspect).coerceIn(24f, pageH * 0.75f)
                                    for (pt in placements) {
                                        val cx = originX + pt.xNorm * pageW
                                        val cy = originY + (1f - pt.yNorm) * pageH
                                        val rad = Math.toRadians(-pt.angleDeg.toDouble())
                                        cs.saveGraphicsState()
                                        cs.transform(Matrix.getTranslateInstance(cx, cy))
                                        cs.transform(Matrix.getRotateInstance(rad, 0f, 0f))
                                        cs.drawImage(pdLogo, -drawW / 2f, -drawH / 2f, drawW, drawH)
                                        cs.restoreGraphicsState()
                                    }
                                }
                            }
                        }

                        cs.restoreGraphicsState()
                    }
                }
            } finally {
                logoBitmap?.recycle()
            }

            doc.save(outputFile)
            totalPages
        }
    }

    // =========================================================================
    // B. WATERMARK DETECTION (Text Runs, Rotated Stamps, XObjects, Annotations)
    // =========================================================================

    suspend fun detectPageWatermarkElements(
        pdfFile: File,
        pageIndex: Int
    ): List<DetectedWatermarkElement> = withContext(Dispatchers.IO) {
        val pageItems = mutableListOf<DetectedWatermarkElement>()
        val globalCounts = mutableMapOf<String, Int>()

        runCatching {
            PDDocument.load(pdfFile).use { doc ->
                if (pageIndex !in 0 until doc.numberOfPages) return@use

                // Sample frequency across document (up to 16 pages for instant response)
                val pagesToSample = buildSet {
                    add(pageIndex)
                    val limit = min(doc.numberOfPages, 16)
                    for (i in 0 until limit) add(i)
                }

                for (pIdx in pagesToSample) {
                    val extracted = extractRawTextRunsForPage(doc, pIdx)
                    for (item in extracted) {
                        globalCounts[item.normalizedPatternKey] =
                            (globalCounts[item.normalizedPatternKey] ?: 0) + 1
                    }
                    if (pIdx == pageIndex) {
                        pageItems.addAll(extracted)
                    }
                }

                // Count repeated Image XObject signatures across sampled pages (e.g. logo stamps)
                val imageSigPageHits = mutableMapOf<String, MutableSet<Int>>()
                for (pIdx in pagesToSample) {
                    val pRes = doc.getPage(pIdx).resources ?: continue
                    for (xName in pRes.xObjectNames) {
                        val imgObj = runCatching { pRes.getXObject(xName) }.getOrNull() as? PDImageXObject ?: continue
                        val sig = "${imgObj.width}x${imgObj.height}"
                        imageSigPageHits.getOrPut(sig) { mutableSetOf() }.add(pIdx)
                    }
                }

                // Detect watermark Form XObjects & Image XObjects on current page
                val currentPage = doc.getPage(pageIndex)
                val resources = currentPage.resources
                if (resources != null) {
                    // Extract exact bounding boxes of drawn XObjects on current page
                    val drawnXObjPlacements = extractXObjectDrawPlacements(currentPage)

                    for (name in resources.xObjectNames) {
                        val xObj = runCatching { resources.getXObject(name) }.getOrNull()
                        val xName = name.name
                        val isWmName = xName.contains("wm", ignoreCase = true) ||
                            xName.contains("water", ignoreCase = true) ||
                            xName.contains("stamp", ignoreCase = true) ||
                            xName.contains("logo", ignoreCase = true) ||
                            xName.contains("bg", ignoreCase = true)

                        if (xObj is PDFormXObject) {
                            val innerText = extractTextFromFormXObject(xObj).trim()
                            if (isWmName || (innerText.isNotEmpty() && isLikelyWatermarkText(innerText, 0f, 24f, 3))) {
                                val key = normalizeWatermarkKey(innerText.ifBlank { xName })
                                val count = max(globalCounts[key] ?: 1, doc.numberOfPages)
                                val placement = drawnXObjPlacements.firstOrNull { it.xObjectName == xName }
                                pageItems.add(
                                    DetectedWatermarkElement(
                                        pageIndex = pageIndex,
                                        kind = DetectedWatermarkKind.XOBJECT_OVERLAY,
                                        text = innerText.ifBlank { "Stamp ($xName)" },
                                        normalizedPatternKey = key,
                                        leftNorm = placement?.leftNorm ?: 0.15f,
                                        topNorm = placement?.topNorm ?: 0.25f,
                                        rightNorm = placement?.rightNorm ?: 0.85f,
                                        bottomNorm = placement?.bottomNorm ?: 0.75f,
                                        rotationDeg = -45f,
                                        fontSizePt = 32f,
                                        isLowOpacity = true,
                                        xObjectName = xName,
                                        occurrenceCountInDoc = count,
                                        isLikelyWatermark = true
                                    )
                                )
                            }
                        } else if (xObj is PDImageXObject) {
                            val sig = "${xObj.width}x${xObj.height}"
                            val pagesWithSig = imageSigPageHits[sig]?.size ?: 1
                            val matchesOnPage = drawnXObjPlacements.filter { it.xObjectName == xName }
                            val isOverlay = matchesOnPage.any { it.isLowOpacity } ||
                                isWmName ||
                                (pagesToSample.size >= 2 && pagesWithSig >= 2 && xObj.width <= 1600 && xObj.height <= 1600)
                            val firstBounds = matchesOnPage.firstOrNull()
                            if (firstBounds != null) {
                                // Skip full-bleed scanned page background images (covering >92% of page)
                                val coverage = (firstBounds.rightNorm - firstBounds.leftNorm) * (firstBounds.bottomNorm - firstBounds.topNorm)
                                if (coverage < 0.90f || isOverlay) {
                                    pageItems.add(
                                        DetectedWatermarkElement(
                                            pageIndex = pageIndex,
                                            kind = DetectedWatermarkKind.IMAGE_OVERLAY,
                                            text = "Logo / Image ($xName)",
                                            normalizedPatternKey = "IMG_$sig",
                                            leftNorm = firstBounds.leftNorm,
                                            topNorm = firstBounds.topNorm,
                                            rightNorm = firstBounds.rightNorm,
                                            bottomNorm = firstBounds.bottomNorm,
                                            isLowOpacity = firstBounds.isLowOpacity,
                                            xObjectName = xName,
                                            imageSignature = sig,
                                            occurrenceCountInDoc = max(pagesWithSig, matchesOnPage.size),
                                            isLikelyWatermark = isOverlay && coverage < 0.90f
                                        )
                                    )
                                }
                            }
                        }
                    }
                }

                // Watermark / Stamp Annotations
                val box = currentPage.cropBox ?: currentPage.mediaBox
                val pW = box.width.coerceAtLeast(100f)
                val pH = box.height.coerceAtLeast(100f)
                currentPage.annotations?.forEach { annot ->
                    val subtype = annot.subtype.orEmpty()
                    if (subtype.equals("Watermark", ignoreCase = true) ||
                        subtype.equals("Stamp", ignoreCase = true)
                    ) {
                        val rect = annot.rectangle
                        val label = annot.contents?.trim().orEmpty().ifBlank { "$subtype Overlay" }
                        val key = normalizeWatermarkKey(label)
                        val l = if (rect != null) ((rect.lowerLeftX - box.lowerLeftX) / pW).coerceIn(0f, 0.95f) else 0.15f
                        val r = if (rect != null) ((rect.upperRightX - box.lowerLeftX) / pW).coerceIn(l + 0.05f, 1f) else 0.85f
                        val t = if (rect != null) (1f - (rect.upperRightY - box.lowerLeftY) / pH).coerceIn(0f, 0.95f) else 0.30f
                        val b = if (rect != null) (1f - (rect.lowerLeftY - box.lowerLeftY) / pH).coerceIn(t + 0.04f, 1f) else 0.70f
                        pageItems.add(
                            DetectedWatermarkElement(
                                pageIndex = pageIndex,
                                kind = DetectedWatermarkKind.ANNOTATION_STAMP,
                                text = label,
                                normalizedPatternKey = key,
                                leftNorm = l,
                                topNorm = t,
                                rightNorm = r,
                                bottomNorm = b,
                                isLowOpacity = true,
                                occurrenceCountInDoc = globalCounts[key] ?: 1,
                                isLikelyWatermark = true
                            )
                        )
                    }
                }
            }
        }

        // Enrich occurrence counts & watermark likelihood
        val samePageCounts = pageItems.groupingBy { it.normalizedPatternKey }.eachCount()
        pageItems.map { item ->
            val docCount = max(globalCounts[item.normalizedPatternKey] ?: 1, samePageCounts[item.normalizedPatternKey] ?: 1)
            val likely = item.isLikelyWatermark ||
                isLikelyWatermarkText(item.text, item.rotationDeg, item.fontSizePt, docCount) ||
                (samePageCounts[item.normalizedPatternKey] ?: 0) >= 3
            item.copy(
                occurrenceCountInDoc = docCount,
                isLikelyWatermark = likely
            )
        }
    }

    private fun extractRawTextRunsForPage(doc: PDDocument, pageIndex: Int): List<DetectedWatermarkElement> {
        val page = doc.getPage(pageIndex)
        val box = page.cropBox ?: page.mediaBox
        val rot = ((page.rotation % 360) + 360) % 360
        val fallbackW = (if (rot == 90 || rot == 270) box.height else box.width).coerceAtLeast(100f)
        val fallbackH = (if (rot == 90 || rot == 270) box.width else box.height).coerceAtLeast(100f)

        val results = mutableListOf<DetectedWatermarkElement>()
        val stripper = object : PDFTextStripper() {
            override fun writeString(text: String, textPositions: MutableList<TextPosition>) {
                if (text.isBlank() || textPositions.isEmpty()) return
                val chunks = splitPositionsIntoRuns(textPositions)
                for (chunk in chunks) {
                    val str = chunk.joinToString("") { it.unicode }.trim()
                    if (str.isEmpty()) continue
                    val first = chunk.first()
                    val pW = if (first.pageWidth > 10f) first.pageWidth else fallbackW
                    val pH = if (first.pageHeight > 10f) first.pageHeight else fallbackH

                    val m = first.textMatrix
                    val angleDeg = Math.toDegrees(atan2(m.shearY.toDouble(), m.scaleX.toDouble())).toFloat()
                    val fontPt = when {
                        first.fontSizeInPt in 4f..160f -> first.fontSizeInPt
                        first.fontSize in 4f..160f -> first.fontSize
                        else -> (first.heightDir * 1.3f).coerceIn(7f, 96f)
                    }

                    var minX = Float.MAX_VALUE
                    var maxX = 0f
                    var minY = Float.MAX_VALUE
                    var maxY = 0f
                    for (tp in chunk) {
                        val h = max(tp.heightDir, fontPt * 0.72f)
                        val x1 = tp.xDirAdj
                        val x2 = tp.xDirAdj + max(tp.widthDirAdj, fontPt * 0.45f)
                        val y1 = tp.yDirAdj - h * 1.1f
                        val y2 = tp.yDirAdj + h * 0.25f
                        if (x1 < minX) minX = x1
                        if (x2 > maxX) maxX = x2
                        if (y1 < minY) minY = y1
                        if (y2 > maxY) maxY = y2
                    }

                    val l = (minX / pW).coerceIn(0f, 0.98f)
                    val t = (minY / pH).coerceIn(0f, 0.98f)
                    val r = (maxX / pW).coerceIn(l + 0.02f, 1f)
                    val b = (maxY / pH).coerceIn(t + 0.015f, 1f)

                    results.add(
                        DetectedWatermarkElement(
                            pageIndex = pageIndex,
                            kind = DetectedWatermarkKind.TEXT_STAMP,
                            text = str,
                            normalizedPatternKey = normalizeWatermarkKey(str),
                            leftNorm = l,
                            topNorm = t,
                            rightNorm = r,
                            bottomNorm = b,
                            rotationDeg = angleDeg,
                            fontSizePt = fontPt,
                            isLikelyWatermark = isLikelyWatermarkText(str, angleDeg, fontPt, 1)
                        )
                    )
                }
            }
        }.apply {
            sortByPosition = false // Keep rotated / overlaid watermarks grouped as drawn in stream
            startPage = pageIndex + 1
            endPage = pageIndex + 1
        }
        runCatching { stripper.getText(doc) }
        return results
    }

    private fun splitPositionsIntoRuns(positions: List<TextPosition>): List<List<TextPosition>> {
        val chunks = mutableListOf<List<TextPosition>>()
        val current = mutableListOf<TextPosition>()
        for (tp in positions) {
            if (current.isEmpty()) {
                if (tp.unicode.isNotBlank()) current.add(tp)
                continue
            }
            val prev = current.last()
            val gap = abs(tp.xDirAdj - (prev.xDirAdj + prev.widthDirAdj))
            val vertGap = abs(tp.yDirAdj - prev.yDirAdj)
            val prevAngle = atan2(prev.textMatrix.shearY.toDouble(), prev.textMatrix.scaleX.toDouble())
            val currAngle = atan2(tp.textMatrix.shearY.toDouble(), tp.textMatrix.scaleX.toDouble())
            val angleDiff = abs(prevAngle - currAngle)
            val pt = max(prev.fontSizeInPt, 10f)

            if (angleDiff > 0.15 || (angleDiff < 0.05 && (gap > pt * 2.2f || vertGap > pt * 1.4f))) {
                trimPositions(current)?.let { chunks.add(it) }
                current.clear()
                if (tp.unicode.isNotBlank()) current.add(tp)
            } else {
                current.add(tp)
            }
        }
        trimPositions(current)?.let { chunks.add(it) }
        return chunks
    }

    private fun trimPositions(list: List<TextPosition>): List<TextPosition>? {
        val s = list.indexOfFirst { it.unicode.isNotBlank() }
        if (s == -1) return null
        val e = list.indexOfLast { it.unicode.isNotBlank() }
        return if (e >= s) list.subList(s, e + 1).toList() else null
    }

    private fun isLikelyWatermarkText(
        text: String,
        rotationDeg: Float,
        fontSizePt: Float,
        occurrenceCount: Int
    ): Boolean {
        val upper = text.trim().uppercase(Locale.US)
        if (upper.isEmpty()) return false
        val absAngle = abs(rotationDeg) % 180f
        val isDiagonal = absAngle in 8f..82f || absAngle in 98f..172f
        if (isDiagonal) return true
        if (fontSizePt >= 26f && upper.length <= 42) return true
        if (WATERMARK_KEYWORDS.any { upper.contains(it) }) return true
        if (occurrenceCount >= 4 && REPEATED_ID_REGEX.matches(upper)) return true
        if (occurrenceCount >= 6 && upper.length <= 28) return true
        return false
    }

    // =========================================================================
    // C. DEEP PDFBOX REMOVAL (Content Stream + Form XObjects + OCG + Annotations)
    // =========================================================================

    /**
     * Removes ALL instances matching [target] across all pages (or current page only) using
     * PDFBox content-stream token filtering, Form XObject filtering, OCG/Annotation cleanup,
     * and clean white background masking fallback for custom-encoded/flattened watermarks.
     */
    suspend fun removeMatchingWatermarks(
        sourceFile: File,
        outputFile: File,
        target: DetectedWatermarkElement,
        scope: WatermarkRemoveScope,
        currentPageBitmap: Bitmap? = null
    ): WatermarkRemovalResult = withContext(Dispatchers.IO) {
        val targetKey = target.normalizedPatternKey
        val targetSkeleton = watermarkSkeleton(target.text)

        var totalRemoved = 0
        val affectedPages = mutableSetOf<Int>()

        PDDocument.load(sourceFile).use { doc ->
            val pagesToProcess = when (scope) {
                WatermarkRemoveScope.ALL_PAGES -> (0 until doc.numberOfPages).toList()
                WatermarkRemoveScope.CURRENT_PAGE -> listOf(target.pageIndex.coerceIn(0, doc.numberOfPages - 1))
            }

            // 1. Strip matching Watermark OCG layers if present
            stripWatermarkOcgIfMatching(doc, target.text)

            for (pIdx in pagesToProcess) {
                val page = doc.getPage(pIdx)
                var removedOnPage = 0

                // 2. Remove matching Watermark / Stamp annotations
                removedOnPage += removeMatchingAnnotations(page) { annotText, subtype ->
                    subtype.equals("Watermark", ignoreCase = true) ||
                        matchesWatermarkPattern(annotText, targetKey, targetSkeleton)
                }

                // 3. Remove matching text operators, Form XObjects & Image XObjects from PDF content stream
                removedOnPage += filterPageContentStream(
                    doc = doc,
                    page = page,
                    targetXObjectName = target.xObjectName,
                    targetImageSignature = target.imageSignature,
                    shouldStripText = { text, isRotated, isLowAlpha ->
                        target.kind != DetectedWatermarkKind.IMAGE_OVERLAY && (
                            matchesWatermarkPattern(text, targetKey, targetSkeleton) ||
                                (target.kind == DetectedWatermarkKind.TEXT_STAMP &&
                                    isRotated && isLowAlpha && targetKey.length >= 4 &&
                                    normalizeWatermarkKey(text).contains(targetKey))
                            )
                    },
                    shouldStripXObject = { xName, innerText ->
                        (target.xObjectName != null && xName == target.xObjectName) ||
                            (innerText.isNotBlank() && matchesWatermarkPattern(innerText, targetKey, targetSkeleton))
                    },
                    shouldStripImageXObject = { xName, imgSig, _ ->
                        target.kind == DetectedWatermarkKind.IMAGE_OVERLAY && (
                            (target.xObjectName != null && xName == target.xObjectName) ||
                                (target.imageSignature != null && imgSig == target.imageSignature)
                            )
                    }
                )

                // 4. Fallback clean background-matched masking if custom CID font encoding prevented raw COSString matching
                if (removedOnPage == 0 && target.kind == DetectedWatermarkKind.TEXT_STAMP) {
                    val runsOnPage = extractRawTextRunsForPage(doc, pIdx)
                    val matchingRuns = runsOnPage.filter { run ->
                        run.normalizedPatternKey == targetKey ||
                            watermarkSkeleton(run.text) == targetSkeleton ||
                            matchesWatermarkPattern(run.text, targetKey, targetSkeleton)
                    }
                    if (matchingRuns.isNotEmpty()) {
                        val bgRef = if (pIdx == target.pageIndex) currentPageBitmap else null
                        maskWatermarkRectsOnPage(doc, page, matchingRuns, bgRef)
                        removedOnPage += matchingRuns.size
                    }
                }

                if (removedOnPage > 0) {
                    totalRemoved += removedOnPage
                    affectedPages.add(pIdx)
                }
            }

            doc.save(outputFile)
        }

        WatermarkRemovalResult(
            workingFile = outputFile,
            removedCount = totalRemoved,
            affectedPages = affectedPages.size,
            matchedLabel = target.text.take(30)
        )
    }

    /**
     * One-tap "Scan & Remove All Watermarks": automatically detects repeated diagonal/stamp/header/footer
     * watermarks across the entire PDF and strips them cleanly.
     */
    suspend fun scanAndRemoveAllWatermarks(
        sourceFile: File,
        outputFile: File,
        scope: WatermarkRemoveScope,
        currentPageIndex: Int,
        currentPageBitmap: Bitmap? = null
    ): WatermarkRemovalResult = withContext(Dispatchers.IO) {
        var totalRemoved = 0
        val affectedPages = mutableSetOf<Int>()

        PDDocument.load(sourceFile).use { doc ->
            val pagesToProcess = when (scope) {
                WatermarkRemoveScope.ALL_PAGES -> (0 until doc.numberOfPages).toList()
                WatermarkRemoveScope.CURRENT_PAGE -> listOf(currentPageIndex.coerceIn(0, doc.numberOfPages - 1))
            }

            // Detect repeated / rotated / keyword watermark keys across the document
            val keyPageHits = mutableMapOf<String, MutableSet<Int>>()
            val keyTotalHits = mutableMapOf<String, Int>()
            val rotatedOrKeywordKeys = mutableSetOf<String>()

            val sampleCount = min(doc.numberOfPages, 20)
            for (pIdx in 0 until sampleCount) {
                val runs = extractRawTextRunsForPage(doc, pIdx)
                val pageFreq = runs.groupingBy { it.normalizedPatternKey }.eachCount()
                for (run in runs) {
                    val k = run.normalizedPatternKey
                    if (k.length < 3) continue
                    keyPageHits.getOrPut(k) { mutableSetOf() }.add(pIdx)
                    keyTotalHits[k] = (keyTotalHits[k] ?: 0) + 1
                    val absA = abs(run.rotationDeg) % 180f
                    val isDiag = absA in 8f..82f || absA in 98f..172f
                    if (isDiag ||
                        run.fontSizePt >= 28f ||
                        WATERMARK_KEYWORDS.any { k.contains(it) } ||
                        (pageFreq[k] ?: 0) >= 3
                    ) {
                        rotatedOrKeywordKeys.add(k)
                    }
                }
            }

            // Also include any short alphanumeric ID repeated across >= 2 pages or >= 4 times total
            val targetKeys = mutableSetOf<String>()
            targetKeys.addAll(rotatedOrKeywordKeys)
            for ((k, total) in keyTotalHits) {
                val pageSpread = keyPageHits[k]?.size ?: 0
                if ((total >= 4 && REPEATED_ID_REGEX.matches(k)) ||
                    (sampleCount >= 3 && pageSpread >= sampleCount && k.length <= 24 && WATERMARK_KEYWORDS.any { k.contains(it) })
                ) {
                    targetKeys.add(k)
                }
            }
            val targetSkeletons = targetKeys.map { watermarkSkeleton(it) }.filter { it.length >= 4 }.toSet()

            stripWatermarkOcgIfMatching(doc, "watermark")

            for (pIdx in pagesToProcess) {
                val page = doc.getPage(pIdx)
                var removedOnPage = 0

                removedOnPage += removeMatchingAnnotations(page) { _, subtype ->
                    subtype.equals("Watermark", ignoreCase = true) || subtype.equals("Stamp", ignoreCase = true)
                }

                removedOnPage += filterPageContentStream(
                    doc = doc,
                    page = page,
                    targetXObjectName = null,
                    targetImageSignature = null,
                    shouldStripText = { text, isRotated, isLowAlpha ->
                        val k = normalizeWatermarkKey(text)
                        val sk = watermarkSkeleton(text)
                        k in targetKeys ||
                            (sk.length >= 4 && sk in targetSkeletons) ||
                            (isRotated && k.length >= 2) ||
                            (isLowAlpha && k.length >= 3 && WATERMARK_KEYWORDS.any { k.contains(it) })
                    },
                    shouldStripXObject = { xName, innerText ->
                        val isWmName = xName.contains("wm", ignoreCase = true) ||
                            xName.contains("water", ignoreCase = true) ||
                            xName.contains("stamp", ignoreCase = true)
                        val k = normalizeWatermarkKey(innerText)
                        isWmName || (k.isNotEmpty() && k in targetKeys)
                    },
                    shouldStripImageXObject = { xName, _, isLowAlpha ->
                        isLowAlpha ||
                            xName.contains("wm", ignoreCase = true) ||
                            xName.contains("water", ignoreCase = true) ||
                            xName.contains("stamp", ignoreCase = true)
                    }
                )

                // Mask fallback if any detected watermark runs remain (e.g., custom CID font encoding)
                val remainingRuns = extractRawTextRunsForPage(doc, pIdx).filter { run ->
                    val k = run.normalizedPatternKey
                    val sk = watermarkSkeleton(run.text)
                    k in targetKeys || (sk.length >= 4 && sk in targetSkeletons)
                }
                if (remainingRuns.isNotEmpty()) {
                    val bgRef = if (pIdx == currentPageIndex) currentPageBitmap else null
                    maskWatermarkRectsOnPage(doc, page, remainingRuns, bgRef)
                    removedOnPage += remainingRuns.size
                }

                if (removedOnPage > 0) {
                    totalRemoved += removedOnPage
                    affectedPages.add(pIdx)
                }
            }

            doc.save(outputFile)
        }

        WatermarkRemovalResult(
            workingFile = outputFile,
            removedCount = totalRemoved,
            affectedPages = affectedPages.size,
            matchedLabel = "auto-detected watermarks"
        )
    }

    private fun stripWatermarkOcgIfMatching(doc: PDDocument, hintText: String) {
        runCatching {
            val ocProps = doc.documentCatalog?.ocProperties ?: return
            val hintLower = hintText.lowercase(Locale.US)
            ocProps.optionalContentGroups.forEach { group ->
                val name = group.name?.lowercase(Locale.US).orEmpty()
                if (name.contains("watermark") || (hintLower.length >= 4 && name.contains(hintLower))) {
                    ocProps.setGroupEnabled(group, false)
                }
            }
        }
    }

    private fun removeMatchingAnnotations(
        page: PDPage,
        predicate: (contents: String, subtype: String) -> Boolean
    ): Int {
        val annots = runCatching { page.annotations }.getOrNull() ?: return 0
        if (annots.isEmpty()) return 0
        val before = annots.size
        val kept = annots.filterNot { annot ->
            predicate(annot.contents.orEmpty(), annot.subtype.orEmpty())
        }
        val removed = before - kept.size
        if (removed > 0) {
            page.annotations = kept
        }
        return removed
    }

    private data class DrawnXObjectPlacement(
        val xObjectName: String,
        val leftNorm: Float,
        val topNorm: Float,
        val rightNorm: Float,
        val bottomNorm: Float,
        val isLowOpacity: Boolean
    )

    private fun extractXObjectDrawPlacements(page: PDPage): List<DrawnXObjectPlacement> {
        val parser = runCatching { PDFStreamParser(page).apply { parse() } }.getOrNull() ?: return emptyList()
        val tokens = parser.tokens ?: return emptyList()
        val box = page.cropBox ?: page.mediaBox
        val originX = box.lowerLeftX
        val originY = box.lowerLeftY
        val pW = box.width.coerceAtLeast(100f)
        val pH = box.height.coerceAtLeast(100f)

        val resources = page.resources
        val lowAlphaGsNames = mutableSetOf<String>()
        if (resources != null) {
            for (gsName in resources.extGStateNames) {
                val gs = runCatching { resources.getExtGState(gsName) }.getOrNull()
                val alpha = gs?.nonStrokingAlphaConstant ?: 1.0f
                if (alpha < 0.85f) lowAlphaGsNames.add(gsName.name)
            }
        }

        val out = mutableListOf<DrawnXObjectPlacement>()
        val operands = ArrayList<Any>(8)
        var currentCtm = Matrix()
        var isLowAlpha = false
        val stack = ArrayDeque<Pair<Matrix, Boolean>>()

        for (tok in tokens) {
            if (tok !is Operator) {
                operands.add(tok)
                continue
            }
            when (tok.name) {
                "q" -> stack.addLast(currentCtm.clone() to isLowAlpha)
                "Q" -> if (stack.isNotEmpty()) {
                    val prev = stack.removeLast()
                    currentCtm = prev.first
                    isLowAlpha = prev.second
                }
                "gs" -> {
                    val gsName = (operands.lastOrNull() as? COSName)?.name
                    if (gsName != null) isLowAlpha = gsName in lowAlphaGsNames
                }
                "cm" -> {
                    if (operands.size >= 6) {
                        val base = operands.size - 6
                        val a = (operands[base] as? COSNumber)?.floatValue() ?: 1f
                        val b = (operands[base + 1] as? COSNumber)?.floatValue() ?: 0f
                        val c = (operands[base + 2] as? COSNumber)?.floatValue() ?: 0f
                        val d = (operands[base + 3] as? COSNumber)?.floatValue() ?: 1f
                        val e = (operands[base + 4] as? COSNumber)?.floatValue() ?: 0f
                        val f = (operands[base + 5] as? COSNumber)?.floatValue() ?: 0f
                        val m = Matrix(a, b, c, d, e, f)
                        currentCtm = m.multiply(currentCtm)
                    }
                }
                "Do" -> {
                    val xName = (operands.lastOrNull() as? COSName)?.name
                    if (xName != null) {
                        // Transform unit square (0,0)-(1,1) through CTM
                        val corners = listOf(0f to 0f, 1f to 0f, 0f to 1f, 1f to 1f).map { (ux, uy) ->
                            val px = currentCtm.scaleX * ux + currentCtm.shearX * uy + currentCtm.translateX
                            val py = currentCtm.shearY * ux + currentCtm.scaleY * uy + currentCtm.translateY
                            px to py
                        }
                        val minX = corners.minOf { it.first }
                        val maxX = corners.maxOf { it.first }
                        val minY = corners.minOf { it.second }
                        val maxY = corners.maxOf { it.second }
                        val l = ((minX - originX) / pW).coerceIn(0f, 0.96f)
                        val r = ((maxX - originX) / pW).coerceIn(l + 0.03f, 1f)
                        val t = (1f - (maxY - originY) / pH).coerceIn(0f, 0.96f)
                        val b = (1f - (minY - originY) / pH).coerceIn(t + 0.03f, 1f)
                        out.add(DrawnXObjectPlacement(xName, l, t, r, b, isLowAlpha))
                    }
                }
            }
            operands.clear()
        }
        return out
    }

    private fun filterPageContentStream(
        doc: PDDocument,
        page: PDPage,
        targetXObjectName: String?,
        targetImageSignature: String?,
        shouldStripText: (text: String, isRotated: Boolean, isLowAlpha: Boolean) -> Boolean,
        shouldStripXObject: (xName: String, innerText: String) -> Boolean,
        shouldStripImageXObject: (xName: String, imageSig: String, isLowAlpha: Boolean) -> Boolean
    ): Int {
        val parser = runCatching { PDFStreamParser(page).apply { parse() } }.getOrNull() ?: return 0
        val tokens = parser.tokens ?: return 0
        if (tokens.isEmpty()) return 0

        val resources = page.resources
        val lowAlphaGsNames = mutableSetOf<String>()
        if (resources != null) {
            for (gsName in resources.extGStateNames) {
                val gs = runCatching { resources.getExtGState(gsName) }.getOrNull()
                val alpha = gs?.nonStrokingAlphaConstant ?: 1.0f
                if (alpha < 0.85f) lowAlphaGsNames.add(gsName.name)
            }
        }

        val formTextCache = mutableMapOf<String, String>()
        val outTokens = ArrayList<Any>(tokens.size)
        val operands = ArrayList<Any>(8)

        var removedCount = 0
        var isRotated = false
        var isLowAlpha = false
        val stateStack = ArrayDeque<Pair<Boolean, Boolean>>()

        for (tok in tokens) {
            if (tok !is Operator) {
                operands.add(tok)
                continue
            }

            val opName = tok.name
            var omitThisOp = false

            when (opName) {
                "q" -> stateStack.addLast(isRotated to isLowAlpha)
                "Q" -> {
                    if (stateStack.isNotEmpty()) {
                        val prev = stateStack.removeLast()
                        isRotated = prev.first
                        isLowAlpha = prev.second
                    }
                }
                "gs" -> {
                    val gsName = (operands.lastOrNull() as? COSName)?.name
                    if (gsName != null) {
                        isLowAlpha = gsName in lowAlphaGsNames
                    }
                }
                "cm", "Tm" -> {
                    if (operands.size >= 6) {
                        val base = operands.size - 6
                        val a = (operands[base] as? COSNumber)?.floatValue() ?: 1f
                        val b = (operands[base + 1] as? COSNumber)?.floatValue() ?: 0f
                        val c = (operands[base + 2] as? COSNumber)?.floatValue() ?: 0f
                        isRotated = abs(b) > 0.08f || abs(c) > 0.08f || (a < -0.5f)
                    }
                }
                "ET" -> {
                    // Reset text-only Tm rotation when leaving text object
                    if (stateStack.isNotEmpty()) {
                        isRotated = stateStack.last().first
                    } else {
                        isRotated = false
                    }
                }
                "Tj", "TJ", "'", "\"" -> {
                    val text = extractOperandString(operands)
                    if (text.isNotBlank() && shouldStripText(text, isRotated, isLowAlpha)) {
                        omitThisOp = true
                        removedCount++
                    }
                }
                "Do" -> {
                    val xName = (operands.lastOrNull() as? COSName)?.name
                    if (xName != null) {
                        val xObj = runCatching { resources?.getXObject(COSName.getPDFName(xName)) }.getOrNull()
                        if (xObj is PDFormXObject) {
                            val innerText = formTextCache.getOrPut(xName) { extractTextFromFormXObject(xObj) }
                            if (shouldStripXObject(xName, innerText)) {
                                omitThisOp = true
                                removedCount++
                            } else {
                                // Recursively strip watermark operators inside the Form XObject
                                val innerRemoved = filterFormXObject(doc, xObj, shouldStripText)
                                removedCount += innerRemoved
                            }
                        } else if (xObj is PDImageXObject) {
                            val sig = "${xObj.width}x${xObj.height}"
                            if ((targetXObjectName != null && xName == targetXObjectName) ||
                                (targetImageSignature != null && sig == targetImageSignature) ||
                                shouldStripImageXObject(xName, sig, isLowAlpha)
                            ) {
                                omitThisOp = true
                                removedCount++
                            }
                        } else if (targetXObjectName != null && xName == targetXObjectName) {
                            omitThisOp = true
                            removedCount++
                        }
                    }
                }
            }

            if (!omitThisOp) {
                outTokens.addAll(operands)
                outTokens.add(tok)
            }
            operands.clear()
        }

        if (removedCount > 0) {
            val newStream = PDStream(doc)
            newStream.createOutputStream(COSName.FLATE_DECODE).use { out ->
                ContentStreamWriter(out).writeTokens(outTokens)
            }
            page.setContents(newStream)
        }
        return removedCount
    }

    private fun filterFormXObject(
        doc: PDDocument,
        form: PDFormXObject,
        shouldStripText: (text: String, isRotated: Boolean, isLowAlpha: Boolean) -> Boolean
    ): Int {
        val parser = runCatching { PDFStreamParser(form).apply { parse() } }.getOrNull() ?: return 0
        val tokens = parser.tokens ?: return 0
        if (tokens.isEmpty()) return 0

        val outTokens = ArrayList<Any>(tokens.size)
        val operands = ArrayList<Any>(8)
        var removedCount = 0
        var isRotated = false

        for (tok in tokens) {
            if (tok !is Operator) {
                operands.add(tok)
                continue
            }
            var omit = false
            when (tok.name) {
                "cm", "Tm" -> {
                    if (operands.size >= 6) {
                        val base = operands.size - 6
                        val b = (operands[base + 1] as? COSNumber)?.floatValue() ?: 0f
                        val c = (operands[base + 2] as? COSNumber)?.floatValue() ?: 0f
                        isRotated = abs(b) > 0.08f || abs(c) > 0.08f
                    }
                }
                "Tj", "TJ", "'", "\"" -> {
                    val text = extractOperandString(operands)
                    if (text.isNotBlank() && shouldStripText(text, isRotated, true)) {
                        omit = true
                        removedCount++
                    }
                }
            }
            if (!omit) {
                outTokens.addAll(operands)
                outTokens.add(tok)
            }
            operands.clear()
        }

        if (removedCount > 0) {
            form.cosObject.createOutputStream(COSName.FLATE_DECODE).use { out ->
                ContentStreamWriter(out).writeTokens(outTokens)
            }
        }
        return removedCount
    }

    private fun extractTextFromFormXObject(form: PDFormXObject): String {
        val parser = runCatching { PDFStreamParser(form).apply { parse() } }.getOrNull() ?: return ""
        val tokens = parser.tokens ?: return ""
        val sb = StringBuilder()
        val operands = ArrayList<Any>(4)
        for (tok in tokens) {
            if (tok !is Operator) {
                operands.add(tok)
            } else {
                if (tok.name == "Tj" || tok.name == "TJ" || tok.name == "'" || tok.name == "\"") {
                    val s = extractOperandString(operands)
                    if (s.isNotBlank()) {
                        if (sb.isNotEmpty()) sb.append(' ')
                        sb.append(s)
                    }
                }
                operands.clear()
            }
        }
        return sb.toString()
    }

    private fun extractOperandString(operands: List<Any>): String {
        val sb = StringBuilder()
        for (op in operands) {
            when (op) {
                is COSString -> sb.append(decodeCosString(op))
                is COSArray -> {
                    for (i in 0 until op.size()) {
                        val el: COSBase? = op.getObject(i)
                        if (el is COSString) sb.append(decodeCosString(el))
                    }
                }
            }
        }
        return sb.toString()
    }

    private fun decodeCosString(cosStr: COSString): String {
        val raw = cosStr.string.orEmpty()
        if (raw.any { it in ' '..'~' }) return raw
        val bytes = cosStr.bytes ?: return raw
        return String(bytes, Charsets.ISO_8859_1)
    }

    private fun maskWatermarkRectsOnPage(
        doc: PDDocument,
        page: PDPage,
        runs: List<DetectedWatermarkElement>,
        pageBitmap: Bitmap? = null
    ) {
        val box = page.cropBox ?: page.mediaBox
        val originX = box.lowerLeftX
        val originY = box.lowerLeftY
        val pW = box.width
        val pH = box.height

        PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
            cs.saveGraphicsState()
            for (run in runs) {
                val (r, g, b) = sampleBackgroundRgb(pageBitmap, run)
                cs.setNonStrokingColor(r, g, b)
                val x = originX + run.leftNorm * pW - 2f
                val w = run.widthNorm * pW + 4f
                val h = run.heightNorm * pH + 3f
                val y = originY + (1f - run.bottomNorm) * pH - 1.5f
                cs.addRect(x, y, w, h)
                cs.fill()
            }
            cs.restoreGraphicsState()
        }
    }

    private fun sampleBackgroundRgb(
        bmp: Bitmap?,
        run: DetectedWatermarkElement
    ): Triple<Int, Int, Int> {
        if (bmp == null || bmp.isRecycled || bmp.width < 8 || bmp.height < 8) {
            return Triple(255, 255, 255)
        }
        val bw = bmp.width
        val bh = bmp.height
        val l = (run.leftNorm * bw).toInt().coerceIn(2, bw - 3)
        val r = (run.rightNorm * bw).toInt().coerceIn(l, bw - 3)
        val t = (run.topNorm * bh).toInt().coerceIn(2, bh - 3)
        val b = (run.bottomNorm * bh).toInt().coerceIn(t, bh - 3)
        val mx = (l + r) / 2
        val my = (t + b) / 2

        val pts = listOf(
            mx to (t - 2).coerceAtLeast(0),
            mx to (b + 2).coerceAtMost(bh - 1),
            (l - 2).coerceAtLeast(0) to my,
            (r + 2).coerceAtMost(bw - 1) to my
        )
        // Pick the brightest perimeter pixel (avoids text strokes)
        var bestR = 255
        var bestG = 255
        var bestB = 255
        var bestLum = -1
        for ((px, py) in pts) {
            val c = bmp.getPixel(px, py)
            val cr = Color.red(c)
            val cg = Color.green(c)
            val cb = Color.blue(c)
            val lum = cr + cg + cb
            if (lum > bestLum) {
                bestLum = lum
                bestR = cr
                bestG = cg
                bestB = cb
            }
        }
        // Snap near-white to crisp pure white
        return if (bestR >= 242 && bestG >= 242 && bestB >= 242) {
            Triple(255, 255, 255)
        } else {
            Triple(bestR, bestG, bestB)
        }
    }

    private fun normalizeWatermarkKey(raw: String): String {
        return raw.trim()
            .replace(Regex("\\s+"), " ")
            .uppercase(Locale.US)
    }

    /**
     * OCR / font-variant skeleton (maps B↔8, S↔5, O↔0, I↔1, Z↔2) so repeated diagonal
     * application ID watermarks match even across slight glyph variations.
     */
    private fun watermarkSkeleton(raw: String): String {
        val cleaned = raw.uppercase(Locale.US).replace(Regex("[^A-Z0-9]"), "")
        return cleaned.map { ch ->
            when (ch) {
                'B' -> '8'
                'S' -> '5'
                'O', 'Q', 'D' -> '0'
                'I', 'L' -> '1'
                'Z' -> '2'
                else -> ch
            }
        }.joinToString("")
    }

    private fun matchesWatermarkPattern(
        candidateText: String,
        targetKey: String,
        targetSkeleton: String
    ): Boolean {
        val candKey = normalizeWatermarkKey(candidateText)
        if (candKey.isEmpty() || targetKey.isEmpty()) return false
        if (candKey == targetKey) return true
        if (targetKey.length >= 4 && (candKey.contains(targetKey) || targetKey.contains(candKey))) return true
        val candSkel = watermarkSkeleton(candidateText)
        if (targetSkeleton.length >= 5 && candSkel == targetSkeleton) return true
        return false
    }
}
