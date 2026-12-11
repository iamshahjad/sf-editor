package com.example.pdftools

import java.io.File
import java.util.UUID
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.sqrt

enum class WatermarkStudioMode(val label: String) {
    ADD("Add Watermark"),
    REMOVE("Remove Watermark")
}

enum class WatermarkContentType(val label: String) {
    TEXT("Text"),
    IMAGE("Image / Logo")
}

enum class WatermarkPositionPreset(val label: String) {
    TAP_CUSTOM("Tap Position (Custom)"),
    CENTER("Center"),
    DIAGONAL_ACROSS("Diagonal Across Page"),
    TOP_LEFT("Top Left"),
    TOP_RIGHT("Top Right"),
    BOTTOM_LEFT("Bottom Left"),
    BOTTOM_RIGHT("Bottom Right")
}

enum class WatermarkPatternMode(val label: String) {
    SINGLE("Single (1)"),
    GRID_CUSTOM("Multiple / Grid"),
    FULL_TILED("Full Page Tiled")
}

enum class WatermarkPageScope(val label: String) {
    ALL_PAGES("All Pages"),
    CURRENT_PAGE("Current Page Only"),
    CUSTOM_PAGES("Custom Pages")
}

enum class WatermarkRemoveScope(val label: String) {
    ALL_PAGES("All Pages"),
    CURRENT_PAGE("Current Page Only")
}

data class WatermarkAddConfig(
    val contentType: WatermarkContentType = WatermarkContentType.TEXT,
    val text: String = "CONFIDENTIAL",
    val fontSizePt: Float = 38f,
    val colorArgb: Int = 0xFF6D28D9.toInt(),
    val opacity: Float = 0.28f,
    val angleDeg: Float = -45f,
    val imagePath: String? = null,
    val imageSizeNorm: Float = 0.28f,
    val positionPreset: WatermarkPositionPreset = WatermarkPositionPreset.CENTER,
    val tapXNorm: Float = 0.50f,
    val tapYNorm: Float = 0.50f,
    val patternMode: WatermarkPatternMode = WatermarkPatternMode.SINGLE,
    val customCount: Int = 4,
    val tileSpacingNorm: Float = 0.28f,
    val pageScope: WatermarkPageScope = WatermarkPageScope.ALL_PAGES,
    val customPagesSpec: String = "1"
)

data class WatermarkPlacementPoint(
    val xNorm: Float,
    val yNorm: Float,
    val angleDeg: Float
)

enum class DetectedWatermarkKind {
    TEXT_STAMP,
    XOBJECT_OVERLAY,
    IMAGE_OVERLAY,
    ANNOTATION_STAMP
}

data class DetectedWatermarkElement(
    val id: String = UUID.randomUUID().toString(),
    val pageIndex: Int,
    val kind: DetectedWatermarkKind,
    val text: String,
    val normalizedPatternKey: String,
    val leftNorm: Float,
    val topNorm: Float,
    val rightNorm: Float,
    val bottomNorm: Float,
    val rotationDeg: Float = 0f,
    val fontSizePt: Float = 12f,
    val isLowOpacity: Boolean = false,
    val xObjectName: String? = null,
    val imageSignature: String? = null,
    val occurrenceCountInDoc: Int = 1,
    val isLikelyWatermark: Boolean = false
) {
    val widthNorm: Float get() = (rightNorm - leftNorm).coerceAtLeast(0.02f)
    val heightNorm: Float get() = (bottomNorm - topNorm).coerceAtLeast(0.015f)
}

data class WatermarkRemovalResult(
    val workingFile: File,
    val removedCount: Int,
    val affectedPages: Int,
    val matchedLabel: String
)

/**
 * Shared placement layout calculator used by BOTH the live preview canvas
 * and Apache PDFBox export so preview and exported PDF match 1-to-1.
 */
