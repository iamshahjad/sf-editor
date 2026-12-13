package com.example.examanalyzer

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import com.example.pdfeditor.PdfEditorEngine
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.min

/**
 * Generates professional A4 PDF and high-resolution PNG Scorecards completely offline
 * with complete Candidate & Exam Details, Hero Score Summary, Section-Wise Table,
 * and Question-by-Question Audit Table.
 */
object ExamScorecardPdfExporter {

    private fun safePdf(text: String, maxLen: Int = 80): String =
        PdfEditorEngine.sanitizeWinAnsi(text.trim().take(maxLen))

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
            val margin = 36f
            val contentW = pageW - margin * 2f

            var cs = PDPageContentStream(doc, page)
            var y = pageH - 32f

            val details = scorecard.candidateDetails
            val dateStr = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.US).format(Date())

            // 1. Official Deep-Navy & Purple Top Header Banner
            val bannerH = 92f
            val bannerBottom = pageH - bannerH
            cs.setNonStrokingColor(15, 23, 42) // Deep Navy #0F172A
            cs.addRect(0f, bannerBottom, pageW, bannerH)
            cs.fill()
            cs.setNonStrokingColor(109, 40, 217) // Deep Purple #6D28D9 accent strip
            cs.addRect(0f, bannerBottom - 4f, pageW, 4f)
            cs.fill()

            // SF PDF Tools Badge Pill (top-right)
            cs.setNonStrokingColor(124, 58, 237)
            cs.addRect(pageW - margin - 88f, pageH - 36f, 88f, 18f)
            cs.fill()
            cs.setNonStrokingColor(255, 255, 255)
            cs.beginText()
            cs.setFont(PDType1Font.HELVETICA_BOLD, 8.5f)
            cs.newLineAtOffset(pageW - margin - 78f, pageH - 30f)
            cs.showText("SF PDF TOOLS")
            cs.endText()

            // Conducting Board
            val boardLine = details.conductingBoard.ifBlank { "ESTIMATED CBT EXAM SCORECARD" }.uppercase(Locale.US)
            cs.setNonStrokingColor(196, 181, 253) // Soft Lavender
            cs.beginText()
            cs.setFont(PDType1Font.HELVETICA_BOLD, 8.5f)
            cs.newLineAtOffset(margin, pageH - 28f)
            cs.showText(safePdf(boardLine, 68))
            cs.endText()

            // Exam Name
            cs.setNonStrokingColor(255, 255, 255)
            cs.beginText()
            cs.setFont(PDType1Font.HELVETICA_BOLD, 14.5f)
            cs.newLineAtOffset(margin, pageH - 48f)
            cs.showText(safePdf(scorecard.examTitle, 56))
            cs.endText()

            // Subject / Batch & Timestamp
            val subLine = buildString {
                if (details.subjectPaperBatch.isNotBlank()) {
                    append(details.subjectPaperBatch)
                    append("  |  ")
                }
                append("Generated: ")
                append(dateStr)
            }
            cs.setNonStrokingColor(226, 232, 240)
            cs.beginText()
            cs.setFont(PDType1Font.HELVETICA, 9f)
            cs.newLineAtOffset(margin, pageH - 66f)
            cs.showText(safePdf(subLine, 86))
            cs.endText()

            cs.setNonStrokingColor(196, 181, 253)
            cs.beginText()
            cs.setFont(PDType1Font.HELVETICA, 8.5f)
            cs.newLineAtOffset(margin, pageH - 80f)
            cs.showText(
                safePdf(
                    "Marking Scheme: ${scorecard.markingScheme.preset.label} (+${formatMarksCompact(scorecard.markingScheme.positiveMarks)} / -${formatMarksCompact(scorecard.markingScheme.negativeMarks)})",
                    90
                )
            )
            cs.endText()

            y = bannerBottom - 16f

            // 2. Candidate & Exam Details 2-Column Card
            val metaBoxH = 74f
            cs.setNonStrokingColor(248, 247, 252) // #F8F7FC
            cs.addRect(margin, y - metaBoxH, contentW, metaBoxH)
            cs.fill()
            cs.setStrokingColor(216, 206, 242)
            cs.setLineWidth(0.9f)
            cs.addRect(margin, y - metaBoxH, contentW, metaBoxH)
            cs.stroke()

            val col2X = margin + contentW * 0.52f
            fun drawMetaPair(x: Float, rowY: Float, label: String, value: String, maxChars: Int = 34) {
                cs.setNonStrokingColor(100, 116, 139)
                cs.beginText()
                cs.setFont(PDType1Font.HELVETICA_BOLD, 7.5f)
                cs.newLineAtOffset(x, rowY)
                cs.showText(label.uppercase(Locale.US))
                cs.endText()

                cs.setNonStrokingColor(15, 23, 42)
                cs.beginText()
                cs.setFont(PDType1Font.HELVETICA_BOLD, 9.2f)
                cs.newLineAtOffset(x, rowY - 10.5f)
                cs.showText(safePdf(value.ifBlank { "-" }, maxChars))
                cs.endText()
            }

            drawMetaPair(margin + 10f, y - 13f, "Candidate Name", details.candidateName, 34)
            drawMetaPair(col2X, y - 13f, "Roll No.", details.rollNumber, 30)
            drawMetaPair(margin + 10f, y - 36f, "Application / Reg. No.", details.applicationNumber, 34)
            drawMetaPair(col2X, y - 36f, "Exam Date & Time", details.examDateTime, 32)
            drawMetaPair(margin + 10f, y - 59f, "Exam Centre & City", details.examCentre, 78)

            y -= (metaBoxH + 14f)

            // 3. Hero Score Summary Card
            val summaryH = 66f
            cs.setNonStrokingColor(243, 238, 255) // Soft Lavender
            cs.addRect(margin, y - summaryH, contentW, summaryH)
            cs.fill()
            cs.setStrokingColor(109, 40, 217)
            cs.setLineWidth(1.1f)
            cs.addRect(margin, y - summaryH, contentW, summaryH)
            cs.stroke()

            cs.setNonStrokingColor(109, 40, 217)
            cs.beginText()
            cs.setFont(PDType1Font.HELVETICA_BOLD, 16f)
            cs.newLineAtOffset(margin + 12f, y - 22f)
            cs.showText(
                safePdf(
                    "Total Score: ${formatMarksCompact(scorecard.netScore)} / ${formatMarksCompact(scorecard.maxPossibleScore)}   (${String.format(Locale.US, "%.1f%%", scorecard.percentage)})"
                )
            )
            cs.endText()

            cs.setNonStrokingColor(15, 23, 42)
            cs.beginText()
            cs.setFont(PDType1Font.HELVETICA_BOLD, 10f)
            cs.newLineAtOffset(pageW - margin - 110f, y - 20f)
            cs.showText(String.format(Locale.US, "Accuracy: %.1f%%", scorecard.accuracyPercent))
            cs.endText()

            // Status summary line
            cs.setNonStrokingColor(22, 163, 74) // Green
            cs.beginText()
            cs.setFont(PDType1Font.HELVETICA_BOLD, 9.5f)
            cs.newLineAtOffset(margin + 12f, y - 42f)
            cs.showText("Correct: ${scorecard.correct}")
            cs.endText()

            cs.setNonStrokingColor(220, 38, 38) // Red
            cs.beginText()
            cs.setFont(PDType1Font.HELVETICA_BOLD, 9.5f)
            cs.newLineAtOffset(margin + 115f, y - 42f)
            cs.showText("Wrong: ${scorecard.wrong}")
            cs.endText()

            cs.setNonStrokingColor(71, 85, 105) // Gray
            cs.beginText()
            cs.setFont(PDType1Font.HELVETICA_BOLD, 9.5f)
            cs.newLineAtOffset(margin + 210f, y - 42f)
            cs.showText("Unattempted: ${scorecard.unattempted}")
            cs.endText()

            cs.setNonStrokingColor(217, 119, 6) // Amber
            cs.beginText()
            cs.setFont(PDType1Font.HELVETICA_BOLD, 9.5f)
            cs.newLineAtOffset(margin + 335f, y - 42f)
            cs.showText("Bonus/Drop: ${scorecard.bonus}")
            cs.endText()

            cs.setNonStrokingColor(71, 85, 105)
            cs.beginText()
            cs.setFont(PDType1Font.HELVETICA, 8.5f)
            cs.newLineAtOffset(margin + 12f, y - 57f)
            cs.showText(
                safePdf(
                    "Total Questions: ${scorecard.totalQuestions}  |  Attempted: ${scorecard.attempted}  |  Positive: +${formatMarksCompact(scorecard.positiveTotal)}  |  Negative: -${formatMarksCompact(scorecard.negativeDeduction)}"
                )
            )
            cs.endText()

            y -= (summaryH + 18f)

            fun startNewPage() {
                cs.close()
                page = PDPage(PDRectangle.A4)
                doc.addPage(page)
                cs = PDPageContentStream(doc, page)
                y = pageH - 42f
            }

            fun ensureSpace(needed: Float, onNewPage: (() -> Unit)? = null) {
                if (y - needed < 44f) {
                    startNewPage()
                    onNewPage?.invoke()
                }
            }

            // 4. Section-Wise Performance Table
            cs.setNonStrokingColor(15, 23, 42)
            cs.beginText()
            cs.setFont(PDType1Font.HELVETICA_BOLD, 11.5f)
            cs.newLineAtOffset(margin, y)
            cs.showText("Section-Wise Performance")
            cs.endText()
            y -= 14f

            val secCols = floatArrayOf(0f, 220f, 272f, 336f, 392f, 448f)
            cs.setNonStrokingColor(237, 233, 254)
            cs.addRect(margin, y - 16f, contentW, 18f)
            cs.fill()
            cs.setNonStrokingColor(76, 29, 149)
            val secHeaders = listOf("Section / Subject", "Total", "Attempted", "Correct", "Wrong", "Marks")
            secHeaders.forEachIndexed { idx, hText ->
                cs.beginText()
                cs.setFont(PDType1Font.HELVETICA_BOLD, 8.5f)
                cs.newLineAtOffset(margin + secCols[idx] + 6f, y - 11f)
                cs.showText(hText)
                cs.endText()
            }
            y -= 18f

            scorecard.sections.forEachIndexed { idx, sec ->
                ensureSpace(18f)
                if (idx % 2 == 1) {
                    cs.setNonStrokingColor(248, 250, 252)
                    cs.addRect(margin, y - 14f, contentW, 16f)
                    cs.fill()
                }
                cs.setNonStrokingColor(30, 41, 59)
                val rowVals = listOf(
                    safePdf(sec.sectionName, 30),
                    sec.totalQuestions.toString(),
                    sec.attempted.toString(),
                    sec.correct.toString(),
                    sec.wrong.toString(),
                    "${formatMarksCompact(sec.netScore)} / ${formatMarksCompact(sec.maxScore)}"
                )
                rowVals.forEachIndexed { cIdx, v ->
                    cs.beginText()
                    cs.setFont(if (cIdx == 5) PDType1Font.HELVETICA_BOLD else PDType1Font.HELVETICA, 8.5f)
                    cs.newLineAtOffset(margin + secCols[cIdx] + 6f, y - 10f)
                    cs.showText(v)
                    cs.endText()
                }
                y -= 16f
            }

            // Total Row
            cs.setNonStrokingColor(243, 238, 255)
            cs.addRect(margin, y - 15f, contentW, 17f)
            cs.fill()
            cs.setNonStrokingColor(76, 29, 149)
            val totalVals = listOf(
                "TOTAL",
                scorecard.totalQuestions.toString(),
                scorecard.attempted.toString(),
                scorecard.correct.toString(),
                scorecard.wrong.toString(),
                "${formatMarksCompact(scorecard.netScore)} / ${formatMarksCompact(scorecard.maxPossibleScore)}"
            )
            totalVals.forEachIndexed { cIdx, v ->
                cs.beginText()
                cs.setFont(PDType1Font.HELVETICA_BOLD, 8.8f)
                cs.newLineAtOffset(margin + secCols[cIdx] + 6f, y - 10.5f)
                cs.showText(v)
                cs.endText()
            }
            y -= 28f

            // 5. Question-by-Question Audit Table
            val qCols = floatArrayOf(0f, 38f, 110f, 224f, 302f, 396f, 468f)
            fun drawAuditTableHeader() {
                cs.setNonStrokingColor(15, 23, 42)
                cs.beginText()
                cs.setFont(PDType1Font.HELVETICA_BOLD, 11.5f)
                cs.newLineAtOffset(margin, y)
                cs.showText("Question-Wise Audit (${items.size} Questions)")
                cs.endText()
                y -= 14f

                cs.setNonStrokingColor(237, 233, 254)
                cs.addRect(margin, y - 16f, contentW, 18f)
                cs.fill()
                cs.setNonStrokingColor(76, 29, 149)
                val qHeaders = listOf("Q.No", "Code", "Section", "Your Ans", "Correct Key", "Status", "Marks")
                qHeaders.forEachIndexed { idx, hText ->
                    cs.beginText()
                    cs.setFont(PDType1Font.HELVETICA_BOLD, 8.2f)
                    cs.newLineAtOffset(margin + qCols[idx] + 4f, y - 11f)
                    cs.showText(hText)
                    cs.endText()
                }
                y -= 18f
            }

            ensureSpace(48f)
            drawAuditTableHeader()

            items.forEachIndexed { idx, q ->
                ensureSpace(16f) { drawAuditTableHeader() }
                if (idx % 2 == 1) {
                    cs.setNonStrokingColor(248, 250, 252)
                    cs.addRect(margin, y - 13f, contentW, 15f)
                    cs.fill()
                }

                val statusLabel = when (q.outcome) {
                    QuestionOutcome.CORRECT -> "CORRECT"
                    QuestionOutcome.WRONG -> "WRONG"
                    QuestionOutcome.UNATTEMPTED -> "SKIPPED"
                    QuestionOutcome.BONUS -> "BONUS"
                    QuestionOutcome.KEY_MISSING -> "NO KEY"
                }
                val marks = q.marksAwarded(scorecard.markingScheme)
                val marksStr = when {
                    marks > 0.0 -> "+${formatMarksCompact(marks)}"
                    marks < 0.0 -> formatMarksCompact(marks)
                    else -> "0"
                }

                val vals = listOf(
                    "Q${q.number}",
                    safePdf(q.questionId.ifBlank { "-" }, 11),
                    safePdf(q.section, 18),
                    safePdf(q.chosenOption ?: "-", 13),
                    safePdf(q.correctOption ?: "-", 16),
                    statusLabel,
                    marksStr
                )

                vals.forEachIndexed { cIdx, v ->
                    if (cIdx >= 5) {
                        when (q.outcome) {
                            QuestionOutcome.CORRECT -> cs.setNonStrokingColor(22, 163, 74)
                            QuestionOutcome.WRONG -> cs.setNonStrokingColor(220, 38, 38)
                            QuestionOutcome.BONUS -> cs.setNonStrokingColor(217, 119, 6)
                            else -> cs.setNonStrokingColor(100, 116, 139)
                        }
                    } else {
                        cs.setNonStrokingColor(30, 41, 59)
                    }
                    cs.beginText()
                    cs.setFont(if (cIdx == 0 || cIdx >= 5) PDType1Font.HELVETICA_BOLD else PDType1Font.HELVETICA, 8f)
                    cs.newLineAtOffset(margin + qCols[cIdx] + 4f, y - 9.5f)
                    cs.showText(v)
                    cs.endText()
                }
                y -= 15f
            }

            cs.close()
            doc.save(outputPdfFile)
            doc.numberOfPages
        }
    }

    /**
     * Generates a crisp high-resolution PNG Scorecard image (1240px wide) containing:
     * Official Header Banner, Candidate & Exam Details Card, Hero Score Summary with 4 colored pills,
     * Section-Wise Performance Table, and compact Question-Wise Audit summary grid.
     */
    suspend fun exportScorecardPng(
        scorecard: ExamScorecard,
        items: List<ExamQuestionItem>,
        outputPngFile: File
    ): File = exportScorecardImage(scorecard, items, outputPngFile, asJpeg = false)

    suspend fun exportScorecardJpeg(
        scorecard: ExamScorecard,
        items: List<ExamQuestionItem>,
        outputJpgFile: File
    ): File = exportScorecardImage(scorecard, items, outputJpgFile, asJpeg = true)

    private suspend fun exportScorecardImage(
        scorecard: ExamScorecard,
        items: List<ExamQuestionItem>,
        outputFile: File,
        asJpeg: Boolean
    ): File = withContext(Dispatchers.IO) {
        val width = 1240
        val pad = 48f
        val contentW = width - pad * 2f

        val secRowCount = scorecard.sections.size
        val auditRowsToShow = min(items.size, 30)
        val hasMoreQuestions = items.size > auditRowsToShow

        // Calculate exact canvas height dynamically
        val headerH = 210f
        val metaCardH = 230f
        val heroCardH = 240f
        val sectionBlockH = 115f + (secRowCount + 1) * 50f
        val auditBlockH = if (items.isEmpty()) 0f else 120f + auditRowsToShow * 44f + (if (hasMoreQuestions) 52f else 0f)
        val footerH = 76f
        val totalHeight = (headerH + metaCardH + heroCardH + sectionBlockH + auditBlockH + footerH + 140f)
            .toInt()
            .coerceIn(1100, 3800)

        val bitmap = Bitmap.createBitmap(width, totalHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.parseColor("#F8F7FC"))

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        val details = scorecard.candidateDetails
        val dateStr = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.US).format(Date())

        // 1. Deep-Navy & Purple Header Banner
        paint.color = Color.parseColor("#0F172A")
        canvas.drawRect(0f, 0f, width.toFloat(), headerH, paint)
        paint.color = Color.parseColor("#6D28D9")
        canvas.drawRect(0f, headerH - 10f, width.toFloat(), headerH, paint)

        // SF PDF Tools Badge
        val badgeRect = RectF(width - pad - 210f, 34f, width - pad, 76f)
        paint.color = Color.parseColor("#7C3AED")
        canvas.drawRoundRect(badgeRect, 14f, 14f, paint)
        paint.color = Color.WHITE
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        paint.textSize = 20f
        paint.textAlign = Paint.Align.CENTER
        canvas.drawText("SF PDF TOOLS", badgeRect.centerX(), badgeRect.centerY() + 7f, paint)

        paint.textAlign = Paint.Align.LEFT
        paint.color = Color.parseColor("#C4B5FD")
        paint.textSize = 21f
        val boardLabel = details.conductingBoard.ifBlank { "OFFICIAL CBT EXAM SCORECARD" }.uppercase(Locale.US)
        canvas.drawText(boardLabel.take(54), pad, 62f, paint)

        paint.color = Color.WHITE
        paint.textSize = 36f
        canvas.drawText(scorecard.examTitle.take(44), pad, 114f, paint)

        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        paint.color = Color.parseColor("#E2E8F0")
        paint.textSize = 22f
        val subBanner = buildString {
            if (details.subjectPaperBatch.isNotBlank()) {
                append(details.subjectPaperBatch.take(54))
                append("  •  ")
            }
            append(scorecard.markingScheme.preset.label)
        }
        canvas.drawText(subBanner, pad, 158f, paint)

        paint.color = Color.parseColor("#94A3B8")
        paint.textSize = 18f
        canvas.drawText("Generated Offline: $dateStr", pad, 188f, paint)

        var curY = headerH + 28f

        // 2. Candidate & Exam Details Card
        val metaRect = RectF(pad, curY, width - pad, curY + metaCardH)
        paint.color = Color.WHITE
        canvas.drawRoundRect(metaRect, 22f, 22f, paint)
        strokePaint.color = Color.parseColor("#D8CEF2")
        strokePaint.strokeWidth = 2f
        canvas.drawRoundRect(metaRect, 22f, 22f, strokePaint)

        val colMid = pad + contentW * 0.52f
        fun drawField(x: Float, fy: Float, label: String, value: String, maxChars: Int) {
            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            paint.color = Color.parseColor("#64748B")
            paint.textSize = 17f
            canvas.drawText(label.uppercase(Locale.US), x, fy, paint)

            paint.color = Color.parseColor("#1E1B4B")
            paint.textSize = 24f
            canvas.drawText(value.ifBlank { "—" }.take(maxChars), x, fy + 30f, paint)
        }

        drawField(pad + 26f, curY + 40f, "Candidate Name", details.candidateName, 30)
        drawField(colMid, curY + 40f, "Roll No.", details.rollNumber, 28)
        drawField(pad + 26f, curY + 112f, "Application / Reg. No.", details.applicationNumber, 30)
        drawField(colMid, curY + 112f, "Exam Date & Time", details.examDateTime, 28)
        drawField(pad + 26f, curY + 184f, "Exam Centre & City", details.examCentre, 66)

        curY += metaCardH + 24f

        // 3. Hero Score Summary Card
        val heroRect = RectF(pad, curY, width - pad, curY + heroCardH)
        paint.color = Color.parseColor("#6D28D9")
        canvas.drawRoundRect(heroRect, 24f, 24f, paint)

        paint.color = Color.parseColor("#DDD6FE")
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        paint.textSize = 18f
        canvas.drawText("TOTAL SCORE / MAX MARKS", pad + 30f, curY + 42f, paint)

        paint.color = Color.WHITE
        paint.textSize = 58f
        val bigScore = "${formatMarksCompact(scorecard.netScore)} / ${formatMarksCompact(scorecard.maxPossibleScore)}"
        canvas.drawText(bigScore, pad + 30f, curY + 106f, paint)

        // Percentage & Accuracy pills on right
        val pctRect = RectF(width - pad - 360f, curY + 28f, width - pad - 196f, curY + 112f)
        paint.color = Color.argb(44, 255, 255, 255)
        canvas.drawRoundRect(pctRect, 16f, 16f, paint)
        paint.color = Color.WHITE
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 30f
        canvas.drawText(String.format(Locale.US, "%.1f%%", scorecard.percentage), pctRect.centerX(), pctRect.top + 46f, paint)
        paint.textSize = 16f
        paint.color = Color.parseColor("#E9D5FF")
        canvas.drawText("PERCENTAGE", pctRect.centerX(), pctRect.top + 72f, paint)

        val accRect = RectF(width - pad - 182f, curY + 28f, width - pad - 24f, curY + 112f)
        paint.color = Color.argb(44, 255, 255, 255)
        canvas.drawRoundRect(accRect, 16f, 16f, paint)
        paint.color = Color.WHITE
        paint.textSize = 30f
        canvas.drawText(String.format(Locale.US, "%.1f%%", scorecard.accuracyPercent), accRect.centerX(), accRect.top + 46f, paint)
        paint.textSize = 16f
        paint.color = Color.parseColor("#E9D5FF")
        canvas.drawText("ACCURACY", accRect.centerX(), accRect.top + 72f, paint)

        // 4 Status Pills inside Hero Card
        val pills = listOf(
            Triple("Correct", scorecard.correct.toString(), Color.parseColor("#16A34A")),
            Triple("Wrong", scorecard.wrong.toString(), Color.parseColor("#DC2626")),
            Triple("Unattempted", scorecard.unattempted.toString(), Color.parseColor("#64748B")),
            Triple("Bonus / Drop", scorecard.bonus.toString(), Color.parseColor("#D97706"))
        )
        val pillGap = 16f
        val pillW = (contentW - 60f - pillGap * 3f) / 4f
        val pillTop = curY + 136f
        pills.forEachIndexed { idx, (label, count, colorInt) ->
            val left = pad + 30f + idx * (pillW + pillGap)
            val r = RectF(left, pillTop, left + pillW, pillTop + 82f)
            paint.color = Color.WHITE
            canvas.drawRoundRect(r, 16f, 16f, paint)

            paint.color = colorInt
            paint.textSize = 30f
            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            canvas.drawText(count, r.centerX(), r.top + 40f, paint)

            paint.color = Color.parseColor("#475569")
            paint.textSize = 17f
            canvas.drawText(label, r.centerX(), r.top + 68f, paint)
        }

        curY += heroCardH + 34f
        paint.textAlign = Paint.Align.LEFT

        // 4. Section-Wise Performance Table
        paint.color = Color.parseColor("#1E1B4B")
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        paint.textSize = 28f
        canvas.drawText("Section-Wise Performance", pad, curY + 26f, paint)
        curY += 46f

        val secTableH = 54f + (secRowCount + 1) * 50f
        val secTableRect = RectF(pad, curY, width - pad, curY + secTableH)
        paint.color = Color.WHITE
        canvas.drawRoundRect(secTableRect, 18f, 18f, paint)
        strokePaint.color = Color.parseColor("#E9E4F5")
        strokePaint.strokeWidth = 2f
        canvas.drawRoundRect(secTableRect, 18f, 18f, strokePaint)

        // Header row
        paint.color = Color.parseColor("#EDE9FE")
        canvas.drawRect(pad + 2f, curY + 2f, width - pad - 2f, curY + 52f, paint)

        val colOffsets = floatArrayOf(24f, 470f, 595f, 745f, 875f, 1005f)
        val headers = listOf("Section / Subject", "Total", "Att.", "Correct", "Wrong", "Marks")
        paint.color = Color.parseColor("#4C1D95")
        paint.textSize = 20f
        headers.forEachIndexed { idx, h ->
            canvas.drawText(h, pad + colOffsets[idx], curY + 34f, paint)
        }
        var rowY = curY + 54f

        scorecard.sections.forEachIndexed { idx, sec ->
            if (idx % 2 == 1) {
                paint.color = Color.parseColor("#F8FAFC")
                canvas.drawRect(pad + 2f, rowY, width - pad - 2f, rowY + 50f, paint)
            }
            paint.color = Color.parseColor("#1E293B")
            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            paint.textSize = 21f
            val rowVals = listOf(
                sec.sectionName.take(28),
                sec.totalQuestions.toString(),
                sec.attempted.toString(),
                sec.correct.toString(),
                sec.wrong.toString(),
                "${formatMarksCompact(sec.netScore)}/${formatMarksCompact(sec.maxScore)}"
            )
            rowVals.forEachIndexed { cIdx, v ->
                if (cIdx == 5) {
                    paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                    paint.color = Color.parseColor("#6D28D9")
                }
                canvas.drawText(v, pad + colOffsets[cIdx], rowY + 33f, paint)
            }
            rowY += 50f
        }

        // Total row
        paint.color = Color.parseColor("#F3EEFF")
        canvas.drawRect(pad + 2f, rowY, width - pad - 2f, rowY + 48f, paint)
        paint.color = Color.parseColor("#4C1D95")
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        paint.textSize = 21f
        val totals = listOf(
            "TOTAL",
            scorecard.totalQuestions.toString(),
            scorecard.attempted.toString(),
            scorecard.correct.toString(),
            scorecard.wrong.toString(),
            "${formatMarksCompact(scorecard.netScore)}/${formatMarksCompact(scorecard.maxPossibleScore)}"
        )
        totals.forEachIndexed { cIdx, v ->
            canvas.drawText(v, pad + colOffsets[cIdx], rowY + 33f, paint)
        }

        curY += secTableH + 34f

        // 5. Question Audit Snapshot Table
        if (items.isNotEmpty()) {
            paint.color = Color.parseColor("#1E1B4B")
            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            paint.textSize = 28f
            canvas.drawText("Question-Wise Audit", pad, curY + 26f, paint)
            curY += 46f

            val qTableH = 50f + auditRowsToShow * 44f + (if (hasMoreQuestions) 46f else 0f)
            val qRect = RectF(pad, curY, width - pad, curY + qTableH)
            paint.color = Color.WHITE
            canvas.drawRoundRect(qRect, 18f, 18f, paint)
            canvas.drawRoundRect(qRect, 18f, 18f, strokePaint)

            paint.color = Color.parseColor("#EDE9FE")
            canvas.drawRect(pad + 2f, curY + 2f, width - pad - 2f, curY + 48f, paint)

            val qCols = floatArrayOf(20f, 110f, 275f, 520f, 705f, 920f, 1055f)
            val qHead = listOf("Q.No", "Code", "Section", "Your Ans", "Correct Key", "Status", "Marks")
            paint.color = Color.parseColor("#4C1D95")
            paint.textSize = 18f
            qHead.forEachIndexed { i, h -> canvas.drawText(h, pad + qCols[i], curY + 31f, paint) }

            var qY = curY + 50f
            for (i in 0 until auditRowsToShow) {
                val q = items[i]
                if (i % 2 == 1) {
                    paint.color = Color.parseColor("#F8FAFC")
                    canvas.drawRect(pad + 2f, qY, width - pad - 2f, qY + 44f, paint)
                }
                val statusStr = when (q.outcome) {
                    QuestionOutcome.CORRECT -> "Correct"
                    QuestionOutcome.WRONG -> "Wrong"
                    QuestionOutcome.UNATTEMPTED -> "Skipped"
                    QuestionOutcome.BONUS -> "Bonus"
                    QuestionOutcome.KEY_MISSING -> "No Key"
                }
                val marks = q.marksAwarded(scorecard.markingScheme)
                val marksStr = when {
                    marks > 0.0 -> "+${formatMarksCompact(marks)}"
                    marks < 0.0 -> formatMarksCompact(marks)
                    else -> "0"
                }
                val rowData = listOf(
                    "Q${q.number}",
                    q.questionId.ifBlank { "—" }.take(11),
                    q.section.take(18),
                    (q.chosenOption ?: "—").take(12),
                    (q.correctOption ?: "—").take(16),
                    statusStr,
                    marksStr
                )
                rowData.forEachIndexed { cIdx, v ->
                    paint.typeface = Typeface.create(
                        Typeface.SANS_SERIF,
                        if (cIdx == 0 || cIdx >= 5) Typeface.BOLD else Typeface.NORMAL
                    )
                    paint.color = if (cIdx >= 5) {
                        when (q.outcome) {
                            QuestionOutcome.CORRECT -> Color.parseColor("#16A34A")
                            QuestionOutcome.WRONG -> Color.parseColor("#DC2626")
                            QuestionOutcome.BONUS -> Color.parseColor("#D97706")
                            else -> Color.parseColor("#64748B")
                        }
                    } else {
                        Color.parseColor("#1E293B")
                    }
                    paint.textSize = 18.5f
                    canvas.drawText(v, pad + qCols[cIdx], qY + 29f, paint)
                }
                qY += 44f
            }

            if (hasMoreQuestions) {
                paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.ITALIC)
                paint.color = Color.parseColor("#64748B")
                paint.textSize = 18f
                canvas.drawText(
                    "+ ${items.size - auditRowsToShow} more questions included in full A4 PDF export",
                    pad + 20f,
                    qY + 30f,
                    paint
                )
            }
        }

        // Footer
        paint.textAlign = Paint.Align.CENTER
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        paint.color = Color.parseColor("#77718A")
        paint.textSize = 18f
        canvas.drawText("SF PDF Tools • Offline Exam Response Sheet Analyzer", width / 2f, totalHeight - 28f, paint)

        FileOutputStream(outputFile).use { out ->
            if (asJpeg) {
                bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)
            } else {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            out.flush()
        }
        bitmap.recycle()
        outputFile
    }
}
