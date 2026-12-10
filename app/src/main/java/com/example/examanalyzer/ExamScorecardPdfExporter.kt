package com.example.examanalyzer

import com.example.pdfeditor.PdfEditorEngine
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Generates a clean, formatted Estimated Scorecard PDF completely offline using Apache PDFBox.
 */
object ExamScorecardPdfExporter {

    suspend fun exportScorecardPdf(
        scorecard: ExamScorecard,
        items: List<ExamQuestionItem>,
        outputPdfFile: File
    ): Int = withContext(Dispatchers.IO) {
        PDDocument().use { doc ->
            var page = PDPage(PDRectangle.A4)
            doc.addPage(page)
            val pageW = PDRectangle.A4.width
            val pageH = PDRectangle.A4.height
            val margin = 44f

            var cs = PDPageContentStream(doc, page)
            var y = pageH - 42f

            // Navy & Purple Header Banner
            cs.setNonStrokingColor(11, 31, 58) // Deep Navy
            cs.addRect(0f, pageH - 94f, pageW, 94f)
            cs.fill()
            cs.setNonStrokingColor(124, 58, 237) // Exam Purple Accent bar
            cs.addRect(0f, pageH - 98f, pageW, 4f)
            cs.fill()

            cs.setNonStrokingColor(255, 255, 255)
            cs.beginText()
            cs.setFont(PDType1Font.HELVETICA_BOLD, 18f)
            cs.newLineAtOffset(margin, pageH - 42f)
            cs.showText("SF Editor - Estimated Exam Scorecard")
            cs.endText()

            val dateStr = SimpleDateFormat("MMM dd, yyyy • HH:mm", Locale.US).format(Date())
            cs.setNonStrokingColor(221, 214, 254)
            cs.beginText()
            cs.setFont(PDType1Font.HELVETICA, 10f)
            cs.newLineAtOffset(margin, pageH - 64f)
            cs.showText(PdfEditorEngine.sanitizeWinAnsi("${scorecard.examTitle.take(54)} | Generated Offline: $dateStr"))
            cs.endText()

            cs.beginText()
            cs.setFont(PDType1Font.HELVETICA, 9f)
            cs.newLineAtOffset(margin, pageH - 80f)
            cs.showText(
                String.format(
                    Locale.US,
                    "Marking Scheme: +%.2f Correct, -%.2f Wrong | 100%% Local Analysis",
                    scorecard.markingScheme.positiveMarks,
                    scorecard.markingScheme.negativeMarks
                )
            )
            cs.endText()

            y = pageH - 126f

            // Summary Highlight Box
            cs.setNonStrokingColor(245, 243, 255) // Soft Lavender
            cs.addRect(margin, y - 62f, pageW - margin * 2, 70f)
            cs.fill()
            cs.setStrokingColor(124, 58, 237)
            cs.setLineWidth(1.2f)
            cs.addRect(margin, y - 62f, pageW - margin * 2, 70f)
            cs.stroke()

            cs.setNonStrokingColor(109, 40, 217)
            cs.beginText()
            cs.setFont(PDType1Font.HELVETICA_BOLD, 16f)
            cs.newLineAtOffset(margin + 14f, y - 16f)
            cs.showText(
                String.format(
                    Locale.US,
                    "Estimated Net Score: %.2f / %.2f  (%.1f%%)",
                    scorecard.netScore,
                    scorecard.maxPossibleScore,
                    scorecard.percentage
                )
            )
            cs.endText()

            cs.setNonStrokingColor(15, 23, 42)
            cs.beginText()
            cs.setFont(PDType1Font.HELVETICA, 10.5f)
            cs.newLineAtOffset(margin + 14f, y - 36f)
            cs.showText(
                String.format(
                    Locale.US,
                    "Total: %d   |   Attempted: %d   |   Correct: %d   |   Wrong: %d   |   Unattempted: %d",
                    scorecard.totalQuestions,
                    scorecard.attempted,
                    scorecard.correct,
                    scorecard.wrong,
                    scorecard.unattempted
                )
            )
            cs.endText()

            cs.beginText()
            cs.setFont(PDType1Font.HELVETICA, 10f)
            cs.newLineAtOffset(margin + 14f, y - 52f)
            cs.showText(
                String.format(
                    Locale.US,
                    "Positive Marks: +%.2f   |   Negative Deduction: -%.2f   |   Accuracy: %.1f%%",
                    scorecard.positiveTotal,
                    scorecard.negativeDeduction,
                    scorecard.accuracyPercent
                )
            )
            cs.endText()

            y -= 92f

            fun ensureSpace(needed: Float) {
                if (y - needed < 54f) {
                    cs.close()
                    page = PDPage(PDRectangle.A4)
                    doc.addPage(page)
                    cs = PDPageContentStream(doc, page)
                    y = pageH - 48f
                }
            }

            // Section Breakdown
            cs.setNonStrokingColor(11, 31, 58)
            cs.beginText()
            cs.setFont(PDType1Font.HELVETICA_BOLD, 12.5f)
            cs.newLineAtOffset(margin, y)
            cs.showText("Section-Wise Breakdown")
            cs.endText()
            y -= 18f

            scorecard.sections.forEach { sec ->
                ensureSpace(20f)
                cs.setNonStrokingColor(30, 41, 59)
                cs.beginText()
                cs.setFont(PDType1Font.HELVETICA, 9.5f)
                cs.newLineAtOffset(margin, y)
                val line = String.format(
                    Locale.US,
                    "%s — Score: %.2f/%.2f | Correct: %d | Wrong: %d | Skipped: %d | Acc: %.1f%%",
                    PdfEditorEngine.sanitizeWinAnsi(sec.sectionName.take(26)),
                    sec.netScore,
                    sec.maxScore,
                    sec.correct,
                    sec.wrong,
                    sec.unattempted,
                    sec.accuracyPercent
                )
                cs.showText(line)
                cs.endText()
                y -= 15f
            }

            y -= 14f
            ensureSpace(32f)

            // Question-by-Question Audit Table
            cs.setNonStrokingColor(11, 31, 58)
            cs.beginText()
            cs.setFont(PDType1Font.HELVETICA_BOLD, 12.5f)
            cs.newLineAtOffset(margin, y)
            cs.showText("Question-by-Question Analysis")
            cs.endText()
            y -= 18f

            cs.setNonStrokingColor(71, 85, 105)
            cs.beginText()
            cs.setFont(PDType1Font.HELVETICA_BOLD, 9f)
            cs.newLineAtOffset(margin, y)
            cs.showText("Q#       Section                 Chosen       Key          Result")
            cs.endText()
            y -= 14f

            items.forEach { q ->
                ensureSpace(16f)
                val statusLabel = when (q.outcome) {
                    QuestionOutcome.CORRECT -> "CORRECT"
                    QuestionOutcome.WRONG -> "WRONG"
                    QuestionOutcome.UNATTEMPTED -> "SKIPPED"
                    QuestionOutcome.KEY_MISSING -> "NO KEY"
                }
                when (q.outcome) {
                    QuestionOutcome.CORRECT -> cs.setNonStrokingColor(5, 150, 105)
                    QuestionOutcome.WRONG -> cs.setNonStrokingColor(220, 38, 38)
                    else -> cs.setNonStrokingColor(71, 85, 105)
                }
                val rowText = String.format(
                    Locale.US,
                    "Q%-6d  %-22s  %-11s  %-11s  %s",
                    q.number,
                    PdfEditorEngine.sanitizeWinAnsi(q.section.take(20)),
                    PdfEditorEngine.sanitizeWinAnsi(q.chosenOption ?: "-"),
                    PdfEditorEngine.sanitizeWinAnsi(q.correctOption ?: "-"),
                    statusLabel
                )
                cs.beginText()
                cs.setFont(PDType1Font.COURIER, 8.8f)
                cs.newLineAtOffset(margin, y)
                cs.showText(rowText)
                cs.endText()
                y -= 13.5f
            }

            cs.close()
            doc.save(outputPdfFile)
            doc.numberOfPages
        }
    }
}
