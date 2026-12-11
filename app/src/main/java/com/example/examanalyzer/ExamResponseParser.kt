package com.example.examanalyzer

import java.util.Locale
import kotlin.math.max

/**
 * 100% Offline deterministic parser and scoring engine for competitive exam response sheets.
 * Supports:
 * 1. BSEB STET / L&T EduTech multi-page tabular PDFs (with watermark stripping, cross-page stitching,
 *    multi-correct answers, Drop/Bonus detection, and section-prefix grouping like Hist / AT / OS).
 * 2. TCS iON / NTA UGC NET / RRB / SSC / GATE HTML & PDF response sheets.
 * 3. Line-by-line response sheets and separate Official Answer Key PDF/HTML/TXT/CSV files.
 */
object ExamResponseParser {

    // Known metadata keys to stop multi-column same-line captures cleanly
    private val nextMetadataLabelStop =
        """(?=\s+(?:Roll\s*No|Roll\s*Number|Application\s*(?:No|Number|ID)|Registration\s*(?:No|Number)|Reg\.?\s*No|Candidate(?:'s)?\s*Name|Participant\s*(?:Name|ID)|Subject|Paper|Shift|Batch|Exam\s*(?:Date|Time|Centre|Center|Name)|Test\s*(?:Date|Time|Centre|Center|Name)|Venue|Centre\s*Name|Center\s*Name|City|Date\s*of\s*Exam|Exam\s*Timing)\s*[:\-]|$)"""

    private val sectionHeaderRegex = Regex(
        pattern = """(?i)^(?:section|subject|part|module)\s*(?:name)?\s*[:\-–]\s*(.+)$"""
    )

    private val questionStartRegex = Regex(
        pattern = """(?i)^(?:Q\.?\s*(?:No\.?)?\s*|Question\s*(?:No\.?|Number|#)?\s*[:\-]?\s*)(\d{1,4})(?:[\.\)\:\-\s]|$)"""
    )

    private val questionCodeLabelRegex = Regex(
        pattern = """(?i)(?:Question\s*(?:ID|Code|No\.?\s*Code)|Q\.?\s*(?:ID|Code))\s*[:\-=|]\s*([A-Za-z0-9_\-/]+)"""
    )

    // Embedded BSEB STET / CBT question codes like "Hist_Q1", "Hist-102", "AT_15", "OS_24", "Hist101"
    private val embeddedCodeRegex = Regex(
        pattern = """\b((?:Hist|HIS|AT|AOT|OS|OTH|Geo|Pol|PS|Eco|Phy|Chem|Bio|Math|Maths|Eng|Hin|CS|Comp|Com|Soc|Psy|Sans|Urdu|Sci|SST|P1|P2)[_\-/]?(?:Q)?\d{1,5})\b""",
        option = RegexOption.IGNORE_CASE
    )

    private val statusRegex = Regex(
        pattern = """(?i)Status\s*(?:[:\-=]\s*\|?|\|)\s*(Answered|Not\s*Answered|Marked\s*For\s*Review|Not\s*Visited|Unattempted|Dropped|Drop|Bonus)"""
    )

    private val optionValuePattern =
        """(?:(?:Option|Opt\.?)\s*[A-Ea-e1-5](?:\s*(?:,|/|&|\band\b|\bor\b)\s*(?:Option|Opt\.?)?\s*[A-Ea-e1-5])*|[A-Ea-e1-5](?:\s*(?:,|/|&|\band\b|\bor\b)\s*[A-Ea-e1-5])*|Drop(?:ped)?|Bonus|Cancelled|Full\s*Marks|Grace|All(?:\s*Options)?|None|N/?A|Unattempted|Not\s*Answered|Not\s*Attempted|--|-)"""

    private val chosenOptionRegex = Regex(
        pattern = """(?i)(?:Selected\s*(?:Answer|Option)|Chosen\s*(?:Option|Answer)|Candidate(?:'s)?\s*(?:Response|Answer|Option)|Your\s*(?:Answer|Option|Response)|Marked\s*(?:Option|Answer))\s*(?:[:\-=]\s*\|?|\|)\s*($optionValuePattern)"""
    )

    private val chosenLabelOnlyRegex = Regex(
        pattern = """(?i)^(?:Selected\s*(?:Answer|Option)|Chosen\s*(?:Option|Answer)|Candidate(?:'s)?\s*(?:Response|Answer|Option)|Your\s*(?:Answer|Option|Response)|Marked\s*(?:Option|Answer))\s*[:\-=|]?$"""
    )

    private val correctOptionRegex = Regex(
        pattern = """(?i)(?:Correct\s*(?:Answer|Option)|Right\s*(?:Option|Answer)|Official\s*(?:Key|Answer|Option)|Answer\s*Key|Final\s*(?:Key|Answer)|Ans(?:wer)?)\s*(?:[:\-=]\s*\|?|\|)\s*($optionValuePattern)"""
    )

