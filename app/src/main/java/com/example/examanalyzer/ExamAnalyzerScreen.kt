package com.example.examanalyzer

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.SfEditorContainer
import com.example.core.ui.SfPrivacyPill
import com.example.core.ui.SfStatusBanner
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CrimsonRed
import com.example.ui.theme.DeepNavy900
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.ExamLavender100
import com.example.ui.theme.ExamLavender200
import com.example.ui.theme.ExamLavender400
import com.example.ui.theme.ExamLavender50
import com.example.ui.theme.ExamPurple600
import com.example.ui.theme.ExamPurple700
import com.example.ui.theme.ExamPurpleDarkSurface
import com.example.ui.theme.PureWhite
import java.io.File
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExamAnalyzerScreen(
    container: SfEditorContainer,
    onBack: () -> Unit,
    onOpenPdfReader: (Long) -> Unit
) {
    val vm: ExamAnalyzerViewModel = viewModel(factory = ExamAnalyzerViewModel.Factory(container))
    val state by vm.uiState.collectAsStateWithLifecycle()
    val localDocs by container.repository.allDocuments.collectAsStateWithLifecycle(initialValue = emptyList())
    val localPdfs = remember(localDocs) { localDocs.filter { it.name.endsWith(".pdf", true) || it.name.endsWith(".txt", true) } }

    val darkSurface = MaterialTheme.colorScheme.background.red < 0.2f
    val purpleAccent = if (darkSurface) ExamLavender400 else ExamPurple600
    val lavenderBg = if (darkSurface) ExamPurpleDarkSurface else ExamLavender50
    val lavenderBorder = if (darkSurface) ExamPurple600.copy(alpha = 0.55f) else ExamLavender200

    var showPasteSheetDialog by remember { mutableStateOf(false) }
    var showPasteKeyDialog by remember { mutableStateOf(false) }
    var showLocalDocPicker by remember { mutableStateOf(false) }
    var editingQuestion by remember { mutableStateOf<ExamQuestionItem?>(null) }
    var showAddQuestionDialog by remember { mutableStateOf(false) }

    var customPosInput by remember(state.markingScheme.positiveMarks) {
        mutableStateOf(state.markingScheme.positiveMarks.toString())
    }
    var customNegInput by remember(state.markingScheme.negativeMarks) {
        mutableStateOf(state.markingScheme.negativeMarks.toString())
    }

    // SAF Picker for Response Sheet (PDF / HTML / TXT)
    val sheetFileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) vm.importResponseSheetFromUri(uri)
    }

    // Photo Picker for Scanned / Photographed Response Sheet (Offline ML Kit OCR)
    val sheetPhotoLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) vm.importResponseSheetFromImageUri(uri)
    }

    // SAF Picker for Optional Official Answer Key (PDF / TXT / CSV)
    val keyFileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) vm.importAnswerKeyFromUri(uri)
    }

    BackHandler(onBack = onBack)

    val filteredQuestions = remember(state.questions, state.activeFilter) {
        when (state.activeFilter) {
            QuestionFilter.ALL -> state.questions
            QuestionFilter.CORRECT -> state.questions.filter { it.outcome == QuestionOutcome.CORRECT }
            QuestionFilter.WRONG -> state.questions.filter { it.outcome == QuestionOutcome.WRONG }
            QuestionFilter.UNATTEMPTED -> state.questions.filter { it.outcome == QuestionOutcome.UNATTEMPTED }
            QuestionFilter.KEY_MISSING -> state.questions.filter { it.outcome == QuestionOutcome.KEY_MISSING }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Exam Response Sheet Analyzer", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "Offline Answer Evaluator & Scorecard",
                            style = MaterialTheme.typography.labelSmall,
                            color = purpleAccent
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("exam_analyzer_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (state.questions.isNotEmpty()) {
                        IconButton(
                            onClick = vm::clearSession,
                            modifier = Modifier.testTag("exam_analyzer_clear_btn")
                        ) {
                            Icon(Icons.Filled.DeleteSweep, contentDescription = "Reset session")
                        }
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Privacy pill
            item {
                SfPrivacyPill(text = "100% Offline Processing • No Cloud Upload")
            }

            if (state.isProcessing) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = lavenderBg,
                        border = BorderStroke(1.dp, lavenderBorder)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(
                                color = purpleAccent,
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.5.dp
                            )
                            Text("Analyzing response sheet locally on device…", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }

            state.errorMessage?.let { err ->
                item { SfStatusBanner(message = err, isError = true, onDismiss = vm::clearBanners) }
            }
            state.statusMessage?.let { ok ->
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SfStatusBanner(message = ok, isError = false, onDismiss = vm::clearBanners)
                        state.lastExportedPdfDocId?.let { exportedId ->
                            Button(
                                onClick = { onOpenPdfReader(exportedId) },
                                colors = ButtonDefaults.buttonColors(containerColor = ExamPurple600, contentColor = PureWhite),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Filled.PictureAsPdf, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Open Saved Scorecard PDF")
                            }
                        }
                    }
                }
            }

            // 1. Upload Response Sheet Card
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = lavenderBg),
                    border = BorderStroke(1.dp, lavenderBorder)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(ExamPurple600.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Filled.FactCheck, contentDescription = null, tint = purpleAccent)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("1. Load Exam Response Sheet", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    state.sourceFileName?.let { "Loaded: $it" }
                                        ?: "Supports CBT PDF, HTML, TXT, or Photo (Offline OCR)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = {
                                    sheetFileLauncher.launch(arrayOf("application/pdf", "text/html", "text/plain", "text/csv", "*/*"))
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = ExamPurple600, contentColor = PureWhite),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("exam_upload_sheet_btn")
                            ) {
                                Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Upload File")
                            }
                            OutlinedButton(
                                onClick = {
                                    sheetPhotoLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                border = BorderStroke(1.dp, purpleAccent.copy(alpha = 0.6f)),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("exam_upload_photo_btn")
                            ) {
                                Icon(Icons.Filled.PhotoCamera, contentDescription = null, tint = purpleAccent, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Photo OCR", color = purpleAccent)
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { showLocalDocPicker = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("exam_pick_local_btn")
                            ) {
                                Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Local PDF")
                            }
                            OutlinedButton(
                                onClick = { showPasteSheetDialog = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("exam_paste_sheet_btn")
                            ) {
                                Icon(Icons.Filled.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Paste Text")
                            }
                        }
                    }
                }
            }

            // 2. Optional Official Answer Key Card
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.Key, contentDescription = null, tint = purpleAccent, modifier = Modifier.size(20.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("2. Official Answer Key (Optional)", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    state.answerKeySourceName?.let { "Applied Key: $it" }
                                        ?: "Upload or paste if your sheet doesn't include correct answers.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { keyFileLauncher.launch(arrayOf("application/pdf", "text/plain", "text/csv", "*/*")) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("exam_upload_key_btn")
                            ) { Text("Upload Key File") }
                            OutlinedButton(
                                onClick = { showPasteKeyDialog = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("exam_paste_key_btn")
                            ) { Text("Paste Key") }
                        }
                    }
                }
            }

            // 3. Marking Scheme Configuration
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("3. Marking Scheme", style = MaterialTheme.typography.titleMedium)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(MarkingPreset.entries) { preset ->
                                FilterChip(
                                    selected = state.markingScheme.preset == preset,
                                    onClick = { vm.selectMarkingPreset(preset) },
                                    label = { Text(preset.label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = ExamPurple600.copy(alpha = 0.16f),
                                        selectedLabelColor = purpleAccent
                                    ),
                                    modifier = Modifier.testTag("exam_preset_${preset.name.lowercase()}")
                                )
                            }
                        }
                        if (state.markingScheme.preset == MarkingPreset.CUSTOM) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = customPosInput,
                                    onValueChange = { txt ->
                                        customPosInput = txt
                                        txt.toDoubleOrNull()?.let { pos ->
                                            vm.updateCustomMarks(pos, customNegInput.toDoubleOrNull() ?: 0.0)
                                        }
                                    },
                                    label = { Text("+ Correct") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = customNegInput,
                                    onValueChange = { txt ->
                                        customNegInput = txt
                                        txt.toDoubleOrNull()?.let { neg ->
                                            vm.updateCustomMarks(customPosInput.toDoubleOrNull() ?: 1.0, neg)
                                        }
                                    },
                                    label = { Text("- Wrong") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            // 4. Executive Estimated Scorecard Section
            state.scorecard?.let { card ->
                item {
                    ScorecardSummaryHero(
                        scorecard = card,
                        onExportPdf = vm::exportScorecardToPdf
                    )
                }

                // Section-wise Breakdown
                if (card.sections.isNotEmpty()) {
                    item {
                        Text("Section-Wise Breakdown", style = MaterialTheme.typography.titleLarge)
                    }
                    items(card.sections, key = { it.sectionName }) { sec ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(sec.sectionName, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        String.format(Locale.US, "%.2f / %.2f", sec.netScore, sec.maxScore),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = purpleAccent
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = {
                                        if (sec.maxScore > 0) (sec.netScore / sec.maxScore).toFloat().coerceIn(0f, 1f) else 0f
                                    },
                                    color = ExamPurple600,
                                    trackColor = ExamLavender100,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(7.dp)
                                        .clip(CircleShape)
                                )
                                Text(
                                    text = String.format(
                                        Locale.US,
                                        "Attempted %d/%d • Correct %d • Wrong %d • Skipped %d • Accuracy %.1f%%",
                                        sec.attempted, sec.totalQuestions, sec.correct, sec.wrong, sec.unattempted, sec.accuracyPercent
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // 5. Question-by-Question Audit & Verification
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Answer Audit (${state.questions.size})", style = MaterialTheme.typography.titleLarge)
                        TextButton(
                            onClick = { showAddQuestionDialog = true },
                            modifier = Modifier.testTag("exam_add_question_btn")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add Q")
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(QuestionFilter.entries) { filter ->
                            FilterChip(
                                selected = state.activeFilter == filter,
                                onClick = { vm.setFilter(filter) },
                                label = { Text(filter.label) }
                            )
                        }
                    }
                }

                items(filteredQuestions, key = { it.number }) { item ->
                    QuestionAuditRow(
                        item = item,
                        onEdit = { editingQuestion = item }
                    )
                }
            } ?: item {
                // Helpful Offline Quick-Start Guide when empty
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("How It Works (100% Offline)", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "• Upload any CBT response sheet (PDF, HTML, TXT) or a photo of an OMR/answer sheet.\n" +
                                "• SF Editor parses Question IDs, Chosen Options, Official Keys, and Sections locally on your phone.\n" +
                                "• Choose your exam marking scheme (SSC, JEE/NEET, RRB, UPSC, or Custom) to compute your Estimated Scorecard.\n" +
                                "• Tap any parsed question to review or edit, and export your full scorecard as a PDF.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = { showAddQuestionDialog = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Or Enter Questions Manually")
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    // Paste Response Sheet Text Dialog
    if (showPasteSheetDialog) {
        var pasted by remember { mutableStateOf("") }
        var titleText by remember { mutableStateOf(state.examTitle) }
        AlertDialog(
            onDismissRequest = { showPasteSheetDialog = false },
            title = { Text("Paste Response Sheet Text") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = titleText,
                        onValueChange = { titleText = it },
                        label = { Text("Exam Name (Optional)") },
                        placeholder = { Text("e.g., SSC CGL Tier-1") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = pasted,
                        onValueChange = { pasted = it },
                        label = { Text("Response Sheet Content") },
                        placeholder = {
                            Text("Example:\nSection: Reasoning\nQ.1 Chosen Option: 2 Correct Option: 2\nQ.2 Chosen Option: 1 Correct Option: 3\nQ.3 Status: Not Answered Correct Option: 4")
                        },
                        minLines = 6,
                        maxLines = 12,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("exam_paste_sheet_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = pasted.isNotBlank(),
                    onClick = {
                        showPasteSheetDialog = false
                        if (titleText.isNotBlank()) vm.updateExamTitle(titleText)
                        vm.analyzePastedResponseText(pasted, titleText.ifBlank { "Pasted Response Sheet" })
                    },
                    modifier = Modifier.testTag("exam_paste_sheet_confirm")
                ) { Text("Analyze Offline") }
            },
            dismissButton = { TextButton(onClick = { showPasteSheetDialog = false }) { Text("Cancel") } }
        )
    }

    // Paste Official Answer Key Dialog
    if (showPasteKeyDialog) {
        var keyText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPasteKeyDialog = false },
            title = { Text("Paste Official Answer Key") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Enter Question Number (or Question ID) and Correct Option pairs:",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = keyText,
                        onValueChange = { keyText = it },
                        placeholder = { Text("1: A\n2: C\n3: B\n4: D") },
                        minLines = 5,
                        maxLines = 10,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("exam_paste_key_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = keyText.isNotBlank(),
                    onClick = {
                        showPasteKeyDialog = false
                        vm.applyPastedAnswerKey(keyText)
                    },
                    modifier = Modifier.testTag("exam_paste_key_confirm")
                ) { Text("Apply Key") }
            },
            dismissButton = { TextButton(onClick = { showPasteKeyDialog = false }) { Text("Cancel") } }
        )
    }

    // Pick Local SF Editor PDF Dialog
    if (showLocalDocPicker) {
        AlertDialog(
            onDismissRequest = { showLocalDocPicker = false },
            title = { Text("Select Local PDF / TXT") },
            text = {
                if (localPdfs.isEmpty()) {
                    Text("No local PDFs found in Documents yet. Use Upload File to pick from device storage.")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        localPdfs.take(10).forEach { doc ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        showLocalDocPicker = false
                                        vm.importResponseSheetFromLocalFile(File(doc.filePath), doc.name)
                                    }
                            ) {
                                Text("${doc.name} (${doc.pageCount} pg)", modifier = Modifier.padding(12.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showLocalDocPicker = false }) { Text("Close") } }
        )
    }

    // Add / Edit Question Dialog
    val qToEdit = editingQuestion
    if (qToEdit != null || showAddQuestionDialog) {
        val nextNum = qToEdit?.number ?: ((state.questions.maxOfOrNull { it.number } ?: 0) + 1)
        var numInput by remember(qToEdit, showAddQuestionDialog) { mutableStateOf(nextNum.toString()) }
        var secInput by remember(qToEdit, showAddQuestionDialog) { mutableStateOf(qToEdit?.section ?: "General") }
        var chosenInput by remember(qToEdit, showAddQuestionDialog) { mutableStateOf(qToEdit?.chosenOption.orEmpty()) }
        var correctInput by remember(qToEdit, showAddQuestionDialog) { mutableStateOf(qToEdit?.correctOption.orEmpty()) }

        AlertDialog(
            onDismissRequest = { editingQuestion = null; showAddQuestionDialog = false },
            title = { Text(if (qToEdit != null) "Edit Question #${qToEdit.number}" else "Add Question Entry") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = numInput,
                        onValueChange = { if (it.all(Char::isDigit)) numInput = it },
                        label = { Text("Question Number") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = secInput,
                        onValueChange = { secInput = it },
                        label = { Text("Section / Subject") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = chosenInput,
                            onValueChange = { chosenInput = it.uppercase().take(6) },
                            label = { Text("Chosen (blank=skip)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = correctInput,
                            onValueChange = { correctInput = it.uppercase().take(6) },
                            label = { Text("Correct Key") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val n = numInput.toIntOrNull() ?: nextNum
                        vm.upsertQuestion(
                            ExamQuestionItem(
                                number = n,
                                questionId = qToEdit?.questionId.orEmpty(),
                                section = secInput.ifBlank { "General" },
                                chosenOption = chosenInput.trim().ifEmpty { null },
                                correctOption = correctInput.trim().ifEmpty { null }
                            )
                        )
                        editingQuestion = null
                        showAddQuestionDialog = false
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                Row {
                    if (qToEdit != null) {
                        TextButton(onClick = {
                            vm.deleteQuestion(qToEdit.number)
                            editingQuestion = null
                        }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                    }
                    TextButton(onClick = { editingQuestion = null; showAddQuestionDialog = false }) {
                        Text("Cancel")
                    }
                }
            }
        )
    }
}

@Composable
private fun ScorecardSummaryHero(
    scorecard: ExamScorecard,
    onExportPdf: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        shadowElevation = 4.dp,
        modifier = Modifier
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
                            text = "ESTIMATED SCORECARD",
                            style = MaterialTheme.typography.labelSmall,
                            color = ExamLavender200
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = scorecard.examTitle,
                            style = MaterialTheme.typography.titleLarge,
                            color = PureWhite,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color.White.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = String.format(Locale.US, "%.1f%%", scorecard.percentage),
                            style = MaterialTheme.typography.titleLarge,
                            color = PureWhite,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }

                // Big Net Score display
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = String.format(Locale.US, "%.2f", scorecard.netScore),
                        style = MaterialTheme.typography.displaySmall,
                        color = PureWhite
                    )
                    Text(
                        text = String.format(Locale.US, "/ %.2f marks", scorecard.maxPossibleScore),
                        style = MaterialTheme.typography.titleMedium,
                        color = ExamLavender200,
                        modifier = Modifier.padding(bottom = 5.dp)
                    )
                }

                // Metric Pills Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ScoreMetricPill("Correct", "${scorecard.correct}", EmeraldSuccess, Modifier.weight(1f))
                    ScoreMetricPill("Wrong", "${scorecard.wrong}", CrimsonRed, Modifier.weight(1f))
                    ScoreMetricPill("Skipped", "${scorecard.unattempted}", ExamLavender200, Modifier.weight(1f))
                    ScoreMetricPill("Accuracy", String.format(Locale.US, "%.0f%%", scorecard.accuracyPercent), AmberGold, Modifier.weight(1f))
                }

                Text(
                    text = String.format(
                        Locale.US,
                        "Positive: +%.2f  •  Negative Deduction: -%.2f  •  Attempted: %d / %d",
                        scorecard.positiveTotal,
                        scorecard.negativeDeduction,
                        scorecard.attempted,
                        scorecard.totalQuestions
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.9f)
                )

                Button(
                    onClick = onExportPdf,
                    colors = ButtonDefaults.buttonColors(containerColor = PureWhite, contentColor = ExamPurple700),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("exam_export_scorecard_pdf_btn")
                ) {
                    Icon(Icons.Filled.PictureAsPdf, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Save Estimated Scorecard as PDF", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun ScoreMetricPill(
    label: String,
    value: String,
    dotColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = Color.White.copy(alpha = 0.14f)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, style = MaterialTheme.typography.titleMedium, color = PureWhite)
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(dotColor))
                Text(label, style = MaterialTheme.typography.labelSmall, color = ExamLavender100, maxLines = 1)
            }
        }
    }
}

@Composable
private fun QuestionAuditRow(
    item: ExamQuestionItem,
    onEdit: () -> Unit
) {
    val (icon, tint, statusText) = when (item.outcome) {
        QuestionOutcome.CORRECT -> Triple(Icons.Filled.CheckCircle, EmeraldSuccess, "Correct")
        QuestionOutcome.WRONG -> Triple(Icons.Filled.Cancel, CrimsonRed, "Wrong")
        QuestionOutcome.UNATTEMPTED -> Triple(Icons.Filled.RemoveCircleOutline, MaterialTheme.colorScheme.onSurfaceVariant, "Skipped")
        QuestionOutcome.KEY_MISSING -> Triple(Icons.Filled.HelpOutline, AmberGold, "Needs Key")
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onEdit)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(icon, contentDescription = statusText, tint = tint, modifier = Modifier.size(22.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Q.${item.number} • ${item.section}",
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Chosen: ${item.chosenOption ?: "—"}   |   Official Key: ${item.correctOption ?: "—"}   •   $statusText",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onEdit, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Filled.Edit, contentDescription = "Edit question", modifier = Modifier.size(18.dp))
            }
        }
    }
}
