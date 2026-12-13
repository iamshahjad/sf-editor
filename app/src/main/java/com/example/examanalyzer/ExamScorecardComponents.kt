package com.example.examanalyzer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderSpecial
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stars
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AmberGold
import com.example.ui.theme.AmberSoft
import com.example.ui.theme.BrandBorderLight
import com.example.ui.theme.BrandHeadingNavy
import com.example.ui.theme.BrandSurfaceTintLight
import com.example.ui.theme.CrimsonRed
import com.example.ui.theme.CrimsonSoft
import com.example.ui.theme.DeepNavy800
import com.example.ui.theme.EmeraldSoft
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.ExamLavender100
import com.example.ui.theme.ExamLavender200
import com.example.ui.theme.ExamLavender400
import com.example.ui.theme.ExamLavender50
import com.example.ui.theme.ExamPurple600
import com.example.ui.theme.ExamPurple700
import com.example.ui.theme.ExamPurpleDarkSurface
import com.example.ui.theme.FooterCreditPrimary
import com.example.ui.theme.PureWhite
import java.util.Locale

/**
 * Official-looking Candidate & Exam Details Card displayed at the very top of the Scorecard.
 */
@Composable
fun CandidateExamDetailsCard(
    details: CandidateExamDetails,
    fallbackExamTitle: String,
    onEditClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val darkSurface = MaterialTheme.colorScheme.background.red < 0.2f
    val borderColor = if (darkSurface) ExamPurple600.copy(alpha = 0.65f) else ExamPurple700.copy(alpha = 0.45f)
    val cardBg = if (darkSurface) ExamPurpleDarkSurface else PureWhite
    val dividerColor = if (darkSurface) MaterialTheme.colorScheme.outline.copy(alpha = 0.4f) else BrandBorderLight

    val displayBoard = details.conductingBoard.ifBlank { "Examination Scorecard" }
    val displayExam = details.examName.ifBlank { fallbackExamTitle.ifBlank { "Estimated Exam Scorecard" } }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = cardBg,
        border = BorderStroke(1.5.dp, borderColor),
        shadowElevation = 3.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("exam_candidate_details_card")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Deep Navy & Purple Official Header Banner
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(BrandHeadingNavy, DeepNavy800, ExamPurple700)
                        )
                    )
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = PureWhite.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, PureWhite.copy(alpha = 0.28f))
                            ) {
                                Text(
                                    text = "SF PDF Tools",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = PureWhite,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                            Text(
                                text = "SCORECARD",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 1.sp,
                                color = ExamLavender200
                            )
                        }

                        // Subtle Edit Button (48dp accessible height wrapper)
                        Surface(
                            onClick = onEditClick,
                            shape = RoundedCornerShape(10.dp),
                            color = PureWhite.copy(alpha = 0.15f),
                            border = BorderStroke(1.dp, PureWhite.copy(alpha = 0.25f)),
                            modifier = Modifier
                                .heightIn(min = 34.dp)
                                .testTag("exam_edit_candidate_details_btn")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Edit,
                                    contentDescription = "Edit candidate and exam details",
                                    tint = PureWhite,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Edit",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = PureWhite,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    Text(
                        text = displayBoard,
                        style = MaterialTheme.typography.labelMedium,
                        color = ExamLavender200,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Text(
                        text = displayExam,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = PureWhite,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (details.subjectPaperBatch.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = PureWhite.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = details.subjectPaperBatch,
                                style = MaterialTheme.typography.labelMedium,
                                color = PureWhite,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            // Crisp 2-Column Metadata Grid
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    MetadataFieldCell(
                        label = "CANDIDATE NAME",
                        value = details.candidateName,
                        highlight = true,
                        modifier = Modifier.weight(1f)
                    )
                    MetadataFieldCell(
                        label = "ROLL NO.",
                        value = details.rollNumber,
                        modifier = Modifier.weight(1f)
                    )
                }

                HorizontalDivider(color = dividerColor, thickness = 0.8.dp)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    MetadataFieldCell(
                        label = "APPLICATION / REG. NO.",
                        value = details.applicationNumber,
                        modifier = Modifier.weight(1f)
                    )
                    MetadataFieldCell(
                        label = "EXAM DATE & TIME",
                        value = details.examDateTime,
                        modifier = Modifier.weight(1f)
                    )
                }

                HorizontalDivider(color = dividerColor, thickness = 0.8.dp)

                MetadataFieldCell(
                    label = "EXAM CENTRE & CITY",
                    value = details.examCentre,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun MetadataFieldCell(
    label: String,
    value: String,
    highlight: Boolean = false,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            letterSpacing = 0.4.sp
        )
        Text(
            text = value.ifBlank { "—" },
            style = if (highlight) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
            fontWeight = if (highlight && value.isNotBlank()) FontWeight.Bold else FontWeight.Medium,
            color = if (value.isNotBlank()) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Dialog allowing users to manually add or refine any Candidate & Exam detail.
 */
@Composable
fun EditCandidateDetailsDialog(
    initial: CandidateExamDetails,
    fallbackExamTitle: String,
    onDismiss: () -> Unit,
    onSave: (CandidateExamDetails) -> Unit
) {
    var board by remember(initial) { mutableStateOf(initial.conductingBoard) }
    var examName by remember(initial, fallbackExamTitle) {
        mutableStateOf(initial.examName.ifBlank { fallbackExamTitle })
    }
    var candidateName by remember(initial) { mutableStateOf(initial.candidateName) }
    var rollNo by remember(initial) { mutableStateOf(initial.rollNumber) }
    var appNo by remember(initial) { mutableStateOf(initial.applicationNumber) }
    var subjectBatch by remember(initial) { mutableStateOf(initial.subjectPaperBatch) }
    var examDateTime by remember(initial) { mutableStateOf(initial.examDateTime) }
    var examCentre by remember(initial) { mutableStateOf(initial.examCentre) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Candidate & Exam Details") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = board,
                    onValueChange = { board = it },
                    label = { Text("Conducting Board / Organization") },
                    placeholder = { Text("e.g., Bihar School Examination Board") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = examName,
                    onValueChange = { examName = it },
                    label = { Text("Exam Name") },
                    placeholder = { Text("e.g., Secondary Teacher Eligibility Test (STET) - 2026") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = candidateName,
                    onValueChange = { candidateName = it },
                    label = { Text("Candidate Name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_candidate_name_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = rollNo,
                        onValueChange = { rollNo = it },
                        label = { Text("Roll No.") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = appNo,
                        onValueChange = { appNo = it },
                        label = { Text("App / Reg. No.") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = subjectBatch,
                    onValueChange = { subjectBatch = it },
                    label = { Text("Subject / Paper / Shift / Batch") },
                    placeholder = { Text("e.g., History P2 1 Nov 2026 Batch 1") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = examDateTime,
                    onValueChange = { examDateTime = it },
                    label = { Text("Exam Date & Time") },
                    placeholder = { Text("e.g., 01/11/2026 10:00 AM - 12:30 PM") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = examCentre,
                    onValueChange = { examCentre = it },
                    label = { Text("Exam Centre Name & City") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        CandidateExamDetails(
                            conductingBoard = board.trim(),
                            examName = examName.trim(),
                            candidateName = candidateName.trim(),
                            rollNumber = rollNo.trim(),
                            applicationNumber = appNo.trim(),
                            subjectPaperBatch = subjectBatch.trim(),
                            examDateTime = examDateTime.trim(),
                            examCentre = examCentre.trim()
                        )
                    )
                },
                modifier = Modifier.testTag("save_candidate_details_btn")
            ) {
                Text("Save Details")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

/**
 * Prominent Hero Score Summary Card with Total Score / Max Marks, Percentage, Accuracy,
 * status pills (Correct / Wrong / Unattempted / Bonus + optional No Key notice),
 * and prominent top Download Scorecard & Share Scorecard buttons.
 */
@Composable
fun ScorecardSummaryHeroCard(
    scorecard: ExamScorecard,
    onDownloadScorecard: () -> Unit,
    onShareScorecard: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        shadowElevation = 4.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("exam_scorecard_hero")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(ExamPurple700, ExamPurple600)
                    )
                )
                .padding(18.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "TOTAL SCORE",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.8.sp,
                            color = ExamLavender200
                        )
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = formatMarksCompact(scorecard.netScore),
                                style = MaterialTheme.typography.displaySmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = PureWhite
                            )
                            Text(
                                text = "/ ${formatMarksCompact(scorecard.maxPossibleScore)}",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = ExamLavender200,
                                modifier = Modifier.padding(bottom = 5.dp)
                            )
                        }
                    }

                    // Percentage & Accuracy KPI Badges
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        HeroKpiBadge(
                            label = "Score %",
                            value = String.format(Locale.US, "%.1f%%", scorecard.percentage)
                        )
                        HeroKpiBadge(
                            label = "Accuracy",
                            value = String.format(Locale.US, "%.1f%%", scorecard.accuracyPercent)
                        )
                    }
                }

                // 4 Status Pills: Correct (Green), Wrong (Red), Unattempted (Gray), Bonus/Dropped (Amber)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatusMetricPill(
                        label = "Correct",
                        value = "${scorecard.correct}",
                        indicatorColor = EmeraldSuccess,
                        badgeBg = EmeraldSoft.copy(alpha = 0.22f),
                        modifier = Modifier.weight(1f)
                    )
                    StatusMetricPill(
                        label = "Wrong",
                        value = "${scorecard.wrong}",
                        indicatorColor = CrimsonRed,
                        badgeBg = CrimsonSoft.copy(alpha = 0.22f),
                        modifier = Modifier.weight(1f)
                    )
                    StatusMetricPill(
                        label = "Skipped",
                        value = "${scorecard.unattempted}",
                        indicatorColor = FooterCreditPrimary,
                        badgeBg = PureWhite.copy(alpha = 0.14f),
                        modifier = Modifier.weight(1f)
                    )
                    StatusMetricPill(
                        label = "Bonus",
                        value = "${scorecard.bonus}",
                        indicatorColor = AmberGold,
                        badgeBg = AmberSoft.copy(alpha = 0.22f),
                        modifier = Modifier.weight(1f)
                    )
                }

                Text(
                    text = buildString {
                        append(scorecard.markingScheme.preset.label)
                        append("  •  +")
                        append(formatMarksCompact(scorecard.positiveTotal))
                        append(" / -")
                        append(formatMarksCompact(scorecard.negativeDeduction))
                        append("  •  Attempted ")
                        append(scorecard.attempted)
                        append("/")
                        append(scorecard.totalQuestions)
                        if (scorecard.keyMissing > 0) {
                            append("  •  No Key: ")
                            append(scorecard.keyMissing)
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = PureWhite.copy(alpha = 0.92f)
                )

                // Top Prominent Action Buttons: Download Scorecard & Share Scorecard
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onDownloadScorecard,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PureWhite,
                            contentColor = ExamPurple700
                        ),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("exam_top_download_scorecard_btn")
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Download",
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    OutlinedButton(
                        onClick = onShareScorecard,
                        border = BorderStroke(1.2.dp, PureWhite.copy(alpha = 0.65f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = PureWhite.copy(alpha = 0.14f),
                            contentColor = PureWhite
                        ),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("exam_top_share_scorecard_btn")
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Share",
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/**
 * Prominent Bottom Action Bar displayed at the bottom of the generated Scorecard
 * for one-tap Download Scorecard (PDF / PNG) and Share Scorecard (WhatsApp / Telegram / Email / Copy).
 */
@Composable
fun ScorecardBottomActionBar(
    onDownloadScorecard: () -> Unit,
    onShareScorecard: () -> Unit,
    modifier: Modifier = Modifier
) {
    val darkSurface = MaterialTheme.colorScheme.background.red < 0.2f
    val containerBg = if (darkSurface) ExamPurpleDarkSurface else ExamLavender50
    val borderCol = if (darkSurface) ExamPurple600.copy(alpha = 0.6f) else ExamLavender200
    val accent = if (darkSurface) ExamLavender400 else ExamPurple700

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = containerBg,
        border = BorderStroke(1.dp, borderCol),
        modifier = modifier
            .fillMaxWidth()
            .testTag("exam_bottom_scorecard_actions")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Export or Share Your Scorecard",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = accent
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onDownloadScorecard,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ExamPurple600,
                        contentColor = PureWhite
                    ),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("exam_bottom_download_scorecard_btn")
                ) {
                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Download Scorecard", fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = onShareScorecard,
                    border = BorderStroke(1.2.dp, accent.copy(alpha = 0.7f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = accent),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("exam_bottom_share_scorecard_btn")
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Share Scorecard", fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/**
 * Clean format chooser dialog for "Save Scorecard to Device" (PDF, PNG, or JPEG).
 */
@Composable
fun ScorecardDownloadFormatDialog(
    onDismiss: () -> Unit,
    onSavePdfToDevice: () -> Unit,
    onSavePngToDevice: () -> Unit,
    onSaveJpegToDevice: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Save Scorecard to Device",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Choose format to save directly into Downloads/SF PDF Tools:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                ScorecardFormatOptionRow(
                    icon = Icons.Filled.PictureAsPdf,
                    title = "Save as PDF (.pdf)",
                    subtitle = "Complete multi-page A4 scorecard with section & question audit",
                    testTag = "exam_dialog_download_pdf_btn",
                    onClick = {
                        onDismiss()
                        onSavePdfToDevice()
                    }
                )
                ScorecardFormatOptionRow(
                    icon = Icons.Filled.Image,
                    title = "Save as PNG (.png)",
                    subtitle = "Lossless high-resolution scorecard image for gallery & printing",
                    testTag = "exam_dialog_download_png_btn",
                    onClick = {
                        onDismiss()
                        onSavePngToDevice()
                    }
                )
                ScorecardFormatOptionRow(
                    icon = Icons.Filled.Image,
                    title = "Save as JPEG (.jpg)",
                    subtitle = "Compact crisp scorecard photo ideal for quick uploads & sharing",
                    testTag = "exam_dialog_download_jpg_btn",
                    onClick = {
                        onDismiss()
                        onSaveJpegToDevice()
                    }
                )
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

/**
 * Clean format chooser dialog for "Share Scorecard" (PDF, PNG, JPEG, or Copy Summary).
 */
@Composable
fun ScorecardShareFormatDialog(
    onDismiss: () -> Unit,
    onSharePdf: () -> Unit,
    onSharePng: () -> Unit,
    onShareJpeg: () -> Unit,
    onCopySummary: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Share Scorecard",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Share directly via WhatsApp, Telegram, Email, or copy text summary:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                ScorecardFormatOptionRow(
                    icon = Icons.Filled.PictureAsPdf,
                    title = "Share as PDF (.pdf)",
                    subtitle = "Send complete multi-page scorecard PDF attachment",
                    testTag = "exam_dialog_share_pdf_btn",
                    onClick = {
                        onDismiss()
                        onSharePdf()
                    }
                )
                ScorecardFormatOptionRow(
                    icon = Icons.Filled.Image,
                    title = "Share as PNG (.png)",
                    subtitle = "Lossless high-resolution scorecard image",
                    testTag = "exam_dialog_share_png_btn",
                    onClick = {
                        onDismiss()
                        onSharePng()
                    }
                )
                ScorecardFormatOptionRow(
                    icon = Icons.Filled.Image,
                    title = "Share as JPEG (.jpg)",
                    subtitle = "Lightweight scorecard photo for fast WhatsApp & Telegram sharing",
                    testTag = "exam_dialog_share_jpg_btn",
                    onClick = {
                        onDismiss()
                        onShareJpeg()
                    }
                )
                ScorecardFormatOptionRow(
                    icon = Icons.Filled.ContentCopy,
                    title = "Copy Scorecard Summary",
                    subtitle = "Copy formatted score, accuracy & section breakdown text",
                    testTag = "exam_dialog_copy_summary_btn",
                    onClick = {
                        onDismiss()
                        onCopySummary()
                    }
                )
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun ScorecardFormatOptionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    testTag: String,
    onClick: () -> Unit
) {
    val darkSurface = MaterialTheme.colorScheme.background.red < 0.2f
    val rowBg = if (darkSurface) ExamPurpleDarkSurface else ExamLavender50
    val borderCol = if (darkSurface) ExamPurple600.copy(alpha = 0.55f) else ExamLavender200
    val iconTint = if (darkSurface) ExamLavender400 else ExamPurple700

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = rowBg,
        border = BorderStroke(1.dp, borderCol),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(ExamPurple600.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp))
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun HeroKpiBadge(label: String, value: String) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = PureWhite.copy(alpha = 0.16f)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = PureWhite
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontSize = 10.sp,
                color = ExamLavender100
            )
        }
    }
}

@Composable
private fun StatusMetricPill(
    label: String,
    value: String,
    indicatorColor: Color,
    badgeBg: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = badgeBg,
        border = BorderStroke(1.dp, PureWhite.copy(alpha = 0.18f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = PureWhite
            )
            Spacer(Modifier.height(2.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(indicatorColor)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 10.sp,
                    color = ExamLavender100,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Clean structured Section-Wise Performance Table with Total summary row.
 */
@Composable
fun SectionPerformanceTableCard(
    scorecard: ExamScorecard,
    modifier: Modifier = Modifier
) {
    val darkSurface = MaterialTheme.colorScheme.background.red < 0.2f
    val headerBg = if (darkSurface) ExamPurple700.copy(alpha = 0.28f) else ExamLavender100
    val zebraBg = if (darkSurface) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f) else ExamLavender50
    val totalBg = if (darkSurface) ExamPurple600.copy(alpha = 0.2f) else BrandSurfaceTintLight
    val dividerColor = if (darkSurface) MaterialTheme.colorScheme.outline.copy(alpha = 0.4f) else BrandBorderLight
    val accent = if (darkSurface) ExamLavender400 else ExamPurple700

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, dividerColor),
        modifier = modifier
            .fillMaxWidth()
            .testTag("exam_section_table_card")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Card Title
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Section-Wise Performance",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${scorecard.sections.size} ${if (scorecard.sections.size == 1) "section" else "sections"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = accent
                )
            }

            // Table Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(headerBg)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Section / Subject",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                    modifier = Modifier.weight(2.2f)
                )
                TableHeaderCell("Tot", Modifier.weight(0.6f))
                TableHeaderCell("Att", Modifier.weight(0.6f))
                TableHeaderCell("Cor", Modifier.weight(0.6f))
                TableHeaderCell("Wrg", Modifier.weight(0.6f))
                TableHeaderCell("Marks", Modifier.weight(0.95f), TextAlign.End)
            }

            // Section Data Rows
            scorecard.sections.forEachIndexed { idx, sec ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (idx % 2 == 1) zebraBg else Color.Transparent)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(2.2f)) {
                        Text(
                            text = sec.sectionName,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (sec.bonus > 0) {
                            Text(
                                text = "+${sec.bonus} bonus",
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                color = AmberGold
                            )
                        }
                    }
                    TableNumberCell("${sec.totalQuestions}", Modifier.weight(0.6f))
                    TableNumberCell("${sec.attempted}", Modifier.weight(0.6f))
                    TableNumberCell("${sec.correct}", Modifier.weight(0.6f), color = EmeraldSuccess, bold = true)
                    TableNumberCell("${sec.wrong}", Modifier.weight(0.6f), color = CrimsonRed)
                    Text(
                        text = formatMarksCompact(sec.netScore),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = accent,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(0.95f)
                    )
                }
                HorizontalDivider(color = dividerColor, thickness = 0.6.dp)
            }

            // Total Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(totalBg)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Total",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = accent,
                    modifier = Modifier.weight(2.2f)
                )
                TableNumberCell("${scorecard.totalQuestions}", Modifier.weight(0.6f), bold = true)
                TableNumberCell("${scorecard.attempted}", Modifier.weight(0.6f), bold = true)
                TableNumberCell("${scorecard.correct}", Modifier.weight(0.6f), color = EmeraldSuccess, bold = true)
                TableNumberCell("${scorecard.wrong}", Modifier.weight(0.6f), color = CrimsonRed, bold = true)
                Text(
                    text = "${formatMarksCompact(scorecard.netScore)}/${formatMarksCompact(scorecard.maxPossibleScore)}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = accent,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    modifier = Modifier.weight(0.95f)
                )
            }
        }
    }
}

