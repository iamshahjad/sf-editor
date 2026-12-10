package com.example.examanalyzer

enum class QuestionOutcome {
    CORRECT,
    WRONG,
    UNATTEMPTED,
    KEY_MISSING
}

data class ExamQuestionItem(
    val number: Int,
    val questionId: String = "",
    val section: String = "General",
    val chosenOption: String? = null,
    val correctOption: String? = null,
    val statusText: String = ""
) {
    val outcome: QuestionOutcome
        get() {
            val chosen = chosenOption?.trim()?.uppercase().orEmpty()
            val correct = correctOption?.trim()?.uppercase().orEmpty()
            if (chosen.isEmpty() || chosen == "-" || chosen == "NA" || chosen == "NONE" || chosen == "UNATTEMPTED") {
                return QuestionOutcome.UNATTEMPTED
            }
            if (correct.isEmpty() || correct == "-") {
                return QuestionOutcome.KEY_MISSING
            }
            return if (normalizeOptionToken(chosen) == normalizeOptionToken(correct)) {
                QuestionOutcome.CORRECT
            } else {
                QuestionOutcome.WRONG
            }
        }
}

enum class MarkingPreset(
    val label: String,
    val positiveMarks: Double,
    val negativeMarks: Double
) {
    SSC_STANDARD("SSC / Standard (+2 / -0.5)", 2.0, 0.5),
    JEE_NEET("JEE / NEET (+4 / -1)", 4.0, 1.0),
    BANK_RRB("Banking / RRB (+1 / -0.25)", 1.0, 0.25),
    UPSC_PRELIMS("UPSC Prelims (+2 / -0.66)", 2.0, 0.6667),
    NO_NEGATIVE("No Negative (+1 / 0)", 1.0, 0.0),
    CUSTOM("Custom Scheme", 1.0, 0.25)
}

data class MarkingScheme(
    val preset: MarkingPreset = MarkingPreset.SSC_STANDARD,
    val positiveMarks: Double = preset.positiveMarks,
    val negativeMarks: Double = preset.negativeMarks
)

data class SectionScoreSummary(
    val sectionName: String,
    val totalQuestions: Int,
    val attempted: Int,
    val correct: Int,
    val wrong: Int,
    val unattempted: Int,
    val keyMissing: Int,
    val netScore: Double,
    val maxScore: Double,
    val accuracyPercent: Double
)

data class ExamScorecard(
    val examTitle: String,
    val totalQuestions: Int,
    val attempted: Int,
    val unattempted: Int,
    val correct: Int,
    val wrong: Int,
    val keyMissing: Int,
    val positiveTotal: Double,
    val negativeDeduction: Double,
    val netScore: Double,
    val maxPossibleScore: Double,
    val percentage: Double,
    val accuracyPercent: Double,
    val sections: List<SectionScoreSummary>,
    val markingScheme: MarkingScheme
)

/**
 * Normalizes equivalent option representations (e.g., "Option 1" / "1" / "A", "2" / "B", etc.)
 * so sheets using numeric choices and answer keys using A/B/C/D match accurately.
 */
fun normalizeOptionToken(raw: String): String {
    val cleaned = raw.trim()
        .uppercase()
        .removePrefix("OPTION")
        .removePrefix("OPT")
        .removePrefix("(")
        .removeSuffix(")")
        .trim()
    return when (cleaned) {
        "1", "A" -> "A"
        "2", "B" -> "B"
        "3", "C" -> "C"
        "4", "D" -> "D"
        "5", "E" -> "E"
        else -> cleaned
    }
}