    private val correctLabelOnlyRegex = Regex(
        pattern = """(?i)^(?:Correct\s*(?:Answer|Option)|Right\s*(?:Option|Answer)|Official\s*(?:Key|Answer|Option)|Answer\s*Key|Final\s*(?:Key|Answer))\s*[:\-=|]?$"""
    )

    private val standaloneOptionValueRegex = Regex(
        pattern = """(?i)^($optionValuePattern)$"""
    )

    // Compact single-line format: "Q1: B / A" or "1) A | B" or "1. Option 2 / Option 3, Option 4"
    private val compactPairRegex = Regex(
        pattern = """(?i)^(?:Q\.?\s*)?(\d{1,4})[\.\)\:\-\s]+((?:Option\s*)?[A-Ea-e1-5]|-|--|NA|NONE)\s*[/|;\t]+\s*($optionValuePattern)$"""
    )

    // Single response per line (for matching with a separate Answer Key): "Q1: B", "1. Option 2", "12 - -"
    private val singleChoiceLineRegex = Regex(
        pattern = """(?i)^(?:Q\.?\s*)?(\d{1,4})[\.\)\:\-\s]+(?:Option\s*)?([A-Ea-e1-5]|-|--|NA|NONE|UNATTEMPTED)$"""
    )

    // Key-value answer key pair (supports multi-correct & Drop/Bonus): "1: A", "Q12 - Option 3, Option 4", "6306801234: Drop"
    private val answerKeyLineRegex = Regex(
        pattern = """(?i)(?:^|\s)(?:Q\.?\s*(?:No\.?)?\s*)?([A-Za-z0-9_\-]{1,16})\s*[\.\)\:\-=\t|]+\s*($optionValuePattern)(?=\s*(?:\||$))"""
    )

    private val pageFooterNoiseRegex = Regex(
        pattern = """(?i)^(?:page\s*\d+(?:\s*(?:of|/)\s*\d+)?|\d+\s*/\s*\d+|https?://\S+|www\.\S+|printed\s*on\b.*|generated\s*on\b.*|confidential)$"""
    )

    private val optionListLineRegex = Regex(
        pattern = """(?i)^(?:(?:Option|Opt\.?)\s*[1-5A-E]|[A-E]\s*[\.\)]|[1-5]\s*[\.\)])\s+.+"""
    )

    private val sectionPrefixMap = mapOf(
        "HIST" to "History",
        "HIS" to "History",
        "AT" to "Art of Teaching",
        "AOT" to "Art of Teaching",
        "OS" to "Other Skills",
        "OTH" to "Other Skills",
        "GEO" to "Geography",
        "POL" to "Political Science",
        "PS" to "Political Science",
        "ECO" to "Economics",
        "PHY" to "Physics",
        "CHEM" to "Chemistry",
        "BIO" to "Biology",
        "MATH" to "Mathematics",
        "MATHS" to "Mathematics",
        "ENG" to "English",
        "HIN" to "Hindi",
        "CS" to "Computer Science",
        "COMP" to "Computer Science",
        "COM" to "Commerce",
        "SOC" to "Sociology",
        "PSY" to "Psychology",
        "SANS" to "Sanskrit",
        "URDU" to "Urdu",
        "SCI" to "Science",
        "SST" to "Social Science",
        "P1" to "Paper 1",
        "P2" to "Paper 2"
    )

    fun stripHtmlToPlainText(rawHtml: String): String {
        return rawHtml
            .replace(Regex("(?is)<script.*?</script>"), " ")
            .replace(Regex("(?is)<style.*?</style>"), " ")
            .replace(Regex("(?i)<(?:br|p|div|tr|li|h[1-6])[^>]*>"), "\n")
            .replace(Regex("(?i)</(?:td|th)>"), " : ")
            .replace(Regex("<[^>]+>"), " ")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace(Regex("[ \\t]+"), " ")
            .replace(Regex("\\n{2,}"), "\n")
            .trim()
    }

    /**
     * Full parsing entry point returning questions, extracted Candidate & Exam Details,
     * and the auto-detected Marking Preset (e.g., STET / TET (+1 / 0)).
     */
    fun parseResponseSheetFull(rawText: String): ParsedResponseSheetResult {
        val plainText = if (rawText.contains("<html", ignoreCase = true) || rawText.contains("<table", ignoreCase = true)) {
            stripHtmlToPlainText(rawText)
        } else {
            rawText
        }

        val initialMeta = extractMetadata(plainText)
        val denoisedText = stripWatermarksAndNoise(plainText, initialMeta)
        val refinedMeta = initialMeta.mergeMissingFrom(extractMetadata(denoisedText))
        val questions = parseQuestionsFromDenoisedText(denoisedText)
        val recommendedPreset = detectRecommendedPreset(plainText, refinedMeta)

        return ParsedResponseSheetResult(
            questions = questions,
            candidateDetails = refinedMeta,
            recommendedPreset = recommendedPreset
        )
    }

