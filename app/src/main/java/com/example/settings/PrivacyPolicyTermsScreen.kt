package com.example.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.BrandDarkBorder
import com.example.ui.theme.BrandDarkSurfaceVariant
import com.example.ui.theme.BrandDarkTextSecondary
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SecurityActionPurple
import com.example.ui.theme.SfScreenHeadingTextStyle
import com.example.ui.theme.SlateSubtitle
import com.example.ui.theme.SoftLavenderCardBg
import com.example.ui.theme.SoftLavenderCardBorder
import com.example.ui.theme.sfHeadingColor

private data class LegalSection(
    val number: String,
    val title: String,
    val body: String
)

private val privacyPolicySections = listOf(
    LegalSection(
        number = "1",
        title = "Overview & Offline-First Commitment",
        body = "SF Editor is designed as a privacy-first, offline document studio. Your scans, PDFs, signatures, exam response sheets, and edited documents remain strictly on your Android device. We believe your personal files belong exclusively to you and should never be uploaded to external servers without your explicit action."
    ),
    LegalSection(
        number = "2",
        title = "Data We Do NOT Collect",
        body = "SF Editor does not require account creation or sign-in, does not display third-party behavioral advertising, and does not collect, sell, rent, or transmit your personal documents, scanned pages, signatures, PIN codes, biometric data, device identifiers, or browsing history to any developer server."
    ),
    LegalSection(
        number = "3",
        title = "Document Processing & Local Storage",
        body = "All core features—including the Document Scanner, PDF Viewer, interactive PDF Editor, Merge, Split, Compress, Watermark Studio, Lock/Unlock PDF, Metadata Editor, On-Device OCR, Photo & Signature Resizers, and the Exam Response Sheet Analyzer—run 100% locally on your device. Documents you save or import are stored inside your device's local app storage or the folder you choose through Android's System File Picker."
    ),
    LegalSection(
        number = "4",
        title = "Permissions We Request & Why",
        body = "• Camera (CAMERA): Requested at runtime only when you open the Document Scanner to capture pages and detect document edges in real time.\n\n" +
            "• Files & Photos (Android System File Picker / Photo Picker): SF Editor uses Android's zero-permission Storage Access Framework and Photo Picker so the app accesses only the specific files or photos you explicitly select.\n\n" +
            "• Biometric Hardware (USE_BIOMETRIC): Used solely when you enable Biometric Unlock in Settings. Fingerprint or face verification is handled entirely by Android's secure system prompt; SF Editor never sees or stores your biometric template.\n\n" +
            "• Internet (INTERNET): Used strictly if you choose to enable and invoke the Optional Online AI Document Assistant."
    ),
    LegalSection(
        number = "5",
        title = "Optional Online AI Document Assistant",
        body = "The Online AI Document Assistant is completely optional and disabled by default unless you choose to use it. When you explicitly tap an AI action (such as summarizing or analyzing selected text), only the text you specifically choose is sent securely via Firebase AI Logic to Google's Gemini service to generate your response. SF Editor never uploads your PDF library or documents automatically in the background."
    ),
    LegalSection(
        number = "6",
        title = "Security & Encryption",
        body = "SF Editor protects sensitive records using industry-standard on-device security:\n" +
            "• Private Vault files are encrypted locally using AES-256-GCM keys hardware-backed by the Android Keystore.\n" +
            "• Your optional App PIN Lock is stored only as a salted PBKDF2-HMAC-SHA256 cryptographic hash—never in plain text.\n" +
            "• Password-protected PDFs created with Lock PDF use standard PDF encryption locally on your device.\n" +
            "• Temporary preview caches can be cleared at any time from Settings -> Clear Temporary Files."
    ),
    LegalSection(
        number = "7",
        title = "Children's Privacy",
        body = "SF Editor does not knowingly collect personal information from children under the age of 13 (or the applicable age of digital consent in your jurisdiction). Because all core document tools operate offline without accounts or personal data collection, students and families can use the offline studio privately on their device."
    ),
    LegalSection(
        number = "8",
        title = "Changes to This Policy & Contact",
        body = "This Privacy Policy may be updated when new features or platform compliance requirements are introduced. Any revisions will be reflected inside this built-in Privacy Policy screen with an updated Effective Date.\n\n" +
            "Application: SF Editor (v1.0)\n" +
            "Developer: Shahjad Ansari\n" +
            "Effective Date: December 11, 2026"
    )
)

