package com.example.scanner

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

enum class IdCardPreset(val label: String, val filePrefix: String) {
    AADHAAR("Aadhaar Card", "Aadhaar_Card"),
    PAN("PAN Card", "PAN_Card"),
    VOTER_ID("Voter ID", "Voter_ID"),
    DRIVING_LICENSE("Driving License", "Driving_License"),
    GENERAL_ID("Other ID", "ID_Card")
}

data class QualityMetricItem(
    val label: String,
    val score: Int,
    val passed: Boolean,
    val detail: String
)

data class QualityFixSuggestion(
    val id: String,
    val title: String,
    val actionLabel: String
)

data class DocumentQualityReport(
    val overallScore: Int,
    val estimatedKb: Int,
    val targetMaxKb: Int?,
    val metrics: List<QualityMetricItem>,
    val suggestions: List<QualityFixSuggestion>
)

object SmartDocumentQualityAnalyzer {

    /**
     * Real offline bitmap analysis covering sharpness (Laplacian variance), text readability,
     * edge cut-off detection, background cleanliness/shadows, signature ink clarity, and target KB size.
     */
    suspend fun analyzeBitmap(
        bitmap: Bitmap,
        targetMaxKb: Int? = null
    ): DocumentQualityReport = withContext(Dispatchers.Default) {
        val sampleMax = 480
        val scale = min(1f, sampleMax.toFloat() / max(bitmap.width, bitmap.height).coerceAtLeast(1))
        val w = (bitmap.width * scale).roundToInt().coerceAtLeast(32)
        val h = (bitmap.height * scale).roundToInt().coerceAtLeast(32)
        val small = if (scale < 0.99f) Bitmap.createScaledBitmap(bitmap, w, h, true) else bitmap

        val pixels = IntArray(w * h)
        small.getPixels(pixels, 0, w, 0, 0, w, h)
        if (small !== bitmap) small.recycle()

        val gray = IntArray(w * h)
        val hist = IntArray(256)
        for (i in pixels.indices) {
            val c = pixels[i]
            val g = (AndroidColor.red(c) * 299 + AndroidColor.green(c) * 587 + AndroidColor.blue(c) * 114) / 1000
            gray[i] = g
            hist[g]++
        }

        // 1. Sharpness / Blurriness (Laplacian variance)
        var lapSum = 0.0
        var lapSqSum = 0.0
        var lapCount = 0
        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val idx = row + x
                val lap = (-4 * gray[idx] + gray[idx - 1] + gray[idx + 1] + gray[idx - w] + gray[idx + w]).toDouble()
                lapSum += lap
                lapSqSum += lap * lap
                lapCount++
            }
        }
        val lapMean = if (lapCount > 0) lapSum / lapCount else 0.0
        val lapVar = if (lapCount > 0) (lapSqSum / lapCount) - (lapMean * lapMean) else 0.0
        val sharpnessScore = when {
            lapVar >= 380.0 -> 96
            lapVar >= 220.0 -> 88
            lapVar >= 120.0 -> 76
            lapVar >= 55.0 -> 62
            else -> 42
        }

        // 2. Text Readability (contrast range between 5th and 95th percentile + ink presence)
        val total = w * h
        var acc = 0
        var p5 = 0
        var p95 = 255
        for (v in 0..255) {
            acc += hist[v]
            if (p5 == 0 && acc >= total * 0.05) p5 = v
            if (acc >= total * 0.95) {
                p95 = v
                break
            }
        }
        val contrastSpan = (p95 - p5).coerceIn(0, 255)
        val darkInkRatio = (0..115).sumOf { hist[it] }.toFloat() / total.coerceAtLeast(1)
        val readabilityScore = when {
            contrastSpan >= 145 && darkInkRatio in 0.015f..0.48f -> 95
            contrastSpan >= 110 && darkInkRatio >= 0.008f -> 84
            contrastSpan >= 75 -> 70
            else -> 52
        }

        // 3. Cut-Off Document Edges (check if dark text/strokes touch outer 2% border band)
        val borderBand = max(3, min(w, h) / 45)
        var borderInkPixels = 0
        var borderTotalPixels = 0
        for (y in 0 until h) {
            for (x in 0 until w) {
                val onBorder = x < borderBand || x >= w - borderBand || y < borderBand || y >= h - borderBand
                if (onBorder) {
                    borderTotalPixels++
                    if (gray[y * w + x] < 95) borderInkPixels++
                }
            }
        }
        val borderInkRatio = borderInkPixels.toFloat() / borderTotalPixels.coerceAtLeast(1)
        val edgeScore = when {
            borderInkRatio < 0.025f -> 96
            borderInkRatio < 0.06f -> 85
            borderInkRatio < 0.12f -> 70
            else -> 50
        }

        // 4. Background Cleanliness (paper brightness + shadow evenness across 4 quadrants)
        val qMeans = DoubleArray(4)
        val qCounts = IntArray(4)
        var brightPixels = 0
        for (y in 0 until h) {
            val qy = if (y < h / 2) 0 else 1
            for (x in 0 until w) {
                val g = gray[y * w + x]
                if (g >= 185) brightPixels++
                if (g >= 140) {
                    val qIdx = qy * 2 + (if (x < w / 2) 0 else 1)
                    qMeans[qIdx] += g
                    qCounts[qIdx]++
                }
            }
        }
        val quadAvg = (0..3).map { if (qCounts[it] > 0) qMeans[it] / qCounts[it] else 180.0 }
        val shadowSpread = (quadAvg.maxOrNull() ?: 200.0) - (quadAvg.minOrNull() ?: 200.0)
        val brightRatio = brightPixels.toFloat() / total.coerceAtLeast(1)
        val bgScore = when {
            brightRatio >= 0.65f && shadowSpread < 16.0 -> 95
            brightRatio >= 0.48f && shadowSpread < 28.0 -> 82
            brightRatio >= 0.30f && shadowSpread < 42.0 -> 68
            else -> 52
        }

        // 5. Signature / Fine-Ink Clarity (local gradient strength on dark stroke pixels)
        var strokeGradSum = 0.0
        var strokeCount = 0
        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val idx = row + x
                if (gray[idx] < 130) {
                    val gx = abs(gray[idx + 1] - gray[idx - 1])
                    val gy = abs(gray[idx + w] - gray[idx - w])
                    strokeGradSum += sqrt((gx * gx + gy * gy).toDouble())
                    strokeCount++
                }
            }
        }
        val avgStrokeGrad = if (strokeCount > 0) strokeGradSum / strokeCount else 35.0
        val signatureScore = when {
            avgStrokeGrad >= 42.0 -> 94
            avgStrokeGrad >= 28.0 -> 84
            avgStrokeGrad >= 18.0 -> 72
            else -> 58
        }

        // 6. Estimated File Size (KB) vs Target KB Limit
        val baos = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 85, baos)
        val estimatedKb = (baos.size() / 1024).coerceAtLeast(1)
        val sizePassed = targetMaxKb == null || estimatedKb <= targetMaxKb
        val sizeScore = if (sizePassed) 100 else (100 - ((estimatedKb - targetMaxKb!!) * 50 / targetMaxKb).coerceIn(15, 65))

        val weighted = if (targetMaxKb != null) {
            (sharpnessScore * 0.24 + readabilityScore * 0.22 + edgeScore * 0.16 +
                bgScore * 0.16 + signatureScore * 0.10 + sizeScore * 0.12).roundToInt()
        } else {
            (sharpnessScore * 0.28 + readabilityScore * 0.25 + edgeScore * 0.18 +
                bgScore * 0.18 + signatureScore * 0.11).roundToInt()
        }.coerceIn(0, 100)

        val metrics = mutableListOf(
            QualityMetricItem(
                label = "Focus & Sharpness",
                score = sharpnessScore,
                passed = sharpnessScore >= 75,
                detail = if (sharpnessScore >= 85) "Crisp focus, no motion blur" else if (sharpnessScore >= 70) "Readable, minor softness" else "Blurry capture detected"
            ),
            QualityMetricItem(
                label = "Text Readability",
                score = readabilityScore,
                passed = readabilityScore >= 75,
                detail = if (readabilityScore >= 85) "Strong ink-to-paper contrast" else "Low contrast; enhance text clarity"
            ),
            QualityMetricItem(
                label = "Edge & Margin Check",
                score = edgeScore,
                passed = edgeScore >= 75,
                detail = if (edgeScore >= 85) "All document margins intact" else "Content detected close to edge"
            ),
            QualityMetricItem(
                label = "Background Cleanliness",
                score = bgScore,
                passed = bgScore >= 75,
                detail = if (bgScore >= 85) "Even lighting, clean paper" else "Uneven shadow or stains detected"
            ),
            QualityMetricItem(
                label = "Signature & Fine Ink",
                score = signatureScore,
                passed = signatureScore >= 75,
                detail = if (signatureScore >= 80) "Fine strokes & signatures sharp" else "Faint strokes; boost contrast"
            )
        )
        if (targetMaxKb != null) {
            metrics.add(
                QualityMetricItem(
                    label = "Target File Size (≤ ${targetMaxKb} KB)",
                    score = sizeScore,
                    passed = sizePassed,
                    detail = if (sizePassed) "Estimated ${estimatedKb} KB — within limit" else "Estimated ${estimatedKb} KB exceeds ${targetMaxKb} KB limit"
                )
            )
        }

        val suggestions = mutableListOf<QualityFixSuggestion>()
        if (bgScore < 80 || readabilityScore < 80) {
            suggestions.add(
                QualityFixSuggestion(
                    id = "smart_clean",
                    title = "Remove uneven shadows, paper stains & boost ink contrast",
                    actionLabel = "Run Smart Cleaner"
                )
            )
        }
        if (edgeScore < 80) {
            suggestions.add(
                QualityFixSuggestion(
                    id = "recrop",
                    title = "Adjust crop corners so document borders are not cut off",
                    actionLabel = "Adjust Crop"
                )
            )
        }
        if (sharpnessScore < 70) {
            suggestions.add(
                QualityFixSuggestion(
                    id = "retake",
                    title = "Hold steady in good light and retake for sharper text",
                    actionLabel = "Retake Page"
                )
            )
        }
        if (targetMaxKb != null && !sizePassed) {
            suggestions.add(
                QualityFixSuggestion(
                    id = "compress_kb",
                    title = "Auto-optimize export quality to fit under $targetMaxKb KB",
                    actionLabel = "Fit ≤ ${targetMaxKb}KB"
                )
            )
        }

        DocumentQualityReport(
            overallScore = weighted,
            estimatedKb = estimatedKb,
            targetMaxKb = targetMaxKb,
            metrics = metrics,
            suggestions = suggestions
        )
    }

    /**
     * Multi-stage Smart Document Cleaner: removes uneven shadows, paper stains, yellow tint,
     * and isolated speckle marks while preserving dark text and signatures cleanly.
     */
    fun applySmartDocumentClean(source: Bitmap): Bitmap {
        val w = source.width
        val h = source.height
        // 1. Estimate smooth local paper illumination field
        val smallW = max(14, w / 22)
        val smallH = max(14, h / 22)
        val bgSmall = Bitmap.createScaledBitmap(source, smallW, smallH, true)
        val bgFull = Bitmap.createScaledBitmap(bgSmall, w, h, true)
        bgSmall.recycle()

        val srcPx = IntArray(w * h)
        val bgPx = IntArray(w * h)
        source.getPixels(srcPx, 0, w, 0, 0, w, h)
        bgFull.getPixels(bgPx, 0, w, 0, 0, w, h)
        bgFull.recycle()

        val cleaned = IntArray(w * h)
        for (i in srcPx.indices) {
            val s = srcPx[i]
            val b = bgPx[i]
            val sr = AndroidColor.red(s)
            val sg = AndroidColor.green(s)
            val sb = AndroidColor.blue(s)

            // Normalize against local illumination to remove shadows & stains
            val nr = ((sr * 255f) / max(42, AndroidColor.red(b))).roundToInt().coerceIn(0, 255)
            val ng = ((sg * 255f) / max(42, AndroidColor.green(b))).roundToInt().coerceIn(0, 255)
            val nb = ((sb * 255f) / max(42, AndroidColor.blue(b))).roundToInt().coerceIn(0, 255)

            val lum = (nr * 299 + ng * 587 + nb * 114) / 1000
            val maxCh = max(nr, max(ng, nb))
            val minCh = min(nr, min(ng, nb))
            val chroma = maxCh - minCh

            // Push light paper & faint stain tones to crisp pure white while deepening ink & color stamps
            if (lum >= 208 && chroma < 38) {
                cleaned[i] = AndroidColor.WHITE
            } else if (lum >= 192 && chroma < 22) {
                cleaned[i] = AndroidColor.WHITE
            } else {
                val boost = 1.22f
                val fr = (255 - ((255 - nr) * boost)).roundToInt().coerceIn(0, 255)
                val fg = (255 - ((255 - ng) * boost)).roundToInt().coerceIn(0, 255)
                val fb = (255 - ((255 - nb) * boost)).roundToInt().coerceIn(0, 255)
                cleaned[i] = AndroidColor.rgb(fr, fg, fb)
            }
        }

        // 2. Despeckle isolated 1-pixel stray dots on pure white background
        val out = cleaned.copyOf()
        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val idx = row + x
                if (cleaned[idx] != AndroidColor.WHITE) {
                    var whiteNeighbors = 0
                    if (cleaned[idx - 1] == AndroidColor.WHITE) whiteNeighbors++
                    if (cleaned[idx + 1] == AndroidColor.WHITE) whiteNeighbors++
                    if (cleaned[idx - w] == AndroidColor.WHITE) whiteNeighbors++
                    if (cleaned[idx + w] == AndroidColor.WHITE) whiteNeighbors++
                    if (cleaned[idx - w - 1] == AndroidColor.WHITE) whiteNeighbors++
                    if (cleaned[idx - w + 1] == AndroidColor.WHITE) whiteNeighbors++
                    if (cleaned[idx + w - 1] == AndroidColor.WHITE) whiteNeighbors++
                    if (cleaned[idx + w + 1] == AndroidColor.WHITE) whiteNeighbors++
                    if (whiteNeighbors >= 7) {
                        out[idx] = AndroidColor.WHITE
                    }
                }
            }
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SmartDocumentQualitySheet(
    report: DocumentQualityReport?,
    isAnalyzing: Boolean,
    selectedTargetKb: Int?,
    onSelectTargetKb: (Int?) -> Unit,
    onRunSmartClean: () -> Unit,
    onAdjustCrop: () -> Unit,
    onRetakePage: () -> Unit,
    onSaveCompressed: (ExportQuality) -> Unit,
    onDismiss: () -> Unit
) {
    val kbPresets = listOf<Int?>(null, 50, 100, 200, 500)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = StudioDarkBar,
        contentColor = StudioTextPrimary,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (report != null) "Document Quality: ${report.overallScore}/100" else "Analyzing Document Quality…",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = StudioTextPrimary,
                        modifier = Modifier.testTag("quality_score_title")
                    )
                    Text(
                        text = if (report != null) {
                            "Estimated page size: ~${report.estimatedKb} KB"
                        } else {
                            "Checking blur, readability, margins, shadows & ink"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = StudioTextMuted
                    )
                }
                if (report != null) {
                    val badgeColor = when {
                        report.overallScore >= 85 -> Color(0xFF10B981)
                        report.overallScore >= 68 -> Color(0xFFF59E0B)
                        else -> Color(0xFFEF4444)
                    }
                    Surface(
                        shape = CircleShape,
                        color = badgeColor.copy(alpha = 0.2f),
                        border = BorderStroke(1.5.dp, badgeColor)
                    ) {
                        Text(
                            text = "${report.overallScore}",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = badgeColor,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            // Target KB size limit selector
            Text(
                text = "Target KB Size Limit (Optional)",
                style = MaterialTheme.typography.labelMedium,
                color = StudioTextMuted
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(kbPresets) { limit ->
                    FilterChip(
                        selected = selectedTargetKb == limit,
                        onClick = { onSelectTargetKb(limit) },
                        label = { Text(if (limit == null) "No Limit" else "≤ $limit KB") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = StudioAccentPurple,
                            selectedLabelColor = StudioTextPrimary,
                            labelColor = StudioTextMuted
                        )
                    )
                }
            }

            if (isAnalyzing || report == null) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(999.dp)),
                    color = StudioLightPurple,
                    trackColor = StudioDarkSurface
                )
            } else {
                // Detailed quality breakdown cards
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = StudioDarkSurface,
                    border = BorderStroke(1.dp, StudioDarkBorder)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        report.metrics.forEach { metric ->
                            val statusColor = if (metric.passed) Color(0xFF10B981) else Color(0xFFF59E0B)
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (metric.passed) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                                            contentDescription = null,
                                            tint = statusColor,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = metric.label,
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = StudioTextPrimary
                                        )
                                    }
                                    Text(
                                        text = "${metric.score}/100",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = statusColor
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { metric.score / 100f },
                                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(999.dp)),
                                    color = statusColor,
                                    trackColor = StudioDarkBorder
                                )
                                Text(
                                    text = metric.detail,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = StudioTextMuted
                                )
                            }
                        }
                    }
                }

                // Actionable Fix Suggestions
                if (report.suggestions.isNotEmpty()) {
                    Text(
                        text = "Suggested Improvements",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = StudioLightPurple
                    )
                    report.suggestions.forEach { fix ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = StudioAccentPurple.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, StudioAccentPurple.copy(alpha = 0.4f))
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = fix.title,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StudioTextPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedButton(
                                    onClick = {
                                        when (fix.id) {
                                            "smart_clean" -> {
                                                onRunSmartClean()
                                            }
                                            "recrop" -> {
                                                onDismiss()
                                                onAdjustCrop()
                                            }
                                            "retake" -> {
                                                onDismiss()
                                                onRetakePage()
                                            }
                                            "compress_kb" -> {
                                                onDismiss()
                                                onSaveCompressed(ExportQuality.COMPRESSED)
                                            }
                                        }
                                    },
                                    border = BorderStroke(1.dp, StudioLightPurple),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(fix.actionLabel, color = StudioTextPrimary, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }

                // Primary Save Actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onRunSmartClean,
                        border = BorderStroke(1.dp, StudioLightPurple),
                        modifier = Modifier.weight(1f).testTag("quality_run_cleaner_btn")
                    ) {
                        Icon(Icons.Filled.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp), tint = StudioLightPurple)
                        Spacer(Modifier.width(6.dp))
                        Text("Smart Clean", color = StudioTextPrimary)
                    }
                    Button(
                        onClick = {
                            onDismiss()
                            val chosenQuality = if (report.targetMaxKb != null && report.estimatedKb > report.targetMaxKb) {
                                ExportQuality.COMPRESSED
                            } else {
                                ExportQuality.HIGH
                            }
                            onSaveCompressed(chosenQuality)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = StudioAccentPurple),
                        modifier = Modifier.weight(1.1f).testTag("quality_save_now_btn")
                    ) {
                        Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save PDF")
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