    fun parseResponseSheetText(rawText: String): List<ExamQuestionItem> =
        parseResponseSheetFull(rawText).questions

    /**
     * Detects and strips repeated diagonal watermark tokens (e.g. BS26332513, 8526332513, B526332513),
     * OCR-confused variants of the Application ID / Roll No., fragmented numeric watermark artifacts,
     * and repeated page footers so they never corrupt question numbers, answers, or candidate details.
     */
    fun stripWatermarksAndNoise(
        rawText: String,
        metadata: CandidateExamDetails = CandidateExamDetails()
    ): String {
        val normalized = rawText
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .replace("\u000C", "\n") // strip PDF form-feed page breaks for seamless cross-page stitching

        val rawLines = normalized.lines()

        // 1. Count alphanumeric ID-like tokens (length 6..18 with digits) to spot repeated diagonal watermarks
        val tokenCounts = HashMap<String, Int>()
        val idTokenRegex = Regex("""\b[A-Za-z0-9]{6,18}\b""")
        for (line in rawLines) {
            idTokenRegex.findAll(line).forEach { m ->
                val tok = m.value
                if (tok.any(Char::isDigit)) {
                    val key = tok.uppercase(Locale.US)
                    tokenCounts[key] = (tokenCounts[key] ?: 0) + 1
                }
            }
        }

        // Seed watermark signatures from high-frequency tokens (>= 4 occurrences) + known App ID / Roll No
        val watermarkSignatures = LinkedHashSet<String>()
        tokenCounts.forEach { (tok, count) ->
            if (count >= 4) {
                watermarkSignatures.add(tok)
            }
        }
        val appIdClean = metadata.applicationNumber.replace(Regex("[^A-Za-z0-9]"), "").uppercase(Locale.US)
        val rollClean = metadata.rollNumber.replace(Regex("[^A-Za-z0-9]"), "").uppercase(Locale.US)
        if (appIdClean.length >= 6 && (tokenCounts[appIdClean] ?: 0) >= 3) {
            watermarkSignatures.add(appIdClean)
        }
        if (rollClean.length >= 6 && (tokenCounts[rollClean] ?: 0) >= 4) {
            watermarkSignatures.add(rollClean)
        }

        // Build OCR-confused skeleton set (B<->8, S<->5, O<->0, I/L<->1, Z<->2, G<->6)
        val watermarkSkeletons = watermarkSignatures.map { ocrSkeleton(it) }.toSet()

        // Also detect repeated boilerplate lines (>= 4 identical occurrences across pages)
        val lineCounts = HashMap<String, Int>()
        for (l in rawLines) {
            val trimmed = l.trim()
            if (trimmed.length in 3..80 && !trimmed.contains("Option", ignoreCase = true) &&
                !trimmed.contains("Answer", ignoreCase = true) && !trimmed.contains("Status", ignoreCase = true)
            ) {
                lineCounts[trimmed] = (lineCounts[trimmed] ?: 0) + 1
            }
        }
        val repeatedNoiseLines = lineCounts.filterValues { it >= 4 }.keys

        val cleanedLines = ArrayList<String>(rawLines.size)
        for ((lineIdx, originalLine) in rawLines.withIndex()) {
            var line = originalLine.trim()
            if (line.isEmpty()) continue

            // Always preserve top header metadata lines from aggressive stripping except inline watermark echoes
            val isHeaderZone = lineIdx < 35 && !questionStartRegex.containsMatchIn(line)

            if (!isHeaderZone && pageFooterNoiseRegex.matches(line)) continue
            if (!isHeaderZone && line in repeatedNoiseLines) continue

            // Check if entire line is a spaced or fragmented watermark (e.g., "B S 2 6 3 3 2 5 1 3" or "BS26332513")
            val squashed = line.replace(Regex("[^A-Za-z0-9]"), "").uppercase(Locale.US)
            if (!isHeaderZone && squashed.length >= 4 && watermarkSkeletons.isNotEmpty()) {
                val sk = ocrSkeleton(squashed)
                if (watermarkSkeletons.any { wm -> sk == wm || (sk.length >= 5 && wm.contains(sk)) || (wm.length >= 6 && sk.contains(wm) && line.length <= wm.length + 6) }) {
                    continue
                }
            }

            // Strip inline occurrences of watermark tokens & their OCR-confused lookalikes (e.g. BS26332513 / 8526332513 / B526332513)
            if (!isHeaderZone && watermarkSkeletons.isNotEmpty()) {
                line = idTokenRegex.replace(line) { match ->
                    val tok = match.value
                    val sk = ocrSkeleton(tok.uppercase(Locale.US))
                    if (tok.any(Char::isDigit) && sk in watermarkSkeletons) "" else tok
                }
            }

            line = line.replace(Regex("[ \\t]{2,}"), " ").trim()
            if (line.isNotEmpty()) {
                cleanedLines.add(line)
            }
        }

        return cleanedLines.joinToString("\n")
    }

