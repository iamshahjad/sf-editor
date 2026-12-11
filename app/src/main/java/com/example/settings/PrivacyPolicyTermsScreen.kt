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
        title = "Overview",
        body = "SF PDF Tools is built with a privacy-first, offline-first architecture. We respect your privacy and are committed to keeping your personal documents secure. This Privacy Policy explains how SF PDF Tools handles your data when you use the app."
    ),
    LegalSection(
        number = "2",
        title = "Local & Offline File Processing",
        body = "All PDF editing, document scanning, OCR text extraction, watermarking, file merging/splitting, and exam response sheet evaluations happen locally on your Android device. We do not upload, store, or view your PDFs, scanned images, signatures, or scorecards on any external developer server."
    ),
    LegalSection(
        number = "3",
        title = "App Permissions & Usage",
        body = "• Camera Permission: Used strictly when you open the Document Scanner or Photo OCR tool to capture pages or images.\n\n" +
            "• Files & Photo Picker (Storage Access Framework): Used solely to open the specific PDFs or photos you choose and save edited files back to your device.\n\n" +
            "• Biometric Authentication: Used only via Android's system BiometricPrompt when you enable Biometric Unlock for the app or Private Vault. We never access, read, or store your fingerprint or face data."
    ),
    LegalSection(
        number = "4",
        title = "App PIN Lock & Local Preferences",
        body = "If you enable App PIN Lock, your PIN is stored securely on your device using cryptographic hashing/encrypted local storage. Your recent file list, favorites, and Private Vault records stay strictly on your device and are permanently removed if you clear app data or uninstall the app."
    ),
    LegalSection(
        number = "5",
        title = "Optional Online Features",
        body = "Core PDF tools, scanner, offline OCR, and exam evaluation work offline without sending file contents over the internet. If you voluntarily use an optional online AI feature, only the specific text query you submit is transmitted securely to process your request."
    ),
    LegalSection(
        number = "6",
        title = "Your Data Control",
        body = "You remain in complete control of your documents at all times. You can delete individual files inside the app, clear temporary cache from Settings, or remove all app data via Android App Settings."
    ),
    LegalSection(
        number = "7",
        title = "Children's Privacy",
        body = "SF PDF Tools is a general productivity utility and does not knowingly collect personal information from children under 13 years of age."
    ),
    LegalSection(
        number = "8",
        title = "Developer Contact",
        body = "Developer: Shahjad Ansari\nSupport: Available via the SF PDF Tools app listing on Google Play Store."
    )
)

private val termsAndConditionsSections = listOf(
    LegalSection(
        number = "1",
        title = "Acceptance of Terms",
        body = "By installing or using SF PDF Tools (\"the App\"), developed by Shahjad Ansari, you agree to be bound by these Terms & Conditions. If you do not agree, please discontinue using the App."
    ),
    LegalSection(
        number = "2",
        title = "Permitted Use & User Responsibility",
        body = "You are granted a personal, non-exclusive, revocable license to use SF PDF Tools on your Android device for lawful personal, educational, or professional document management. You confirm that you own or have legal permission to edit, watermark, unlock, or modify any document processed in the App."
    ),
    LegalSection(
        number = "3",
        title = "Exam Response Sheet Analyzer Disclaimer",
        body = "The Exam Response Sheet Analyzer and Scorecard generator are provided strictly as an unofficial self-assessment utility for students and candidates. While designed for high accuracy across exam formats, automated parsing of PDFs, HTML sheets, or OCR images may vary due to formatting or official answer key updates. Always verify your final marks and qualifying status against the official scorecard issued by the respective examination board or authority."
    ),
    LegalSection(
        number = "4",
        title = "Document Backups & Password Responsibility",
        body = "Always keep a backup of important files before compressing, deleting pages, or encrypting PDFs. If you set a PDF password using \"Lock PDF\" or enable \"App PIN Lock,\" please remember your credentials—because SF PDF Tools operates offline without storing passwords on any server, lost or forgotten passwords or PINs cannot be recovered by the developer."
    ),
    LegalSection(
        number = "5",
        title = "Intellectual Property",
        body = "The SF PDF Tools name, SF logo, interface design, custom graphics, and source code are the intellectual property of Shahjad Ansari. Unauthorized copying, reverse engineering, or redistribution of the App is prohibited."
    ),
    LegalSection(
        number = "6",
        title = "Limitation of Liability",
        body = "SF PDF Tools is provided on an \"AS IS\" basis without warranties of any kind. To the maximum extent permitted by law, the developer shall not be liable for any indirect or incidental damages, including accidental file deletion, forgotten PDF passwords, or reliance on unofficial exam score estimates."
    ),
    LegalSection(
        number = "7",
        title = "Governing Law",
        body = "These Terms & Conditions are governed by and construed in accordance with the laws of India."
    ),
    LegalSection(
        number = "8",
        title = "Contact Information",
        body = "Developer: Shahjad Ansari\nSupport: Available via the SF PDF Tools app listing on Google Play Store."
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
                                        "Privacy Policy for SF PDF Tools"
                                    } else {
                                        "Terms & Conditions for SF PDF Tools"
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
