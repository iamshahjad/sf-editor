package com.example.examanalyzer

import kotlin.math.max

/**
 * 100% Offline deterministic parser and scoring engine for competitive exam response sheets.
 * Supports:
 * 1. CBT HTML/PDF response sheets (TCS iON / SSC / RRB / NTA / GATE style) with Question ID, Status, Chosen Option, Correct Option & Section headers.
 * 2. Tabular / line-by-line response sheets (e.g., "Q1: Chosen B | Correct A", "12. Your Ans: 2, Key: 2").
 * 3. Separate Answer Key files (e.g., "1: A", "Q2 - C", "3,D", or QuestionID -> CorrectOption).
 */
object ExamResponseParser {

    private val sectionHeaderRegex = Regex(
        pattern = """(?i)^(?:section|subject|part)\s*[:\-–]?\s*(.+)$"""
    )

    private val questionStartRegex = Regex(
        pattern = """(?i)^(?:Q\.?\s*|Question\s*(?:No\.?|#)?\s*)(\d{1,4})(?:[\.\)\:\-\s]|$)"""
    )

    private val questionIdRegex = Regex(
        pattern = """(?i)Question\s*ID\s*(?:[:\-]\s*\|?|\|)\s*([A-Za-z0-9_\-]+)"""
    )

    private val statusRegex = Regex(
        pattern = """(?i)Status\s*(?:[:\-]\s*\|?|\|)\s*(Answered|Not\s*Answered|Marked\s*For\s*Review|Not\s*Visited|Unattempted)"""
    )

    private val chosenOptionRegex = Regex(
        pattern = """(?i)(?:Chosen\s*Option|Your\s*(?:Answer|Option|Response)|Marked\s*(?:Option|Answer)|Candidate(?:'s)?\s*(?:Answer|Response)|Selected\s*Option)\s*(?:[:\-=]\s*\|?|\|)\s*([A-Ea-e1-5\-]+|None|N/?A|Unattempted|--|\d+)"""
    )

    private val correctOptionRegex = Regex(
        pattern = """(?i)(?:Correct\s*(?:Option|Answer)|Right\s*(?:Option|Answer)|Official\s*(?:Key|Answer)|Answer\s*Key|Ans(?:wer)?)\s*(?:[:\-=]\s*\|?|\|)\s*([A-Ea-e1-5]+|\d+)"""
    )

    // Compact single-line format: "Q1: B / A" or "1) A | B" or "1. Chosen: B Correct: A"
    private val compactPairRegex = Regex(
        pattern = """(?i)^(?:Q\.?\s*)?(\d{1,4})[\.\)\:\-\s]+([A-Ea-e1-5\-]|NA|NONE)\s*[/|,;\t]+\s*([A-Ea-e1-5])$"""
    )

    // Single response per line (for matching with a separate Answer Key): "Q1: B", "1. A", "12 - -"
    private val singleChoiceLineRegex = Regex(
        pattern = """(?i)^(?:Q\.?\s*)?(\d{1,4})[\.\)\:\-\s]+(?:Option\s*)?([A-Ea-e1-5\-]|NA|NONE|UNATTEMPTED)$"""
    )

    // Key-value answer key pair (supports Question Number or Question ID): "1: A", "Q12 - 3", "6306801234: 2"
    private val answerKeyPairRegex = Regex(
        pattern = """(?i)(?:Q\.?\s*)?(\d{1,12})\s*[\.\)\:\-,=\t\s]+\s*(?:Option\s*)?([A-Ea-e1-5])\b"""
    )

    fun stripHtmlToPlainText(rawHtml: String): String {
        return rawHtml
            .replace(Regex("(?is)<script.*?</script>"), " ")
            .replace(Regex("(?is)<style.*?</style>"), " ")
            .replace(Regex("(?i)<(?:br|p|div|tr|li|h[1-6])[^>]*>"), "\n")
            .replace(Regex("(?i)</(?:td|th)>"), " | ")
            .replace(Regex("<[^>]+>"), " ")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace(Regex("[ \\t]+"), " ")
            .replace(Regex("\\n{2,}"), "\n")
            .trim()
    }