    private fun ocrSkeleton(token: String): String {
        val sb = StringBuilder(token.length)
        for (ch in token) {
            sb.append(
                when (ch) {
                    'B', '8' -> '8'
                    'S', '5' -> '5'
                    'O', 'Q', 'D', '0' -> '0'
                    'I', 'L', '1' -> '1'
                    'Z', '2' -> '2'
                    'G', '6' -> '6'
                    else -> ch
                }
            )
        }
        return sb.toString()
    }

    /**
     * Extracts Candidate and Exam Metadata from header blocks of BSEB STET, L&T EduTech,
     * TCS iON, NTA UGC NET, RRB, SSC, and general CBT response sheets / answer keys.
     */
    fun extractMetadata(rawText: String): CandidateExamDetails {
        val plain = if (rawText.contains("<html", ignoreCase = true) || rawText.contains("<table", ignoreCase = true)) {
            stripHtmlToPlainText(rawText)
        } else {
            rawText
        }

        val lines = plain.replace("\r\n", "\n")
            .replace("\r", "\n")
            .replace("\u000C", "\n")
            .lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        // Metadata almost always appears before Question No. 1 (scan up to first 90 lines)
        val firstQIdx = lines.indexOfFirst { questionStartRegex.containsMatchIn(it) }
        val headerLimit = if (firstQIdx in 1..120) firstQIdx else minOf(lines.size, 90)
        val headerLines = lines.take(headerLimit)
        val headerText = headerLines.joinToString("\n")

        fun findField(vararg labels: String): String {
            val labelGroup = labels.joinToString("|")
            val inlineRegex = Regex(
                """(?i)(?:^|[\|\t]|\s{2,})(?:$labelGroup)\s*[:\-–=]\s*([^\n\|]+?)$nextMetadataLabelStop"""
            )
            for (i in headerLines.indices) {
                val line = headerLines[i]
                val m = inlineRegex.find(line)
                if (m != null) {
                    val v = cleanMetaValue(m.groupValues[1])
                    if (v.isNotEmpty()) return v
                }
                // Check label-only line with value on the next line (common in tabular PDFs)
                val labelOnly = Regex("""(?i)^(?:$labelGroup)\s*[:\-–=]?$""")
                if (labelOnly.matches(line) && i + 1 < headerLines.size) {
                    val next = cleanMetaValue(headerLines[i + 1])
                    if (next.isNotEmpty() && !next.endsWith(":")) return next
                }
            }
            return ""
        }

        var board = findField("Conducting\\s*Board", "Examining\\s*Body", "Board", "Organization", "Authority")
        if (board.isBlank()) {
            board = detectKnownBoard(headerText)
        }

        var examName = findField("Exam\\s*Name", "Examination\\s*Name", "Examination", "Test\\s*Name", "Assessment\\s*Name", "Name\\s*of\\s*Exam")
        if (examName.isBlank()) {
            examName = headerLines.firstOrNull { l ->
                l.length in 8..110 && (
                    l.contains("Teacher Eligibility Test", ignoreCase = true) ||
                        l.contains("STET", ignoreCase = true) ||
                        l.contains("UGC NET", ignoreCase = true) ||
                        l.contains("UGC-NET", ignoreCase = true) ||
                        l.contains("Combined Graduate", ignoreCase = true) ||
                        l.contains("Recruitment Examination", ignoreCase = true) ||
                        l.contains("Entrance Examination", ignoreCase = true) ||
                        l.contains("Eligibility Test", ignoreCase = true)
                    ) && !l.contains("Candidate", ignoreCase = true)
            }?.let { cleanMetaValue(it) }.orEmpty()
        }

        val candidateName = findField(
            "Candidate(?:'s)?\\s*Name",
            "Participant\\s*Name",
            "Name\\s*of\\s*(?:the\\s*)?Candidate",
            "Applicant\\s*Name",
            "Student\\s*Name"
        )

        val rollNo = findField(
            "Roll\\s*No\\.?",
            "Roll\\s*Number",
            "Hall\\s*Ticket\\s*(?:No\\.?|Number)",
            "Admit\\s*Card\\s*(?:No\\.?|Number)",
            "Participant\\s*ID"
        )

        val appNo = findField(
            "Application\\s*No\\.?",
            "Application\\s*Number",
            "Application\\s*ID",
            "Registration\\s*No\\.?",
            "Registration\\s*Number",
            "Reg\\.?\\s*No\\.?",
            "User\\s*ID"
        )

        val subject = findField("Subject\\s*/\\s*Paper", "Subject\\s*Name", "Subject", "Test\\s*Subject", "Paper\\s*Name", "Paper", "Module\\s*Name")
        val shiftOrBatch = findField("Shift\\s*/\\s*Batch", "Exam\\s*Shift", "Exam\\s*Batch", "Shift", "Batch")
        val subjectBatchCombined = when {
            subject.isNotBlank() && shiftOrBatch.isNotBlank() && !subject.contains(shiftOrBatch, ignoreCase = true) ->
                "$subject • $shiftOrBatch"
            subject.isNotBlank() -> subject
            else -> shiftOrBatch
        }

        val examDate = findField("Exam\\s*Date\\s*&\\s*Time", "Test\\s*Date\\s*&\\s*Time", "Exam\\s*Date", "Test\\s*Date", "Date\\s*of\\s*Exam", "Date")
        val examTime = findField("Exam\\s*Time", "Test\\s*Time", "Exam\\s*Timing", "Shift\\s*Timing", "Time")
        val examDateTimeCombined = when {
            examDate.isNotBlank() && examTime.isNotBlank() && !examDate.contains(examTime, ignoreCase = true) ->
                "$examDate • $examTime"
            examDate.isNotBlank() -> examDate
            else -> examTime
        }

        val centre = findField(
            "Exam\\s*Cent(?:re|er)\\s*(?:Name)?",
            "Test\\s*Cent(?:re|er)\\s*(?:Name)?",
            "Cent(?:re|er)\\s*Name",
            "Venue\\s*(?:Name)?",
            "Examination\\s*Cent(?:re|er)"
        )
        val city = findField("Exam\\s*City", "Cent(?:re|er)\\s*City", "City")
        val centreCombined = when {
            centre.isNotBlank() && city.isNotBlank() && !centre.contains(city, ignoreCase = true) -> "$centre, $city"
            centre.isNotBlank() -> centre
            else -> city
        }

        return CandidateExamDetails(
            conductingBoard = board,
            examName = examName,
            candidateName = candidateName,
            rollNumber = rollNo,
            applicationNumber = appNo,
            subjectPaperBatch = subjectBatchCombined,
            examDateTime = examDateTimeCombined,
            examCentre = centreCombined
        )
    }

