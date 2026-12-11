package com.example.examanalyzer

import java.util.Locale
import kotlin.math.abs

enum class QuestionOutcome {
    CORRECT,
    WRONG,
    UNATTEMPTED,
    BONUS,
    KEY_MISSING
}

data class CandidateExamDetails(
    val conductingBoard: String = "",
    val examName: String = "",
    val candidateName: String = "",
    val rollNumber: String = "",
    val applicationNumber: String = "",
    val subjectPaperBatch: String = "",
    val examDateTime: String = "",
    val examCentre: String = ""
) {
    val hasAnyMetadata: Boolean
        get() = listOf(
            conductingBoard,
            examName,
            candidateName,
            rollNumber,
            applicationNumber,
            subjectPaperBatch,
            examDateTime,
            examCentre
        ).any { it.isNotBlank() }

    /**
     * Fills blank fields in this instance from [fallback] without overwriting existing values.
     */
    fun mergeMissingFrom(fallback: CandidateExamDetails): CandidateExamDetails = CandidateExamDetails(
        conductingBoard = conductingBoard.ifBlank { fallback.conductingBoard },
        examName = examName.ifBlank { fallback.examName },
        candidateName = candidateName.ifBlank { fallback.candidateName },
        rollNumber = rollNumber.ifBlank { fallback.rollNumber },
        applicationNumber = applicationNumber.ifBlank { fallback.applicationNumber },
        subjectPaperBatch = subjectPaperBatch.ifBlank { fallback.subjectPaperBatch },
        examDateTime = examDateTime.ifBlank { fallback.examDateTime },
        examCentre = examCentre.ifBlank { fallback.examCentre }
    )
}

data class ExamQuestionItem(
    val number: Int,
    val questionId: String = "",
    val questionPreview: String = "",
    val section: String = "General",
    val chosenOption: String? = null,
    val correctOption: String? = null,
    val statusText: String = "",
    val optionIdMap: Map<String, String> = emptyMap()
) {
    val isBonusOrDropped: Boolean
        get() = isBonusToken(correctOption) || isBonusToken(statusText)

    val outcome: QuestionOutcome
        get() {
            if (isBonusOrDropped) {
                return QuestionOutcome.BONUS
            }
            val correct = correctOption?.trim()?.uppercase(Locale.US).orEmpty()
            if (correct.isEmpty() || isUnattemptedToken(correct)) {
                return QuestionOutcome.KEY_MISSING
            }
            val chosen = chosenOption?.trim()?.uppercase(Locale.US).orEmpty()
            if (isUnattemptedToken(chosen)) {
                return QuestionOutcome.UNATTEMPTED
            }
            val chosenNorm = normalizeOptionToken(optionIdMap[chosen] ?: chosen)
            val validCorrectTokens = parseOptionTokens(correct, optionIdMap)
            return if (chosenNorm.isNotEmpty() && chosenNorm in validCorrectTokens) {
                QuestionOutcome.CORRECT
            } else {
                QuestionOutcome.WRONG
            }
        }

    fun marksAwarded(scheme: MarkingScheme): Double = when (outcome) {
        QuestionOutcome.CORRECT, QuestionOutcome.BONUS -> scheme.positiveMarks
        QuestionOutcome.WRONG -> -scheme.negativeMarks
        QuestionOutcome.UNATTEMPTED, QuestionOutcome.KEY_MISSING -> 0.0
    }
}

enum class MarkingPreset(
    val label: String,
    val positiveMarks: Double,
    val negativeMarks: Double
) {
    STET_TET("STET / TET (+1 / 0)", 1.0, 0.0),
    UGC_NET("UGC NET (+2 / 0)", 2.0, 0.0),
    RRB("RRB (+1 / -0.33)", 1.0, 0.3333),
    SSC("SSC (+2 / -0.5)", 2.0, 0.5),
    JEE_NEET("JEE / NEET (+4 / -1)", 4.0, 1.0),
    UPSC("UPSC (+2 / -0.66)", 2.0, 0.6667),
    IBPS("IBPS (+1 / -0.25)", 1.0, 0.25),
    CUSTOM("Custom", 1.0, 0.25)
}