    fun parseResponseSheetText(rawText: String): List<ExamQuestionItem> {
        val cleanedText = if (rawText.contains("<html", ignoreCase = true) || rawText.contains("<table", ignoreCase = true)) {
            stripHtmlToPlainText(rawText)
        } else {
            rawText
        }

        val lines = cleanedText
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        val items = mutableListOf<ExamQuestionItem>()
        var currentSection = "General"
        var activeNumber: Int? = null
        var activeQId = ""
        var activeStatus = ""
        var activeChosen: String? = null
        var activeCorrect: String? = null

        fun flushActive() {
            val num = activeNumber ?: return
            val hasData = activeChosen != null || activeCorrect != null || activeQId.isNotEmpty() || activeStatus.isNotEmpty()
            if (hasData) {
                val finalChosen = if (activeStatus.contains("Not Answered", true) || activeStatus.contains("Unattempted", true)) {
                    null
                } else {
                    cleanOption(activeChosen)
                }
                items.add(
                    ExamQuestionItem(
                        number = num,
                        questionId = activeQId,
                        section = currentSection,
                        chosenOption = finalChosen,
                        correctOption = cleanOption(activeCorrect),
                        statusText = activeStatus
                    )
                )
            }
            activeNumber = null
            activeQId = ""
            activeStatus = ""
            activeChosen = null
            activeCorrect = null
        }

        for (line in lines) {
            // 1. Section Header detection
            val secMatch = sectionHeaderRegex.find(line)
            if (secMatch != null && !line.contains("Chosen Option", true) && !line.contains("Question ID", true)) {
                val secName = secMatch.groupValues[1].trim().trimEnd('|', ' ').take(48)
                if (secName.length >= 2 && !secName.all(Char::isDigit)) {
                    flushActive()
                    currentSection = secName
                    continue
                }
            }

            // 2. Compact single-line pair: "Q1: B / A" or "1) 2, 4"
            val pairMatch = compactPairRegex.find(line)
            if (pairMatch != null) {
                flushActive()
                val num = pairMatch.groupValues[1].toIntOrNull() ?: continue
                items.add(
                    ExamQuestionItem(
                        number = num,
                        section = currentSection,
                        chosenOption = cleanOption(pairMatch.groupValues[2]),
                        correctOption = cleanOption(pairMatch.groupValues[3])
                    )
                )
                continue
            }

            // 3. Single choice line (to pair with external answer key): "Q1: B" or "1. -"
            val singleMatch = singleChoiceLineRegex.find(line)
            if (singleMatch != null) {
                flushActive()
                val num = singleMatch.groupValues[1].toIntOrNull() ?: continue
                items.add(
                    ExamQuestionItem(
                        number = num,
                        section = currentSection,
                        chosenOption = cleanOption(singleMatch.groupValues[2]),
                        correctOption = null
                    )
                )
                continue
            }

            // 4. Multi-line block start: "Q.12 ..." or "Question 12"
            val qStart = questionStartRegex.find(line)
            if (qStart != null) {
                val nextNum = qStart.groupValues[1].toIntOrNull()
                if (nextNum != null) {
                    if (activeNumber != null && activeNumber != nextNum) {
                        flushActive()
                    }
                    activeNumber = nextNum
                }
            }

            // Extract structured fields from the current line (works for both single-line and multi-line CBT blocks)
            questionIdRegex.find(line)?.let { m ->
                if (activeNumber == null) activeNumber = items.size + 1
                activeQId = m.groupValues[1].trim()
            }
            statusRegex.find(line)?.let { m ->
                if (activeNumber == null) activeNumber = items.size + 1
                activeStatus = m.groupValues[1].trim()
            }
            chosenOptionRegex.find(line)?.let { m ->
                if (activeNumber == null) activeNumber = items.size + 1
                activeChosen = m.groupValues[1].trim()
            }
            correctOptionRegex.find(line)?.let { m ->
                if (activeNumber == null) activeNumber = items.size + 1
                activeCorrect = m.groupValues[1].trim()
            }
        }
        flushActive()

        // Deduplicate by question number (keeping most informative entry) and sort
        return items
            .groupBy { it.number }
            .values
            .map { group ->
                group.maxByOrNull {
                    (if (it.chosenOption != null) 2 else 0) + (if (it.correctOption != null) 2 else 0) + (if (it.questionId.isNotEmpty()) 1 else 0)
                } ?: group.first()
            }
            .sortedBy { it.number }
    }