    private fun detectKnownBoard(text: String): String = when {
        text.contains("Bihar School Examination Board", ignoreCase = true) ||
            text.contains("BSEB", ignoreCase = true) -> "Bihar School Examination Board (BSEB)"
        text.contains("National Testing Agency", ignoreCase = true) ||
            Regex("""\bNTA\b""").containsMatchIn(text) -> "National Testing Agency (NTA)"
        text.contains("Railway Recruitment Board", ignoreCase = true) ||
            Regex("""\bRRB\b""").containsMatchIn(text) -> "Railway Recruitment Board (RRB)"
        text.contains("Staff Selection Commission", ignoreCase = true) ||
            Regex("""\bSSC\b""").containsMatchIn(text) -> "Staff Selection Commission (SSC)"
        text.contains("Union Public Service Commission", ignoreCase = true) ||
            Regex("""\bUPSC\b""").containsMatchIn(text) -> "Union Public Service Commission (UPSC)"
        text.contains("Institute of Banking Personnel", ignoreCase = true) ||
            Regex("""\bIBPS\b""").containsMatchIn(text) -> "IBPS"
        text.contains("Central Board of Secondary Education", ignoreCase = true) ||
            Regex("""\bCBSE\b""").containsMatchIn(text) -> "Central Board of Secondary Education (CBSE)"
        else -> ""
    }

    fun detectRecommendedPreset(rawText: String, details: CandidateExamDetails): MarkingPreset? {
        val sample = buildString {
            append(details.conductingBoard).append(' ')
            append(details.examName).append(' ')
            append(details.subjectPaperBatch).append(' ')
            append(rawText.take(1200))
        }.uppercase(Locale.US)

        return when {
            sample.contains("STET") || Regex("""\b(?:C|B|UP|HT|R)?TET\b""").containsMatchIn(sample) ||
                sample.contains("TEACHER ELIGIBILITY TEST") -> MarkingPreset.STET_TET
            sample.contains("UGC NET") || sample.contains("UGC-NET") || sample.contains("CSIR NET") -> MarkingPreset.UGC_NET
            Regex("""\bRRB\b""").containsMatchIn(sample) || sample.contains("RAILWAY RECRUITMENT") -> MarkingPreset.RRB
            Regex("""\bSSC\b""").containsMatchIn(sample) || sample.contains("STAFF SELECTION") -> MarkingPreset.SSC
            Regex("""\b(?:JEE|NEET)\b""").containsMatchIn(sample) -> MarkingPreset.JEE_NEET
            Regex("""\bUPSC\b""").containsMatchIn(sample) -> MarkingPreset.UPSC
            Regex("""\bIBPS\b""").containsMatchIn(sample) || sample.contains("BANKING PERSONNEL") -> MarkingPreset.IBPS
            else -> null
        }
    }