private val termsAndConditionsSections = listOf(
    LegalSection(
        number = "1",
        title = "Acceptance of Terms",
        body = "By installing, opening, or using SF Editor, you agree to be bound by these Terms & Conditions. If you do not agree with these terms, please discontinue use of the application and uninstall it from your device."
    ),
    LegalSection(
        number = "2",
        title = "Free-to-Use License & Permitted Use",
        body = "SF Editor grants you a personal, non-exclusive, non-transferable, revocable license to use the application free of charge for lawful personal, academic, and professional document management. You agree not to reverse engineer, redistribute modified builds claiming to be official SF Editor releases, or use the app for unlawful activities."
    ),
    LegalSection(
        number = "3",
        title = "User Responsibility for Documents & Content",
        body = "You retain full ownership and responsibility for all PDFs, scanned images, watermarks, metadata edits, and documents you create, modify, lock, or share using SF Editor. Because SF Editor operates locally without cloud backup, you are solely responsible for maintaining backups of important files and remembering passwords applied via Lock PDF or App PIN Lock."
    ),
    LegalSection(
        number = "4",
        title = "Electronic Signatures Notice",
        body = "Signatures drawn or placed using SF Editor's Sign tool are visual/image-based electronic signatures embedded onto PDF pages for convenience. They are distinct from cryptographic PKI certificate-backed digital signatures. You are responsible for confirming whether a visual electronic signature meets the legal or institutional requirements of your specific document or jurisdiction."
    ),
    LegalSection(
        number = "5",
        title = "Exam Response Sheet Analyzer & Utility Tools Disclaimer",
        body = "The Exam Response Sheet Analyzer, Photo/Signature Resizers, and OCR text extractor are provided as helpful self-evaluation and preparation utilities. Calculated scores, percentile estimates, and extracted text depend on the formatting and clarity of the uploaded files and should be treated as unofficial estimates. Always verify final scores, eligibility, and submission specifications directly with the official conducting examination board or authority."
    ),
    LegalSection(
        number = "6",
        title = "Optional Online AI Features",
        body = "If you choose to enable and use the Optional Online AI Document Assistant, AI-generated summaries, explanations, or suggestions are provided for informational convenience only and may occasionally contain inaccuracies. Always review AI output before relying on it for academic, legal, financial, or official purposes."
    ),
    LegalSection(
        number = "7",
        title = "Open-Source Libraries & Intellectual Property",
        body = "SF Editor incorporates trusted open-source and platform libraries in accordance with their respective licenses, including Apache PDFBox Android (Apache License 2.0), Google ML Kit On-Device OCR, and AndroidX Jetpack libraries (CameraX, Room, Biometric, Compose, and Navigation). All SF Editor branding, user interface designs, and original source code remain the intellectual property of the developer, Shahjad Ansari."
    ),
    LegalSection(
        number = "8",
        title = "Disclaimer of Warranties & Limitation of Liability",
        body = "SF Editor is provided on an \"AS IS\" and \"AS AVAILABLE\" basis without warranties of any kind, whether express or implied, including merchantability, fitness for a particular purpose, or uninterrupted operation. To the maximum extent permitted by applicable law, the developer (Shahjad Ansari) shall not be liable for any indirect, incidental, special, or consequential damages, including data loss, forgotten PDF/PIN passwords, or formatting discrepancies arising from use of the application."
    )
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivacyPolicyTermsScreen(
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    var selectedTab by remember { mutableIntStateOf(0) }
    val listState = rememberLazyListState()

    LaunchedEffect(selectedTab) {
        listState.scrollToItem(0)
    }

    val sections = if (selectedTab == 0) privacyPolicySections else termsAndConditionsSections
    val headerBg = if (isDark) BrandDarkSurfaceVariant else SoftLavenderCardBg
    val headerBorder = if (isDark) BrandDarkBorder else SoftLavenderCardBorder
    val subtitleColor = if (isDark) BrandDarkTextSecondary else SlateSubtitle

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("legal_back_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = sfHeadingColor()
                        )
                    }
                },
                title = {
                    Text(
                        text = "Privacy Policy & Terms",
                        style = SfScreenHeadingTextStyle,
                        color = sfHeadingColor()
                    )
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // Segmented Lavender Tab Selector
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                shape = RoundedCornerShape(16.dp),
                color = headerBg,
                border = BorderStroke(1.dp, headerBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LegalTabPill(
                        label = "Privacy Policy",
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("legal_tab_privacy")
                    )
                    LegalTabPill(
                        label = "Terms & Conditions",
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("legal_tab_terms")
                    )
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(key = "legal_doc_header_$selectedTab") {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = headerBg),
                        border = BorderStroke(1.dp, headerBorder),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(SecurityActionPurple),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (selectedTab == 0) Icons.Filled.Shield else Icons.Filled.Gavel,
                                    contentDescription = null,
                                    tint = PureWhite,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = if (selectedTab == 0) {
                                        "Privacy Policy for SF Editor"
                                    } else {
                                        "Terms & Conditions for SF Editor"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = sfHeadingColor()
                                )
                                Text(
                                    text = if (selectedTab == 0) {
                                        "Effective Date: December 11, 2026 | Developer: Shahjad Ansari"
                                    } else {
                                        "Effective Date: December 11, 2026"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = subtitleColor
                                )
                            }
                        }
                    }
                }

                items(
                    items = sections,
                    key = { "${selectedTab}_${it.number}" }
                ) { section ->
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "${section.number}. ${section.title}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = sfHeadingColor()
                            )
                            Text(
                                text = section.body,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                lineHeight = 21.sp
                            )
                        }
                    }
                }

                item(key = "legal_footer_spacer") {
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
private fun LegalTabPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor = if (selected) SecurityActionPurple else androidx.compose.ui.graphics.Color.Transparent
    val textColor = if (selected) PureWhite else sfHeadingColor()

    Box(
        modifier = modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bgColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = textColor,
            maxLines = 1
        )
    }
}
