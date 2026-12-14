package com.example.student

import android.graphics.Bitmap
import android.graphics.Color
import com.example.pdftools.PdfPhase2Engine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

data class OmrGridConfig(
    val questionCount: Int = 20,
    val optionsCount: Int = 4, // 4 = A-D, 5 = A-E
    val columnsCount: Int = 1, // 1..4 vertical columns on the OMR sheet
    val leftNorm: Float = 0.18f,
    val topNorm: Float = 0.18f,
    val rightNorm: Float = 0.90f,
    val bottomNorm: Float = 0.88f
)

data class OmrDetectedQuestion(
    val questionNumber: Int,
    val detectedOption: String?, // "A", "B", "C", "D", "E", or null if unattempted
    val fillRatios: List<Float>
)

enum class OmrQuestionVerdict { CORRECT, WRONG, UNATTEMPTED }

data class OmrQuestionEvaluation(
    val questionNumber: Int,
    val markedOption: String?,
    val correctOption: String,
    val verdict: OmrQuestionVerdict,
    val marksDelta: Double
)

data class OmrScorecardResult(
    val totalQuestions: Int,
    val correctCount: Int,
    val wrongCount: Int,
    val unattemptedCount: Int,
    val totalScore: Double,
    val maxScore: Double,
    val accuracyPercent: Double,
    val positiveMarks: Double,
    val negativeMarks: Double,
    val details: List<OmrQuestionEvaluation>
)

object OmrSheetCheckerEngine {

    private val optionLetters = listOf("A", "B", "C", "D", "E")

    /**
     * Analyzes bubble fill darkness inside the user-aligned OMR ROI grid on [bitmap].
     * Uses adaptive local luminance thresholding inside each bubble cell so shadowed photos
     * still distinguish filled ink bubbles from blank circles reliably.
     */
    suspend fun detectMarkedBubbles(
        bitmap: Bitmap,
        config: OmrGridConfig
    ): List<OmrDetectedQuestion> = withContext(Dispatchers.Default) {
        val w = bitmap.width
        val h = bitmap.height
        val safeCols = config.columnsCount.coerceIn(1, 4)
        val safeOpts = config.optionsCount.coerceIn(4, 5)
        val totalQ = config.questionCount.coerceIn(1, 200)
        val rowsPerCol = ceil(totalQ.toDouble() / safeCols).toInt().coerceAtLeast(1)

        val roiLeft = (config.leftNorm.coerceIn(0f, 0.9f) * w)
        val roiTop = (config.topNorm.coerceIn(0f, 0.9f) * h)
        val roiRight = (config.rightNorm.coerceIn(config.leftNorm + 0.08f, 1f) * w)
        val roiBottom = (config.bottomNorm.coerceIn(config.topNorm + 0.08f, 1f) * h)

        val colWidth = (roiRight - roiLeft) / safeCols
        val rowHeight = (roiBottom - roiTop) / rowsPerCol

        // Compute adaptive darkness threshold from the ROI's own brightness distribution
        val sampleLumas = ArrayList<Int>(400)
        val stepX = max(1, ((roiRight - roiLeft) / 20f).toInt())
        val stepY = max(1, ((roiBottom - roiTop) / 20f).toInt())
        var sy = roiTop.toInt()
        while (sy < roiBottom.toInt().coerceAtMost(h)) {
            var sx = roiLeft.toInt()
            while (sx < roiRight.toInt().coerceAtMost(w)) {
                val px = bitmap.getPixel(sx, sy)
                val luma = (Color.red(px) * 299 + Color.green(px) * 587 + Color.blue(px) * 114) / 1000
                sampleLumas.add(luma)
                sx += stepX
            }
            sy += stepY
        }
        sampleLumas.sort()
        val paperLuma = if (sampleLumas.isNotEmpty()) sampleLumas[(sampleLumas.size * 0.78).toInt().coerceIn(0, sampleLumas.lastIndex)] else 220
        val darkThreshold = (paperLuma * 0.68).toInt().coerceIn(65, 165)

        val results = ArrayList<OmrDetectedQuestion>(totalQ)
        for (qIndex in 0 until totalQ) {
            val col = qIndex / rowsPerCol
            val row = qIndex % rowsPerCol
            val colStartX = roiLeft + col * colWidth
            // Reserve left 16% of each column for the printed question number label
            val bubblesStartX = colStartX + colWidth * 0.16f
            val bubblesSpanW = colWidth * 0.80f
            val cellW = bubblesSpanW / safeOpts
            val rowTopY = roiTop + row * rowHeight

            val ratios = ArrayList<Float>(safeOpts)
            for (opt in 0 until safeOpts) {
                val cellLeft = bubblesStartX + opt * cellW
                // Sample inner 56% of the cell to focus on bubble interior and ignore grid borders
                val x1 = (cellLeft + cellW * 0.22f).toInt().coerceIn(0, w - 1)
                val x2 = (cellLeft + cellW * 0.78f).toInt().coerceIn(x1 + 1, w)
                val y1 = (rowTopY + rowHeight * 0.22f).toInt().coerceIn(0, h - 1)
                val y2 = (rowTopY + rowHeight * 0.78f).toInt().coerceIn(y1 + 1, h)

                var darkCount = 0
                var totalPx = 0
                val innerStepX = max(1, (x2 - x1) / 10)
                val innerStepY = max(1, (y2 - y1) / 10)
                var py = y1
                while (py < y2) {
                    var px = x1
                    while (px < x2) {
                        val c = bitmap.getPixel(px, py)
                        val luma = (Color.red(c) * 299 + Color.green(c) * 587 + Color.blue(c) * 114) / 1000
                        if (luma < darkThreshold) darkCount++
                        totalPx++
                        px += innerStepX
                    }
                    py += innerStepY
                }
                ratios.add(if (totalPx > 0) darkCount.toFloat() / totalPx else 0f)
            }

            // Pick darkest bubble if it stands clearly above the row's average blank-bubble baseline
            val sortedRatios = ratios.sorted()
            val medianRatio = sortedRatios[sortedRatios.size / 2]
            val bestIdx = ratios.indices.maxByOrNull { ratios[it] } ?: 0
            val bestRatio = ratios[bestIdx]
            val secondBest = if (sortedRatios.size >= 2) sortedRatios[sortedRatios.size - 2] else 0f

            val detected = if (bestRatio >= 0.26f && (bestRatio - medianRatio) >= 0.11f && (bestRatio - secondBest) >= 0.05f) {
                optionLetters[bestIdx]
            } else {
                null
            }

            results.add(
                OmrDetectedQuestion(
                    questionNumber = qIndex + 1,
                    detectedOption = detected,
                    fillRatios = ratios
                )
            )
        }
        results
    }

