package com.example.core.repository

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class SmartDocumentCategory(val label: String) {
    IDENTITY("Identity Documents"),
    BILLS("Bills & Receipts"),
    BANK("Bank Documents"),
    EDUCATION("Certificates & Education"),
    GENERAL("General");

    companion object {
        val allLabels: List<String> = entries.map { it.label }
        fun fromLabel(label: String): SmartDocumentCategory =
            entries.firstOrNull { it.label.equals(label, ignoreCase = true) } ?: GENERAL
    }
}

object SmartDocumentCategorizer {

    private val identityKeywords = listOf(
        "aadhaar", "aadhar", "uidai", "pan", "pancard", "voter", "epic", "passport",
        "driving", "license", "licence", "dl_", "id_card", "idcard", "ration", "identity",
        "birth_cert", "domicile", "caste"
    )
    private val billsKeywords = listOf(
        "bill", "receipt", "invoice", "gst", "tax", "electricity", "water_bill", "gas",
        "recharge", "rent", "fee_receipt", "payment", "voucher", "order", "ticket", "booking", "challan"
    )
    private val bankKeywords = listOf(
        "bank", "statement", "passbook", "cheque", "check", "ifsc", "account", "upi",
        "loan", "emi", "credit", "debit", "sbi", "hdfc", "icici", "axis", "pnb", "canara",
        "salary", "payslip", "itr", "form16", "form_16"
    )
    private val educationKeywords = listOf(
        "certificate", "marksheet", "marks", "admit", "hall_ticket", "scorecard", "result",
        "degree", "diploma", "exam", "stet", "bseb", "ssc", "rrb", "upsc", "bpsc", "nta",
        "ugc", "net", "neet", "jee", "cbse", "icse", "university", "college", "school",
        "notes", "syllabus", "assignment", "resume", "cv", "application", "response"
    )

    fun detectCategory(fileName: String, extractedText: String = ""): String {
        val haystack = "${fileName.lowercase(Locale.US)} ${extractedText.lowercase(Locale.US)}"
        val idScore = identityKeywords.count { haystack.contains(it) }
        val billScore = billsKeywords.count { haystack.contains(it) }
        val bankScore = bankKeywords.count { haystack.contains(it) }
        val eduScore = educationKeywords.count { haystack.contains(it) }

        val best = maxOf(idScore, billScore, bankScore, eduScore)
        if (best == 0) return SmartDocumentCategory.GENERAL.label

        return when (best) {
            idScore -> SmartDocumentCategory.IDENTITY.label
            bankScore -> SmartDocumentCategory.BANK.label
            billScore -> SmartDocumentCategory.BILLS.label
            else -> SmartDocumentCategory.EDUCATION.label
        }
    }

    fun suggestTags(fileName: String, extractedText: String = ""): List<String> {
        val haystack = "${fileName.lowercase(Locale.US)} ${extractedText.lowercase(Locale.US)}"
        val tags = linkedSetOf<String>()
        if (haystack.contains("aadhaar") || haystack.contains("aadhar")) tags.add("Aadhaar")
        if (haystack.contains("pan")) tags.add("PAN")
        if (haystack.contains("voter")) tags.add("Voter ID")
        if (haystack.contains("driving") || haystack.contains("licence") || haystack.contains("license")) tags.add("DL")
        if (haystack.contains("passport")) tags.add("Passport")
        if (haystack.contains("invoice") || haystack.contains("bill")) tags.add("Bill")
        if (haystack.contains("receipt")) tags.add("Receipt")
        if (haystack.contains("bank") || haystack.contains("statement")) tags.add("Bank")
        if (haystack.contains("marksheet") || haystack.contains("certificate")) tags.add("Certificate")
        if (haystack.contains("admit") || haystack.contains("exam") || haystack.contains("scorecard")) tags.add("Exam")
        if (haystack.contains("signed") || haystack.contains("sign")) tags.add("Signed")
        if (haystack.contains("scan")) tags.add("Scanned")
        if (haystack.contains("redacted")) tags.add("Redacted")
        if (haystack.contains("form")) tags.add("Form")
        return tags.take(4)
    }

    /**
     * Generates a clean, descriptive document filename based on detected type, top OCR line, and ISO date.
     */
    fun suggestAutoDocumentName(
        ocrText: String,
        fallbackPrefix: String = "SF_Scan",
        explicitDocType: String? = null
    ): String {
        val dateTag = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val lower = ocrText.lowercase(Locale.US)

        val detectedPrefix = explicitDocType?.takeIf { it.isNotBlank() } ?: when {
            lower.contains("aadhaar") || lower.contains("aadhar") || lower.contains("unique identification") -> "Aadhaar_Card"
            lower.contains("permanent account number") || lower.contains("income tax department") -> "PAN_Card"
            lower.contains("election commission") || lower.contains("voter") -> "Voter_ID"
            lower.contains("driving licence") || lower.contains("driving license") -> "Driving_License"
            lower.contains("passport") -> "Passport"
            lower.contains("electricity") && lower.contains("bill") -> "Electricity_Bill"
            lower.contains("tax invoice") || lower.contains("invoice") -> "Invoice"
            lower.contains("receipt") -> "Payment_Receipt"
            lower.contains("bank statement") || lower.contains("account statement") -> "Bank_Statement"
            lower.contains("passbook") -> "Bank_Passbook"
            lower.contains("admit card") || lower.contains("hall ticket") -> "Admit_Card"
            lower.contains("scorecard") || lower.contains("score card") -> "Exam_Scorecard"
            lower.contains("marksheet") || lower.contains("marks statement") || lower.contains("grade card") -> "Marksheet"
            lower.contains("certificate") -> "Certificate"
            lower.contains("resume") || lower.contains("curriculum vitae") -> "Resume"
            else -> {
                // Use first meaningful title line from OCR (3..32 alphanumeric chars)
                val firstTitle = ocrText.lineSequence()
                    .map { it.trim() }
                    .firstOrNull { line ->
                        val letters = line.count { it.isLetter() }
                        line.length in 4..40 && letters >= 3
                    }
                    ?.replace(Regex("[^A-Za-z0-9\\s]"), " ")
                    ?.trim()
                    ?.replace(Regex("\\s+"), "_")
                    ?.take(26)
                if (!firstTitle.isNullOrBlank()) firstTitle else fallbackPrefix
            }
        }

        val cleanPrefix = detectedPrefix
            .replace(Regex("[^A-Za-z0-9_\\-]"), "_")
            .replace(Regex("_+"), "_")
            .trim('_')
            .ifBlank { fallbackPrefix }

        return "${cleanPrefix}_$dateTag"
    }
}