    private fun parseQuestionsFromDenoisedText(denoisedText: String): List<ExamQuestionItem> {
        val lines = denoisedText
            .lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        val items = mutableListOf<ExamQuestionItem>()
        var currentSection = "General"
        var activeNumber: Int? = null
        var activeQId = ""
        var activePreviewParts = ArrayList<String>()
        var activeStatus = ""
        var activeChosen: String? = null
        var activeCorrect: String? = null
        var sawOptionOrAnswerInActive = false

        // Tracks tabular cells where label ("Selected Answer :") and value ("Option 2") land on consecutive lines
        var pendingLabel: PendingAnswerField = PendingAnswerField.NONE

        fun inferSectionFromCode(code: String): String? {
            if (code.isBlank()) return null
            val prefix = code.takeWhile { it.isLetter() }.uppercase(Locale.US)
            return sectionPrefixMap[prefix]
        }

        fun flushActive() {
            val num = activeNumber ?: return
            val hasData = activeChosen != null ||
                activeCorrect != null ||
                activeQId.isNotEmpty() ||
                activeStatus.isNotEmpty() ||
                activePreviewParts.isNotEmpty()

            if (hasData) {
                val finalChosen = if (activeStatus.contains("Not Answered", true) || activeStatus.contains("Unattempted", true)) {
                    null
                } else {
                    cleanOptionDisplay(activeChosen)
                }
                val finalCorrect = cleanCorrectDisplay(activeCorrect)
                val resolvedSection = inferSectionFromCode(activeQId) ?: currentSection
                val preview = activePreviewParts
                    .joinToString(" ")
                    .replace(Regex("\\s+"), " ")
                    .trim()
                    .take(140)

                items.add(
                    ExamQuestionItem(
                        number = num,
                        questionId = activeQId,
                        questionPreview = preview,
                        section = resolvedSection,
                        chosenOption = finalChosen,
                        correctOption = finalCorrect,
                        statusText = activeStatus
                    )
                )
            }
            activeNumber = null
            activeQId = ""
            activePreviewParts = ArrayList()
            activeStatus = ""
            activeChosen = null
            activeCorrect = null
            sawOptionOrAnswerInActive = false
            pendingLabel = PendingAnswerField.NONE
        }

        for (line in lines) {
            // 0. If previous line was a bare "Selected Answer :" or "Correct Answer :" label, consume next value line
            if (pendingLabel != PendingAnswerField.NONE) {
                val standalone = standaloneOptionValueRegex.find(line)
                if (standalone != null) {
                    if (activeNumber == null) activeNumber = items.size + 1
                    val captured = standalone.groupValues[1].trim()
                    when (pendingLabel) {
                        PendingAnswerField.CHOSEN -> activeChosen = captured
                        PendingAnswerField.CORRECT -> activeCorrect = captured
                        PendingAnswerField.NONE -> Unit
                    }
                    sawOptionOrAnswerInActive = true
                    pendingLabel = PendingAnswerField.NONE
                    continue
                } else {
                    pendingLabel = PendingAnswerField.NONE
                }
            }

            // 1. Section Header detection
            val secMatch = sectionHeaderRegex.find(line)
            if (secMatch != null &&
                !line.contains("Chosen Option", true) &&
                !line.contains("Selected Answer", true) &&
                !line.contains("Question ID", true) &&
                !line.contains("Question No", true)
            ) {
                val secName = secMatch.groupValues[1].trim().trimEnd('|', ' ').take(48)
                if (secName.length >= 2 && !secName.all(Char::isDigit)) {
                    flushActive()
                    currentSection = secName
                    continue
                }
            }

            // 2. Compact single-line pair: "Q1: B / A" or "1) Option 2 | Option 3, Option 4"
            val pairMatch = compactPairRegex.find(line)
            if (pairMatch != null) {
                flushActive()
                val num = pairMatch.groupValues[1].toIntOrNull() ?: continue
                items.add(
                    ExamQuestionItem(
                        number = num,
                        section = currentSection,
                        chosenOption = cleanOptionDisplay(pairMatch.groupValues[2]),
                        correctOption = cleanCorrectDisplay(pairMatch.groupValues[3])
                    )
                )
                continue
            }

            // 3. Single choice line (to pair with external answer key): "Q1: B" or "1. -"
            val singleMatch = singleChoiceLineRegex.find(line)
            if (singleMatch != null && activeNumber == null) {
                val num = singleMatch.groupValues[1].toIntOrNull() ?: continue
                items.add(
                    ExamQuestionItem(
                        number = num,
                        section = currentSection,
                        chosenOption = cleanOptionDisplay(singleMatch.groupValues[2]),
                        correctOption = null
                    )
                )
                continue
            }

            // 4. Multi-line / Cross-page block start: "Question No. 12 ...", "Q.12 ..."
            val qStart = questionStartRegex.find(line)
            if (qStart != null) {
                val nextNum = qStart.groupValues[1].toIntOrNull()
                if (nextNum != null) {
                    if (activeNumber != null && activeNumber != nextNum) {
                        flushActive()
                    }
                    activeNumber = nextNum
                    // Extract any trailing question code or question preview text on the same line
                    val remainder = line.substring(qStart.range.last + 1).trim().trimStart(':', '-', ')', '.', '|').trim()
                    if (remainder.isNotEmpty()) {
                        embeddedCodeRegex.find(remainder)?.let { cm ->
                            if (activeQId.isEmpty()) activeQId = cm.groupValues[1].trim()
                        }
                        if (!chosenOptionRegex.containsMatchIn(remainder) &&
                            !correctOptionRegex.containsMatchIn(remainder) &&
                            !questionCodeLabelRegex.containsMatchIn(remainder) &&
                            !statusRegex.containsMatchIn(remainder)
                        ) {
                            val cleanStem = remainder.replace(embeddedCodeRegex, "").trim(' ', '-', ':', '|', '[', ']')
                            if (cleanStem.length >= 6) activePreviewParts.add(cleanStem)
                        }
                    }
                }
            }

            // 5. Extract structured fields from the current line (works across page splits!)
            var matchedStructuredField = false

            questionCodeLabelRegex.find(line)?.let { m ->
                if (activeNumber == null) activeNumber = items.size + 1
                activeQId = m.groupValues[1].trim()
                matchedStructuredField = true
            }
            if (activeNumber != null && activeQId.isEmpty()) {
                embeddedCodeRegex.find(line)?.let { cm ->
                    activeQId = cm.groupValues[1].trim()
                }
            }

            statusRegex.find(line)?.let { m ->
                if (activeNumber == null) activeNumber = items.size + 1
                activeStatus = m.groupValues[1].trim()
                sawOptionOrAnswerInActive = true
                matchedStructuredField = true
            }

            val chosenMatch = chosenOptionRegex.find(line)
            if (chosenMatch != null) {
                if (activeNumber == null) activeNumber = items.size + 1
                activeChosen = chosenMatch.groupValues[1].trim()
                sawOptionOrAnswerInActive = true
                matchedStructuredField = true
            } else if (chosenLabelOnlyRegex.matches(line)) {
                if (activeNumber == null) activeNumber = items.size + 1
                pendingLabel = PendingAnswerField.CHOSEN
                sawOptionOrAnswerInActive = true
                matchedStructuredField = true
            }

            val correctMatch = correctOptionRegex.find(line)
            if (correctMatch != null) {
                if (activeNumber == null) activeNumber = items.size + 1
                activeCorrect = correctMatch.groupValues[1].trim()
                sawOptionOrAnswerInActive = true
                matchedStructuredField = true
            } else if (correctLabelOnlyRegex.matches(line)) {
                if (activeNumber == null) activeNumber = items.size + 1
                pendingLabel = PendingAnswerField.CORRECT
                sawOptionOrAnswerInActive = true
                matchedStructuredField = true
            }

            // 6. Capture concise question preview stem lines (before options/answers start)
            if (!matchedStructuredField && activeNumber != null && qStart == null && !sawOptionOrAnswerInActive) {
                if (optionListLineRegex.matches(line)) {
                    sawOptionOrAnswerInActive = true
                } else if (activePreviewParts.sumOf { it.length } < 130 && line.length >= 4) {
                    val cleanStem = line.replace(embeddedCodeRegex, "").trim(' ', '-', ':', '|')
                    if (cleanStem.length >= 4) {
                        activePreviewParts.add(cleanStem)
                    }
                }
            }
        }
        flushActive()

        // Deduplicate by question number (merging cross-page fragments cleanly) and sort
        return items
            .groupBy { it.number }
            .values
            .map { group ->
                if (group.size == 1) {
                    group.first()
                } else {
                    val primary = group.maxByOrNull {
                        (if (it.chosenOption != null) 2 else 0) +
                            (if (it.correctOption != null) 2 else 0) +
                            (if (it.questionId.isNotEmpty()) 1 else 0) +
                            (if (it.questionPreview.isNotEmpty()) 1 else 0)
                    } ?: group.first()
                    primary.copy(
                        questionId = primary.questionId.ifBlank { group.firstNotNullOfOrNull { it.questionId.takeIf(String::isNotBlank) }.orEmpty() },
                        questionPreview = primary.questionPreview.ifBlank { group.firstNotNullOfOrNull { it.questionPreview.takeIf(String::isNotBlank) }.orEmpty() },
                        chosenOption = primary.chosenOption ?: group.firstNotNullOfOrNull { it.chosenOption },
                        correctOption = primary.correctOption ?: group.firstNotNullOfOrNull { it.correctOption },
                        statusText = primary.statusText.ifBlank { group.firstNotNullOfOrNull { it.statusText.takeIf(String::isNotBlank) }.orEmpty() }
                    )
                }
            }
            .sortedBy { it.number }
    }