    /**
     * Parses an official answer key text/CSV into a map of key (Question Number or Question ID) -> Option.
     */
    fun parseAnswerKeyText(rawKeyText: String): Map<String, String> {
        val map = LinkedHashMap<String, String>()
        val lines = rawKeyText.replace("\r\n", "\n").lines()
        for (line in lines) {
            answerKeyPairRegex.findAll(line).forEach { match ->
                val idOrNum = match.groupValues[1].trim()
                val opt = match.groupValues[2].trim().uppercase()
                if (idOrNum.isNotEmpty() && opt.isNotEmpty()) {
                    map[idOrNum] = opt
                }
            }
        }
        return map
    }

    /**
     * Applies an official Answer Key map onto parsed response items (matching by Question ID first, then Question Number).
     */
    fun applyAnswerKey(
        items: List<ExamQuestionItem>,
        answerKey: Map<String, String>
    ): List<ExamQuestionItem> {
        if (answerKey.isEmpty()) return items
        return items.map { item ->
            val matched = answerKey[item.questionId]?.takeIf { item.questionId.isNotEmpty() }
                ?: answerKey[item.number.toString()]
            if (matched != null) item.copy(correctOption = matched) else item
        }
    }

    fun calculateScorecard(
        examTitle: String,
        items: List<ExamQuestionItem>,
        scheme: MarkingScheme
    ): ExamScorecard {
        val total = items.size
        val correct = items.count { it.outcome == QuestionOutcome.CORRECT }
        val wrong = items.count { it.outcome == QuestionOutcome.WRONG }
        val unattempted = items.count { it.outcome == QuestionOutcome.UNATTEMPTED }
        val keyMissing = items.count { it.outcome == QuestionOutcome.KEY_MISSING }
        val attempted = total - unattempted

        val positiveTotal = correct * scheme.positiveMarks
        val negativeDeduction = wrong * scheme.negativeMarks
        val netScore = positiveTotal - negativeDeduction
        val maxPossible = total * scheme.positiveMarks
        val percentage = if (maxPossible > 0.0) (netScore / maxPossible) * 100.0 else 0.0
        val gradedAttempted = correct + wrong
        val accuracy = if (gradedAttempted > 0) (correct.toDouble() / gradedAttempted) * 100.0 else 0.0

        val sectionSummaries = items
            .groupBy { it.section.ifBlank { "General" } }
            .map { (secName, secItems) ->
                val sTotal = secItems.size
                val sCorrect = secItems.count { it.outcome == QuestionOutcome.CORRECT }
                val sWrong = secItems.count { it.outcome == QuestionOutcome.WRONG }
                val sUnatt = secItems.count { it.outcome == QuestionOutcome.UNATTEMPTED }
                val sMiss = secItems.count { it.outcome == QuestionOutcome.KEY_MISSING }
                val sAtt = sTotal - sUnatt
                val sNet = sCorrect * scheme.positiveMarks - sWrong * scheme.negativeMarks
                val sMax = sTotal * scheme.positiveMarks
                val sGraded = sCorrect + sWrong
                val sAcc = if (sGraded > 0) (sCorrect.toDouble() / sGraded) * 100.0 else 0.0
                SectionScoreSummary(
                    sectionName = secName,
                    totalQuestions = sTotal,
                    attempted = sAtt,
                    correct = sCorrect,
                    wrong = sWrong,
                    unattempted = sUnatt,
                    keyMissing = sMiss,
                    netScore = sNet,
                    maxScore = sMax,
                    accuracyPercent = sAcc
                )
            }

        return ExamScorecard(
            examTitle = examTitle.ifBlank { "Estimated Exam Scorecard" },
            totalQuestions = total,
            attempted = attempted,
            unattempted = unattempted,
            correct = correct,
            wrong = wrong,
            keyMissing = keyMissing,
            positiveTotal = positiveTotal,
            negativeDeduction = negativeDeduction,
            netScore = netScore,
            maxPossibleScore = max(0.0, maxPossible),
            percentage = percentage,
            accuracyPercent = accuracy,
            sections = sectionSummaries,
            markingScheme = scheme
        )
    }

    private fun cleanOption(raw: String?): String? {
        if (raw == null) return null
        val t = raw.trim().uppercase()
        if (t.isEmpty() || t == "-" || t == "--" || t == "NA" || t == "N/A" || t == "NONE" || t == "UNATTEMPTED") {
            return null
        }
        return t
    }
}
