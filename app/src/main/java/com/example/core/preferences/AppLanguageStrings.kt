package com.example.core.preferences

import androidx.compose.runtime.compositionLocalOf

data class AppLangStrings(
    val isHindi: Boolean,
    val navHome: String,
    val navTools: String,
    val navDocuments: String,
    val navSettings: String,
    val homeSearchHint: String,
    val sectionPdfTools: String,
    val sectionExamTools: String,
    val sectionDocIntelligence: String,
    val sectionStudentUtilities: String,
    val sectionRecentDocs: String,
    val sectionFavoriteDocs: String,
    val settingsHeader: String,
    val settingsWorkflowHeader: String,
    val settingsStorageHeader: String,
    val settingsBackupHeader: String,
    val settingsPermissionsHeader: String,
    val settingsLanguageLabel: String,
    val settingsLockTimeoutLabel: String
)

fun appLangStringsFor(langCode: String): AppLangStrings {
    val hi = langCode.equals("hi", ignoreCase = true)
    return if (hi) {
        AppLangStrings(
            isHindi = true,
            navHome = "होम",
            navTools = "टूल्स",
            navDocuments = "दस्तावेज़",
            navSettings = "सेटिंग्स",
            homeSearchHint = "PDF, श्रेणी या #टैग खोजें…",
            sectionPdfTools = "PDF टूल्स",
            sectionExamTools = "परीक्षा एवं आवेदन टूल्स",
            sectionDocIntelligence = "डॉक्यूमेंट इंटेलिजेंस (AI)",
            sectionStudentUtilities = "छात्र उपयोगी टूल्स",
            sectionRecentDocs = "हाल के दस्तावेज़",
            sectionFavoriteDocs = "पसंदीदा दस्तावेज़",
            settingsHeader = "सेटिंग्स और गोपनीयता",
            settingsWorkflowHeader = "फ़ाइल और एक्सपोर्ट प्राथमिकताएं",
            settingsStorageHeader = "स्टोरेज विश्लेषक",
            settingsBackupHeader = "लोकल बैकअप और रिस्टोर",
            settingsPermissionsHeader = "अनुमति प्रबंधक",
            settingsLanguageLabel = "ऐप की भाषा",
            settingsLockTimeoutLabel = "स्क्रीन लॉक टाइमर"
        )
    } else {
        AppLangStrings(
            isHindi = false,
            navHome = "Home",
            navTools = "Tools",
            navDocuments = "Documents",
            navSettings = "Settings",
            homeSearchHint = "Search PDFs, categories, or #tags…",
            sectionPdfTools = "PDF Tools",
            sectionExamTools = "Exam & Application Tools",
            sectionDocIntelligence = "Document Intelligence",
            sectionStudentUtilities = "Student Utilities",
            sectionRecentDocs = "Recent Documents",
            sectionFavoriteDocs = "Favorite Documents",
            settingsHeader = "Settings & Privacy",
            settingsWorkflowHeader = "Workflow & Export Preferences",
            settingsStorageHeader = "Storage Analyzer",
            settingsBackupHeader = "Local Backup & Restore",
            settingsPermissionsHeader = "Permission Manager",
            settingsLanguageLabel = "App Language",
            settingsLockTimeoutLabel = "Screen Lock Timeout"
        )
    }
}

val LocalAppLangStrings = compositionLocalOf { appLangStringsFor("en") }