@Composable
private fun TableHeaderCell(
    text: String,
    modifier: Modifier,
    align: TextAlign = TextAlign.Center
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = align,
        modifier = modifier
    )
}

@Composable
private fun TableNumberCell(
    text: String,
    modifier: Modifier,
    color: Color = MaterialTheme.colorScheme.onSurface,
    bold: Boolean = false
) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        color = color,
        textAlign = TextAlign.Center,
        modifier = modifier
    )
}

/**
 * Detailed Question-Wise Audit Card showing Q.No, Question Code, Section, Question Preview,
 * Your Answer, Correct Answer, and color-coded Marks badge.
 */
@Composable
fun QuestionAuditCard(
    item: ExamQuestionItem,
    scheme: MarkingScheme,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier
) {
    val darkSurface = MaterialTheme.colorScheme.background.red < 0.2f
    val (icon, accentColor, chipBg, statusLabel) = when (item.outcome) {
        QuestionOutcome.CORRECT -> Quadruple(
            Icons.Filled.CheckCircle,
            EmeraldSuccess,
            if (darkSurface) EmeraldSuccess.copy(alpha = 0.2f) else EmeraldSoft,
            "Correct"
        )
        QuestionOutcome.WRONG -> Quadruple(
            Icons.Filled.Cancel,
            CrimsonRed,
            if (darkSurface) CrimsonRed.copy(alpha = 0.2f) else CrimsonSoft,
            "Wrong"
        )
        QuestionOutcome.BONUS -> Quadruple(
            Icons.Filled.Stars,
            AmberGold,
            if (darkSurface) AmberGold.copy(alpha = 0.22f) else AmberSoft,
            "Bonus"
        )
        QuestionOutcome.UNATTEMPTED -> Quadruple(
            Icons.Filled.RemoveCircleOutline,
            FooterCreditPrimary,
            if (darkSurface) MaterialTheme.colorScheme.surfaceVariant else BrandSurfaceTintLight,
            "Unattempted"
        )
        QuestionOutcome.KEY_MISSING -> Quadruple(
            Icons.Filled.HelpOutline,
            AmberGold,
            if (darkSurface) AmberGold.copy(alpha = 0.18f) else AmberSoft,
            "No Key"
        )
    }

    val marks = item.marksAwarded(scheme)
    val marksText = when {
        item.outcome == QuestionOutcome.BONUS -> "+${formatMarksCompact(marks)} Bonus"
        marks > 0.0 -> "+${formatMarksCompact(marks)}"
        marks < 0.0 -> formatMarksCompact(marks)
        else -> "0"
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onEdit)
            .testTag("exam_question_card_${item.number}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Top Row: Status Icon + Q.No + Code + Section + Marks Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = statusLabel,
                    tint = accentColor,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Q.${item.number}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                if (item.questionId.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (darkSurface) ExamPurple600.copy(alpha = 0.22f) else ExamLavender100
                    ) {
                        Text(
                            text = item.questionId,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (darkSurface) ExamLavender400 else ExamPurple700,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = item.section,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = chipBg
                ) {
                    Text(
                        text = marksText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = accentColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            // Optional Question Preview snippet
            if (item.questionPreview.isNotBlank()) {
                Text(
                    text = item.questionPreview,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Bottom Row: Your Answer vs Correct Answer + Edit button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AnswerPairTag(
                        label = "Your Ans",
                        value = item.chosenOption?.takeIf { !isUnattemptedToken(it) } ?: "—",
                        valueColor = when (item.outcome) {
                            QuestionOutcome.CORRECT -> EmeraldSuccess
                            QuestionOutcome.WRONG -> CrimsonRed
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                    AnswerPairTag(
                        label = "Correct",
                        value = item.correctOption?.takeIf { it.isNotBlank() } ?: "—",
                        valueColor = if (item.outcome == QuestionOutcome.BONUS) AmberGold else EmeraldSuccess
                    )
                }
                IconButton(
                    onClick = onEdit,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Edit,
                        contentDescription = "Edit question ${item.number}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AnswerPairTag(
    label: String,
    value: String,
    valueColor: Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = "$label:",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