    /**
     * Parses an official answer key PDF/HTML/TXT/CSV into a map of key (Question Number or Question Code/ID) -> Option(s) or Drop/Bonus.
     */
    fun parseAnswerKeyText(rawKeyText: String): Map<String, String> {
        val plain = if (rawKeyText.contains("<html", ignoreCase = true) || rawKeyText.contains("<table", ignoreCase = true)) {
            stripHtmlToPlainText(rawKeyText)
        } else {
            rawKeyText
        }
        val map = LinkedHashMap<String, String>()
        val lines = plain.replace("\r\n", "\n").lines().map { it.trim() }.filter { it.isNotEmpty() }
        for (line in lines) {
            // Also support "Question No. 5 | Correct Answer: Option 3, Option 4"
            val qStart = questionStartRegex.find(line)
            val corr = correctOptionRegex.find(line)
            if (qStart != null && corr != null) {
                val num = qStart.groupValues[1].trim()
                val ans = cleanCorrectDisplay(corr.groupValues[1]) ?: continue
                map[num] = ans
                continue
            }

            answerKeyLineRegex.findAll(line).forEach { match ->
                val idOrNum = match.groupValues[1].trim()
                val rawAns = match.groupValues[2].trim()
                val cleaned = cleanCorrectDisplay(rawAns) ?: return@forEach
                if (idOrNum.isNotEmpty() && idOrNum.any(Char::isDigit)) {
                    map[idOrNum] = cleaned
                }
            }
        }
        return map
    }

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
        scheme: MarkingScheme,
        candidateDetails: CandidateExamDetails = CandidateExamDetails()
    ): ExamScorecard {
        val total = items.size
        val correct = items.count { it.outcome == QuestionOutcome.CORRECT }
        val wrong = items.count { it.outcome == QuestionOutcome.WRONG }
        val unattempted = items.count { it.outcome == QuestionOutcome.UNATTEMPTED }
        val bonus = items.count { it.outcome == QuestionOutcome.BONUS }
        val keyMissing = items.count { it.outcome == QuestionOutcome.KEY_MISSING }
        val attempted = total - unattempted

        val positiveTotal = (correct + bonus) * scheme.positiveMarks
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
                val sBonus = secItems.count { it.outcome == QuestionOutcome.BONUS }
                val sMiss = secItems.count { it.outcome == QuestionOutcome.KEY_MISSING }
                val sAtt = sTotal - sUnatt
                val sNet = (sCorrect + sBonus) * scheme.positiveMarks - sWrong * scheme.negativeMarks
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
                    bonus = sBonus,
                    keyMissing = sMiss,
                    netScore = sNet,
                    maxScore = sMax,
                    accuracyPercent = sAcc
                )
            }

        val resolvedTitle = candidateDetails.examName.ifBlank {
            examTitle.ifBlank { "Estimated Exam Scorecard" }
        }

        return ExamScorecard(
            examTitle = resolvedTitle,
            candidateDetails = candidateDetails,
            totalQuestions = total,
            attempted = attempted,
            unattempted = unattempted,
            correct = correct,
            wrong = wrong,
            bonus = bonus,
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

    private fun cleanOptionDisplay(raw: String?): String? {
        if (raw == null) return null
        val t = raw.trim().replace(Regex("\\s+"), " ")
        if (isUnattemptedToken(t)) return null
        return t
    }

    private fun cleanCorrectDisplay(raw: String?): String? {
        if (raw == null) return null
        val t = raw.trim().replace(Regex("\\s+"), " ")
        if (isUnattemptedToken(t)) return null
        if (isBonusToken(t)) return "Bonus / Drop"
        return t
    }

    private fun cleanMetaValue(raw: String): String {
        return raw.trim()
            .trimStart(':', '-', '–', '|', '=')
            .trimEnd('|', ';', ',')
            .replace(Regex("\\s+"), " ")
            .take(96)
            .trim()
    }

    private enum class PendingAnswerField {
        NONE,
        CHOSEN,
        CORRECT
    }
}