data class MarkingScheme(
    val preset: MarkingPreset = MarkingPreset.STET_TET,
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
    val bonus: Int = 0,
    val keyMissing: Int = 0,
    val netScore: Double,
    val maxScore: Double,
    val accuracyPercent: Double
)

data class ExamScorecard(
    val examTitle: String,
    val candidateDetails: CandidateExamDetails = CandidateExamDetails(),
    val totalQuestions: Int,
    val attempted: Int,
    val unattempted: Int,
    val correct: Int,
    val wrong: Int,
    val bonus: Int = 0,
    val keyMissing: Int = 0,
    val positiveTotal: Double,
    val negativeDeduction: Double,
    val netScore: Double,
    val maxPossibleScore: Double,
    val percentage: Double,
    val accuracyPercent: Double,
    val sections: List<SectionScoreSummary>,
    val markingScheme: MarkingScheme
)

data class ParsedResponseSheetResult(
    val questions: List<ExamQuestionItem>,
    val candidateDetails: CandidateExamDetails,
    val recommendedPreset: MarkingPreset?
)

fun isUnattemptedToken(raw: String?): Boolean {
    val t = raw?.trim()?.uppercase(Locale.US).orEmpty()
    return t.isEmpty() ||
        t == "-" ||
        t == "--" ||
        t == "---" ||
        t == "NA" ||
        t == "N/A" ||
        t == "NONE" ||
        t == "NIL" ||
        t == "BLANK" ||
        t == "UNATTEMPTED" ||
        t == "NOT ANSWERED" ||
        t == "NOT ATTEMPTED" ||
        t == "NOT VISITED"
}

fun isBonusToken(raw: String?): Boolean {
    val t = raw?.trim()?.uppercase(Locale.US).orEmpty()
    if (t.isEmpty()) return false
    return t == "*" ||
        t.contains("DROP") ||
        t.contains("BONUS") ||
        t.contains("CANCEL") ||
        t.contains("FULL MARK") ||
        t.contains("GRACE") ||
        t == "ALL" ||
        t == "ALL OPTIONS" ||
        t == "ALL CORRECT"
}

/**
 * Splits a potentially multi-correct answer string (e.g., "Option 3, Option 4", "1, 2", "A / C", "Option 1 & Option 2")
 * into normalized canonical tokens A..E, resolving NTA numeric option IDs when [optionIdMap] is provided.
 */
fun parseOptionTokens(raw: String, optionIdMap: Map<String, String> = emptyMap()): Set<String> {
    return raw.uppercase(Locale.US)
        .replace(" AND ", ",")
        .replace(" OR ", ",")
        .split(Regex("[,/|;&]+"))
        .map { tok ->
            val trimmed = tok.trim()
            val mapped = optionIdMap[trimmed] ?: trimmed
            normalizeOptionToken(mapped)
        }
        .filter { it.isNotEmpty() && !isUnattemptedToken(it) }
        .toSet()
}

/**
 * Normalizes equivalent option representations (e.g., "Option 1" / "1" / "A", "2" / "B", etc.)
 * so sheets using numeric choices and answer keys using A/B/C/D match accurately.
 */
fun normalizeOptionToken(raw: String): String {
    val cleaned = raw.trim()
        .uppercase(Locale.US)
        .replace(Regex("^(?:OPTION|OPT\\.?)\\s*"), "")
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

/** Formats marks cleanly (e.g. "105" for whole numbers, "104.5" or "104.33" for decimals). */
fun formatMarksCompact(value: Double): String {
    val roundedInt = value.toLong()
    return if (abs(value - roundedInt) < 0.005) {
        roundedInt.toString()
    } else if (abs(value * 10 - (value * 10).toLong()) < 0.05) {
        String.format(Locale.US, "%.1f", value)
    } else {
        String.format(Locale.US, "%.2f", value)
    }
}