fun computeWatermarkPlacements(config: WatermarkAddConfig): List<WatermarkPlacementPoint> {
    val effectiveAngle = if (config.positionPreset == WatermarkPositionPreset.DIAGONAL_ACROSS &&
        config.patternMode == WatermarkPatternMode.SINGLE
    ) {
        if (config.angleDeg == 0f) -45f else config.angleDeg
    } else {
        config.angleDeg
    }

    return when (config.patternMode) {
        WatermarkPatternMode.SINGLE -> {
            val (x, y) = when (config.positionPreset) {
                WatermarkPositionPreset.TAP_CUSTOM -> config.tapXNorm.coerceIn(0.06f, 0.94f) to config.tapYNorm.coerceIn(0.06f, 0.94f)
                WatermarkPositionPreset.CENTER, WatermarkPositionPreset.DIAGONAL_ACROSS -> 0.50f to 0.50f
                WatermarkPositionPreset.TOP_LEFT -> 0.24f to 0.14f
                WatermarkPositionPreset.TOP_RIGHT -> 0.76f to 0.14f
                WatermarkPositionPreset.BOTTOM_LEFT -> 0.24f to 0.88f
                WatermarkPositionPreset.BOTTOM_RIGHT -> 0.76f to 0.88f
            }
            listOf(WatermarkPlacementPoint(x, y, effectiveAngle))
        }

        WatermarkPatternMode.GRID_CUSTOM -> {
            val total = config.customCount.coerceIn(1, 25)
            if (total == 1) {
                return listOf(WatermarkPlacementPoint(config.tapXNorm, config.tapYNorm, effectiveAngle))
            }
            val cols = when {
                total <= 2 -> 1
                total <= 3 -> 1
                total <= 4 -> 2
                total <= 6 -> 2
                total <= 9 -> 3
                total <= 12 -> 3
                else -> ceil(sqrt(total.toDouble())).toInt().coerceIn(2, 5)
            }
            val rows = ceil(total.toDouble() / cols).toInt().coerceAtLeast(1)
            val points = ArrayList<WatermarkPlacementPoint>(total)
            var placed = 0
            for (r in 0 until rows) {
                val itemsInRow = minOf(cols, total - placed)
                val yNorm = (r + 0.5f) / rows.toFloat()
                for (c in 0 until itemsInRow) {
                    val xNorm = (c + 0.5f) / itemsInRow.toFloat()
                    points.add(WatermarkPlacementPoint(xNorm.coerceIn(0.10f, 0.90f), yNorm.coerceIn(0.08f, 0.92f), effectiveAngle))
                    placed++
                }
            }
            points
        }

        WatermarkPatternMode.FULL_TILED -> {
            val step = config.tileSpacingNorm.coerceIn(0.16f, 0.48f)
            val points = mutableListOf<WatermarkPlacementPoint>()
            var rowIdx = 0
            var y = step * 0.45f
            while (y <= 0.96f) {
                val stagger = if (rowIdx % 2 == 1) step * 0.5f else 0f
                var x = step * 0.45f + stagger
                while (x <= 0.96f) {
                    points.add(WatermarkPlacementPoint(x.coerceIn(0.06f, 0.94f), y.coerceIn(0.06f, 0.94f), effectiveAngle))
                    x += step
                }
                y += step
                rowIdx++
            }
            if (points.isEmpty()) {
                points.add(WatermarkPlacementPoint(0.5f, 0.5f, effectiveAngle))
            }
            points
        }
    }
}

/**
 * Resolves 0-based target page indices for Add Watermark based on [WatermarkPageScope].
 */
fun resolveWatermarkTargetPages(
    scope: WatermarkPageScope,
    currentPageIndex: Int,
    totalPages: Int,
    customSpec: String
): Set<Int> {
    if (totalPages <= 0) return emptySet()
    return when (scope) {
        WatermarkPageScope.ALL_PAGES -> (0 until totalPages).toSet()
        WatermarkPageScope.CURRENT_PAGE -> setOf(currentPageIndex.coerceIn(0, totalPages - 1))
        WatermarkPageScope.CUSTOM_PAGES -> {
            val parsed = PdfToolkitEngine.parsePageSpec(customSpec, totalPages)
                .map { (it - 1).coerceIn(0, totalPages - 1) }
                .toSet()
            if (parsed.isEmpty()) setOf(currentPageIndex.coerceIn(0, totalPages - 1)) else parsed
        }
    }
}
