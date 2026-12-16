package com.example.settings

import android.content.Intent
import android.net.Uri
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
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

private const val SUPPORT_EMAIL = "support.sfpdftools@gmail.com"
private const val BUSINESS_ADDRESS =
    "Ward No. 11, Pachgawa, Main Road, Bagaha 2, Bagaha, Pashchim Champaran, Bihar - 845105, India"
private const val OFFICIAL_WEBSITE_URL = "https://sfpdftools.blogspot.com"
private const val ONLINE_PRIVACY_POLICY_URL = "https://sfpdftools.blogspot.com/p/privacy-policy.html"

private data class LegalSection(
    val number: String,
    val title: String,
    val body: String,
    val contactEmail: String? = null,
    val contactAddress: String? = null,
    val websiteUrl: String? = null,
    val policyUrl: String? = null
)

private val privacyPolicySections = listOf(
    LegalSection(
        number = "1",
        title = "Overview",
        body = "SF PDF Tools is an offline-first mobile utility application operated by SF PDF TOOLS (Udyam Reg. No.: UDYAM-BR-38-0081401). We respect your privacy and do not collect, sell, or share personal user documents. This Privacy Policy explains how SF PDF Tools handles your data when you use the app."
    ),
    LegalSection(
        number = "2",
        title = "Local & Offline File Processing",
        body = "All PDF editing, document scanning, OCR text extraction, watermarking, file merging/splitting, photo/signature resizing, and exam response sheet evaluations run locally on your Android device without uploading files to any developer server. We do not store or view your PDFs, scanned images, signatures, or scorecards externally."
    ),
    LegalSection(
        number = "3",
        title = "App Permissions & Usage",
        body = "• Camera Permission: Used strictly when opening the Document Scanner or Photo OCR tool to capture pages or images.\n\n" +
            "• Files & Photo Picker (Storage Access Framework): Used solely to open user-selected PDFs or images and save edited files back to the device.\n\n" +
            "• Biometric Authentication: Used only via Android's system BiometricPrompt when Biometric Unlock is enabled; fingerprint or face data is never accessed or stored by the app."
    ),
    LegalSection(
        number = "4",
        title = "App PIN Lock & Local Preferences",
        body = "If you enable App PIN Lock, your PIN is stored locally on your device using cryptographic hashing/encrypted storage. Your recent files, favorites, and Private Vault records stay strictly on the device until cleared or uninstalled."
    ),
    LegalSection(
        number = "5",
        title = "Optional Online Features",
        body = "Core PDF, scanning, OCR, and resizing tools work offline without an internet connection. If you explicitly choose to enable and use the optional Online AI Document Assistant, only the specific text or query you submit during that session is transmitted securely over encrypted HTTPS to generate your response and is not stored permanently by SF PDF TOOLS."
    ),
    LegalSection(
        number = "6",
        title = "Your Data Control",
        body = "You remain in complete control of your documents at all times. You can delete files inside the app, clear cache from Settings, or erase all data via Android App Settings anytime."
    ),
    LegalSection(
        number = "7",
        title = "Children's Privacy",
        body = "SF PDF Tools is a general productivity utility and does not knowingly collect personal information from children under 13 years of age."
    ),
    LegalSection(
        number = "8",
        title = "Contact Us & Grievance Information",
        body = "Business / Publisher Name: SF PDF TOOLS\nUdyam MSME Reg. No.: UDYAM-BR-38-0081401\nProprietor & Grievance Officer: Shahjad Ansari",
        contactEmail = SUPPORT_EMAIL,
        contactAddress = BUSINESS_ADDRESS,
        websiteUrl = OFFICIAL_WEBSITE_URL,
        policyUrl = ONLINE_PRIVACY_POLICY_URL
    )
)

private val termsAndConditionsSections = listOf(
    LegalSection(
        number = "1",
        title = "Acceptance of Terms",
        body = "By installing or using SF PDF Tools (\"the App\"), operated by SF PDF TOOLS (Proprietor: Shahjad Ansari), you agree to be bound by these Terms & Conditions. If you do not agree, please discontinue using the App."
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
        body = "The SF PDF Tools name, SF logo, interface design, custom graphics, and source code are the intellectual property of SF PDF TOOLS (Proprietor: Shahjad Ansari). Unauthorized copying, reverse engineering, or redistribution of the App is prohibited."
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
        body = "Business / Publisher Name: SF PDF TOOLS\nUdyam MSME Reg. No.: UDYAM-BR-38-0081401\nProprietor & Grievance Officer: Shahjad Ansari\nSupport: Available for SF PDF Tools via official support email and website.",
        contactEmail = SUPPORT_EMAIL,
        contactAddress = BUSINESS_ADDRESS,
        websiteUrl = OFFICIAL_WEBSITE_URL,
        policyUrl = ONLINE_PRIVACY_POLICY_URL
    )
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivacyPolicyTermsScreen(
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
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
                                    text = "Effective Date: December 13, 2026 | Publisher: SF PDF TOOLS (Proprietor: Shahjad Ansari)",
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
                            section.contactEmail?.let { email ->
                                val linkColor = if (isDark) MaterialTheme.colorScheme.primary else SecurityActionPurple
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            runCatching {
                                                val mailIntent = Intent(Intent.ACTION_SENDTO).apply {
                                                    data = Uri.parse("mailto:$email")
                                                }
                                                context.startActivity(mailIntent)
                                            }
                                        }
                                        .testTag("legal_contact_email_${selectedTab}"),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    Text(
                                        text = buildAnnotatedString {
                                            append("Support Email: ")
                                            withStyle(
                                                SpanStyle(
                                                    color = linkColor,
                                                    fontWeight = FontWeight.SemiBold,
                                                    textDecoration = TextDecoration.Underline
                                                )
                                            ) {
                                                append(email)
                                            }
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        lineHeight = 21.sp
                                    )
                                }
                            }
                            section.contactAddress?.let { address ->
                                Text(
                                    text = "Address: $address",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    lineHeight = 21.sp
                                )
                            }
                            section.websiteUrl?.let { url ->
                                val linkColor = if (isDark) MaterialTheme.colorScheme.primary else SecurityActionPurple
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            runCatching { uriHandler.openUri(url) }
                                        }
                                        .testTag("legal_official_website_url_${selectedTab}"),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    Text(
                                        text = buildAnnotatedString {
                                            append("Official Website: ")
                                            withStyle(
                                                SpanStyle(
                                                    color = linkColor,
                                                    fontWeight = FontWeight.SemiBold,
                                                    textDecoration = TextDecoration.Underline
                                                )
                                            ) {
                                                append(url)
                                            }
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        lineHeight = 21.sp
                                    )
                                }
                            }
                            section.policyUrl?.let { url ->
                                val linkColor = if (isDark) MaterialTheme.colorScheme.primary else SecurityActionPurple
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            runCatching { uriHandler.openUri(url) }
                                        }
                                        .testTag("legal_online_policy_url_${selectedTab}"),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    Text(
                                        text = buildAnnotatedString {
                                            append("Privacy Policy: ")
                                            withStyle(
                                                SpanStyle(
                                                    color = linkColor,
                                                    fontWeight = FontWeight.SemiBold,
                                                    textDecoration = TextDecoration.Underline
                                                )
                                            ) {
                                                append(url)
                                            }
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        lineHeight = 21.sp
                                    )
                                }
                            }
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