    /**
     * Parses flexible answer key formats:
     * - Numbered pairs: "1:A, 2:C, 3-B, 4 D"
     * - Compact sequential string: "ACBDABCD..."
     */
    fun parseAnswerKey(rawInput: String, maxQuestions: Int): Map<Int, String> {
        val cleaned = rawInput.trim().uppercase()
        if (cleaned.isEmpty()) return emptyMap()

        val pairRegex = Regex("""(\d{1,3})\s*[:=\-\.\s]\s*([A-E])""")
        val pairMatches = pairRegex.findAll(cleaned).toList()
        if (pairMatches.size >= 2) {
            val map = linkedMapOf<Int, String>()
            for (m in pairMatches) {
                val qNum = m.groupValues[1].toIntOrNull() ?: continue
                if (qNum in 1..maxQuestions) {
                    map[qNum] = m.groupValues[2]
                }
            }
            return map
        }

        // Fallback: extract sequential A..E letters
        val lettersOnly = cleaned.filter { it in 'A'..'E' }
        val map = linkedMapOf<Int, String>()
        lettersOnly.take(maxQuestions).forEachIndexed { idx, ch ->
            map[idx + 1] = ch.toString()
        }
        return map
    }

    fun evaluateOmr(
        markedAnswers: Map<Int, String?>,
        answerKey: Map<Int, String>,
        questionCount: Int,
        positiveMarks: Double,
        negativeMarks: Double
    ): OmrScorecardResult {
        var correct = 0
        var wrong = 0
        var unattempted = 0
        val details = mutableListOf<OmrQuestionEvaluation>()

        for (q in 1..questionCount) {
            val key = answerKey[q] ?: continue
            val marked = markedAnswers[q]
            when {
                marked.isNullOrBlank() -> {
                    unattempted++
                    details.add(OmrQuestionEvaluation(q, null, key, OmrQuestionVerdict.UNATTEMPTED, 0.0))
                }
                marked.equals(key, ignoreCase = true) -> {
                    correct++
                    details.add(OmrQuestionEvaluation(q, marked, key, OmrQuestionVerdict.CORRECT, positiveMarks))
                }
                else -> {
                    wrong++
                    details.add(OmrQuestionEvaluation(q, marked, key, OmrQuestionVerdict.WRONG, -negativeMarks))
                }
            }
        }

        val evaluatedTotal = correct + wrong + unattempted
        val score = (correct * positiveMarks) - (wrong * negativeMarks)
        val maxScore = evaluatedTotal * positiveMarks
        val attempted = correct + wrong
        val accuracy = if (attempted > 0) (correct * 100.0) / attempted else 0.0

        return OmrScorecardResult(
            totalQuestions = evaluatedTotal,
            correctCount = correct,
            wrongCount = wrong,
            unattemptedCount = unattempted,
            totalScore = score,
            maxScore = maxScore,
            accuracyPercent = accuracy,
            positiveMarks = positiveMarks,
            negativeMarks = negativeMarks,
            details = details
        )
    }

    suspend fun exportOmrScorecardPdf(
        result: OmrScorecardResult,
        examTitle: String,
        outputFile: File
    ): Int {
        val body = buildString {
            appendLine("Exam: ${examTitle.ifBlank { "OMR Sheet Evaluation" }}")
            appendLine("Marking Scheme: +${result.positiveMarks} Correct | -${result.negativeMarks} Wrong")
            appendLine("------------------------------------------------------------")
            appendLine("TOTAL SCORE: ${String.format("%.2f", result.totalScore)} / ${String.format("%.2f", result.maxScore)}")
            appendLine("Correct: ${result.correctCount}   |   Wrong: ${result.wrongCount}   |   Unattempted: ${result.unattemptedCount}")
            appendLine("Accuracy: ${String.format("%.1f", result.accuracyPercent)}%")
            appendLine("------------------------------------------------------------")
            appendLine("Question-by-Question Breakdown:")
            result.details.forEach { d ->
                val markStr = if (d.marksDelta > 0) "+${d.marksDelta}" else String.format("%.2f", d.marksDelta)
                appendLine("Q${d.questionNumber.toString().padStart(2, '0')}: Marked=${d.markedOption ?: "--"} | Key=${d.correctOption} | ${d.verdict.name} ($markStr)")
            }
        }
        return PdfPhase2Engine.renderUnicodeTextToPdf(
            title = "SF PDF Tools — OMR Scorecard",
            subtitle = "Evaluated offline on device",
            bodyText = body,
            outputFile = outputFile
        )
    }
}
