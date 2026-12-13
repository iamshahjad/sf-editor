package com.example.examanalyzer

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PictureAsPdf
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.SfEditorContainer
import com.example.core.storage.ExportOutputFormat
import com.example.core.ui.SfPrivacyPill
import com.example.core.ui.SfStatusBanner
import com.example.core.ui.rememberSingleImagePicker
import com.example.core.ui.takePersistableReadPermissionSafe
import com.example.ui.theme.ExamLavender200
import com.example.ui.theme.ExamLavender400
import com.example.ui.theme.ExamLavender50
import com.example.ui.theme.ExamPurple600
import com.example.ui.theme.ExamPurpleDarkSurface
import com.example.ui.theme.PureWhite

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExamAnalyzerScreen(
    container: SfEditorContainer,
    onBack: () -> Unit,
    onOpenPdfReader: (Long) -> Unit
) {
    val context = LocalContext.current
    val vm: ExamAnalyzerViewModel = viewModel(factory = ExamAnalyzerViewModel.Factory(container))
    val state by vm.uiState.collectAsStateWithLifecycle()

    val darkSurface = MaterialTheme.colorScheme.background.red < 0.2f
    val purpleAccent = if (darkSurface) ExamLavender400 else ExamPurple600
    val lavenderBg = if (darkSurface) ExamPurpleDarkSurface else ExamLavender50
    val lavenderBorder = if (darkSurface) ExamPurple600.copy(alpha = 0.55f) else ExamLavender200

    var showPasteSheetDialog by remember { mutableStateOf(false) }
    var showPasteKeyDialog by remember { mutableStateOf(false) }
    var showEditDetailsDialog by remember { mutableStateOf(false) }
    var editingQuestion by remember { mutableStateOf<ExamQuestionItem?>(null) }
    var showAddQuestionDialog by remember { mutableStateOf(false) }
    var showDownloadDialog by remember { mutableStateOf(false) }
    var showShareDialog by remember { mutableStateOf(false) }

    var customPosInput by remember(state.markingScheme.positiveMarks) {
        mutableStateOf(formatMarksCompact(state.markingScheme.positiveMarks))
    }
    var customNegInput by remember(state.markingScheme.negativeMarks) {
        mutableStateOf(formatMarksCompact(state.markingScheme.negativeMarks))
    }

    val allSupportedExamMimeTypes = remember {
        arrayOf("application/pdf", "text/html", "text/plain", "text/csv", "image/*", "*/*")
    }

    // SAF Picker for Response Sheet (PDF / HTML / Image / CSV / TXT)
    val sheetFileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            context.takePersistableReadPermissionSafe(uri)
            vm.importResponseSheetFromUri(uri)
        }
    }

    // Direct Native Android Photo Picker (with GetContent fallback) for Photographed Response Sheets
    val launchSheetPhotoPicker = rememberSingleImagePicker { uri ->
        vm.importResponseSheetFromImageUri(uri)
    }

    // SAF Picker for Optional Official Answer Key (PDF / HTML / Image / CSV / TXT)
    val keyFileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            context.takePersistableReadPermissionSafe(uri)
            vm.importAnswerKeyFromUri(uri)
        }
    }

    // SAF CreateDocument Launchers for Direct Device Download (PDF / PNG)
    val downloadPdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            vm.exportScorecardPdfToSaf(uri)
        }
    }

    val downloadPngLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("image/png")
    ) { uri ->
        if (uri != null) {
            vm.exportScorecardPngToSaf(uri)
        }
    }

    BackHandler(onBack = onBack)

    val filteredQuestions = remember(state.questions, state.activeFilter) {
        when (state.activeFilter) {
            QuestionFilter.ALL -> state.questions
            QuestionFilter.WRONG -> state.questions.filter { it.outcome == QuestionOutcome.WRONG }
            QuestionFilter.CORRECT -> state.questions.filter { it.outcome == QuestionOutcome.CORRECT }
            QuestionFilter.UNATTEMPTED -> state.questions.filter { it.outcome == QuestionOutcome.UNATTEMPTED }
            QuestionFilter.BONUS -> state.questions.filter { it.outcome == QuestionOutcome.BONUS }
            QuestionFilter.NO_KEY -> state.questions.filter { it.outcome == QuestionOutcome.KEY_MISSING }
        }
    }

    val filterCounts = remember(state.questions) {
        mapOf(
            QuestionFilter.ALL to state.questions.size,
            QuestionFilter.WRONG to state.questions.count { it.outcome == QuestionOutcome.WRONG },
            QuestionFilter.CORRECT to state.questions.count { it.outcome == QuestionOutcome.CORRECT },
            QuestionFilter.UNATTEMPTED to state.questions.count { it.outcome == QuestionOutcome.UNATTEMPTED },
            QuestionFilter.BONUS to state.questions.count { it.outcome == QuestionOutcome.BONUS },
            QuestionFilter.NO_KEY to state.questions.count { it.outcome == QuestionOutcome.KEY_MISSING }
        )
    }

    fun copyScorecardSummary(customMessage: String = "Scorecard summary copied to clipboard!") {
        val summary = vm.buildScorecardShareSummary()
        if (summary.isNotBlank()) {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText("Exam Scorecard Summary", summary))
            vm.showStatusMessage(customMessage)
        }
    }

    fun shareScorecard(format: ExportOutputFormat) {
        vm.exportScorecardForShare(format) { file, mime ->
            val shareIntent = container.fileManager.createShareIntent(file, mime)
            val launched = runCatching {
                context.startActivity(Intent.createChooser(shareIntent, "Share Exam Scorecard (${format.shortLabel})"))
            }.isSuccess
            if (!launched) {
                vm.exportScorecardToDevice(format)
                copyScorecardSummary("Share app unavailable — saved scorecard & copied summary to clipboard!")
            }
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

            val activeScorecard = state.scorecard

            if (activeScorecard != null) {
                // 1. Official Candidate & Exam Details Card RIGHT AT THE VERY TOP of the Scorecard
                item {
                    CandidateExamDetailsCard(
                        details = activeScorecard.candidateDetails,
                        fallbackExamTitle = activeScorecard.examTitle,
                        onEditClick = { showEditDetailsDialog = true }
                    )
                }

                // 2. Hero Score Summary Card (Total / Max, %, Accuracy, Status Pills, Top Download & Share)
                item {
                    ScorecardSummaryHeroCard(
                        scorecard = activeScorecard,
                        onDownloadScorecard = { showDownloadDialog = true },
                        onShareScorecard = { showShareDialog = true }
                    )
                }

                // 3. Section-Wise Performance Table
                if (activeScorecard.sections.isNotEmpty()) {
                    item {
                        SectionPerformanceTableCard(scorecard = activeScorecard)
                    }
                }

                // 4. Marking Scheme Presets (live recalculation)
                item {
                    MarkingSchemeCard(
                        markingScheme = state.markingScheme,
                        purpleAccent = purpleAccent,
                        customPosInput = customPosInput,
                        customNegInput = customNegInput,
                        onSelectPreset = vm::selectMarkingPreset,
                        onCustomPosChange = { txt ->
                            customPosInput = txt
                            txt.toDoubleOrNull()?.let { pos ->
                                vm.updateCustomMarks(pos, customNegInput.toDoubleOrNull() ?: 0.0)
                            }
                        },
                        onCustomNegChange = { txt ->
                            customNegInput = txt
                            txt.toDoubleOrNull()?.let { neg ->
                                vm.updateCustomMarks(customPosInput.toDoubleOrNull() ?: 1.0, neg)
                            }
                        }
                    )
                }

                // 5. Source & Official Answer Key Controls (always accessible to apply a key or load a new sheet)
                item {
                    ResponseSheetUploadCard(
                        sourceFileName = state.sourceFileName,
                        purpleAccent = purpleAccent,
                        lavenderBg = lavenderBg,
                        lavenderBorder = lavenderBorder,
                        title = "Load Another Response Sheet",
                        onUploadFile = {
                            sheetFileLauncher.launch(allSupportedExamMimeTypes)
                        },
                        onPhotoOcr = launchSheetPhotoPicker,
                        onLocalPdf = { sheetFileLauncher.launch(arrayOf("application/pdf")) },
                        onPasteText = { showPasteSheetDialog = true }
                    )
                }
                item {
                    OfficialAnswerKeyCard(
                        answerKeySourceName = state.answerKeySourceName,
                        purpleAccent = purpleAccent,
                        title = "Official Answer Key (Optional)",
                        onUploadKey = {
                            keyFileLauncher.launch(allSupportedExamMimeTypes)
                        },
                        onPasteKey = { showPasteKeyDialog = true }
                    )
                }

                // 6. Question-Wise Audit List
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Question-Wise Audit (${state.questions.size})",
                            style = MaterialTheme.typography.titleLarge
                        )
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
                            val count = filterCounts[filter] ?: 0
                            FilterChip(
                                selected = state.activeFilter == filter,
                                onClick = { vm.setFilter(filter) },
                                label = { Text("${filter.label} ($count)") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ExamPurple600.copy(alpha = 0.16f),
                                    selectedLabelColor = purpleAccent
                                ),
                                modifier = Modifier.testTag("exam_filter_${filter.name.lowercase()}")
                            )
                        }
                    }
                }

                items(filteredQuestions, key = { it.number }) { item ->
                    QuestionAuditCard(
                        item = item,
                        scheme = state.markingScheme,
                        onEdit = { editingQuestion = item }
                    )
                }

                // 7. Prominent Bottom Download & Share Scorecard Action Bar
                item {
                    ScorecardBottomActionBar(
                        onDownloadScorecard = { showDownloadDialog = true },
                        onShareScorecard = { showShareDialog = true }
                    )
                }
            } else {
                // Empty / Setup State
                item {
                    ResponseSheetUploadCard(
                        sourceFileName = state.sourceFileName,
                        purpleAccent = purpleAccent,
                        lavenderBg = lavenderBg,
                        lavenderBorder = lavenderBorder,
                        title = "1. Load Exam Response Sheet",
                        onUploadFile = {
                            sheetFileLauncher.launch(allSupportedExamMimeTypes)
                        },
                        onPhotoOcr = launchSheetPhotoPicker,
                        onLocalPdf = { sheetFileLauncher.launch(arrayOf("application/pdf")) },
                        onPasteText = { showPasteSheetDialog = true }
                    )
                }

                item {
                    OfficialAnswerKeyCard(
                        answerKeySourceName = state.answerKeySourceName,
                        purpleAccent = purpleAccent,
                        title = "2. Official Answer Key (Optional)",
                        onUploadKey = {
                            keyFileLauncher.launch(allSupportedExamMimeTypes)
                        },
                        onPasteKey = { showPasteKeyDialog = true }
                    )
                }

                item {
                    MarkingSchemeCard(
                        markingScheme = state.markingScheme,
                        purpleAccent = purpleAccent,
                        customPosInput = customPosInput,
                        customNegInput = customNegInput,
                        title = "3. Marking Scheme",
                        onSelectPreset = vm::selectMarkingPreset,
                        onCustomPosChange = { txt ->
                            customPosInput = txt
                            txt.toDoubleOrNull()?.let { pos ->
                                vm.updateCustomMarks(pos, customNegInput.toDoubleOrNull() ?: 0.0)
                            }
                        },
                        onCustomNegChange = { txt ->
                            customNegInput = txt
                            txt.toDoubleOrNull()?.let { neg ->
                                vm.updateCustomMarks(customPosInput.toDoubleOrNull() ?: 1.0, neg)
                            }
                        }
                    )
                }

                item {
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
                                "• Evaluates PDF, saved webpage HTML, Photos/Images (offline OCR), CSV/TXT & pasted text for BSEB STET, Examina Infotech, TCS iON, NTA, RRB, SSC, JEE/NEET, UPSC & IBPS.\n" +
                                    "• Automatically detects green-highlighted answers in color-coded PDFs, HTML & photos, maps NTA Option IDs, and supports Bonus/Dropped (*) & multi-correct keys.\n" +
                                    "• Generates a complete Scorecard with Section-Wise Performance and Question-Wise Audit—ready to Download (PDF/PNG) or Share instantly.",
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
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    // Download Scorecard Format Dialog (PDF / PNG / Quick Save)
    if (showDownloadDialog) {
        ScorecardDownloadFormatDialog(
            onDismiss = { showDownloadDialog = false },
            onSavePdfToDevice = { vm.exportScorecardToDevice(ExportOutputFormat.PDF) },
            onSavePngToDevice = { vm.exportScorecardToDevice(ExportOutputFormat.PNG) },
            onSaveJpegToDevice = { vm.exportScorecardToDevice(ExportOutputFormat.JPEG) }
        )
    }

    // Share Scorecard Format Dialog (PDF / PNG / JPEG / Copy Summary)
    if (showShareDialog) {
        ScorecardShareFormatDialog(
            onDismiss = { showShareDialog = false },
            onSharePdf = { shareScorecard(ExportOutputFormat.PDF) },
            onSharePng = { shareScorecard(ExportOutputFormat.PNG) },
            onShareJpeg = { shareScorecard(ExportOutputFormat.JPEG) },
            onCopySummary = ::copyScorecardSummary
        )
    }

    // Edit Candidate & Exam Details Dialog
    if (showEditDetailsDialog) {
        EditCandidateDetailsDialog(
            initial = state.candidateDetails,
            fallbackExamTitle = state.examTitle,
            onDismiss = { showEditDetailsDialog = false },
            onSave = { updated ->
                vm.updateCandidateDetails(updated)
                showEditDetailsDialog = false
            }
        )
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
                        placeholder = { Text("e.g., BSEB STET - 2026") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = pasted,
                        onValueChange = { pasted = it },
                        label = { Text("Response Sheet Content") },
                        placeholder = {
                            Text("Example:\nCandidate Name: SHAMA PERWEEN\nRoll No.: 123456\nQuestion No. 1 (Hist_101)\nSelected Answer: Option 2\nCorrect Answer: Option 2")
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
                        "Enter Question Number (or Question Code) and Correct Option pairs (supports multi-correct or Drop/Bonus):",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = keyText,
                        onValueChange = { keyText = it },
                        placeholder = { Text("1: Option 2\n2: Option 3, Option 4\n3: Drop\n4: A") },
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

    // Add / Edit Question Dialog
    val qToEdit = editingQuestion
    if (qToEdit != null || showAddQuestionDialog) {
        val nextNum = qToEdit?.number ?: ((state.questions.maxOfOrNull { it.number } ?: 0) + 1)
        var numInput by remember(qToEdit, showAddQuestionDialog) { mutableStateOf(nextNum.toString()) }
        var codeInput by remember(qToEdit, showAddQuestionDialog) { mutableStateOf(qToEdit?.questionId.orEmpty()) }
        var secInput by remember(qToEdit, showAddQuestionDialog) { mutableStateOf(qToEdit?.section ?: "General") }
        var previewInput by remember(qToEdit, showAddQuestionDialog) { mutableStateOf(qToEdit?.questionPreview.orEmpty()) }
        var chosenInput by remember(qToEdit, showAddQuestionDialog) { mutableStateOf(qToEdit?.chosenOption.orEmpty()) }
        var correctInput by remember(qToEdit, showAddQuestionDialog) { mutableStateOf(qToEdit?.correctOption.orEmpty()) }

        AlertDialog(
            onDismissRequest = { editingQuestion = null; showAddQuestionDialog = false },
            title = { Text(if (qToEdit != null) "Edit Question #${qToEdit.number}" else "Add Question Entry") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = numInput,
                            onValueChange = { if (it.all(Char::isDigit)) numInput = it },
                            label = { Text("Q. No") },
                            singleLine = true,
                            modifier = Modifier.weight(0.75f)
                        )
                        OutlinedTextField(
                            value = codeInput,
                            onValueChange = { codeInput = it },
                            label = { Text("Code (Optional)") },
                            placeholder = { Text("e.g. Hist_101") },
                            singleLine = true,
                            modifier = Modifier.weight(1.25f)
                        )
                    }
                    OutlinedTextField(
                        value = secInput,
                        onValueChange = { secInput = it },
                        label = { Text("Section / Subject") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = previewInput,
                        onValueChange = { previewInput = it },
                        label = { Text("Question Preview (Optional)") },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = chosenInput,
                            onValueChange = { chosenInput = it.take(16) },
                            label = { Text("Your Ans") },
                            placeholder = { Text("Option 1 / A") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = correctInput,
                            onValueChange = { correctInput = it.take(24) },
                            label = { Text("Correct Key") },
                            placeholder = { Text("2 / 3,4 / Drop") },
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
                                questionId = codeInput.trim(),
                                questionPreview = previewInput.trim(),
                                section = secInput.trim().ifBlank { "General" },
                                chosenOption = chosenInput.trim().ifEmpty { null },
                                correctOption = correctInput.trim().ifEmpty { null },
                                statusText = qToEdit?.statusText.orEmpty()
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
private fun ResponseSheetUploadCard(
    sourceFileName: String?,
    purpleAccent: androidx.compose.ui.graphics.Color,
    lavenderBg: androidx.compose.ui.graphics.Color,
    lavenderBorder: androidx.compose.ui.graphics.Color,
    title: String,
    onUploadFile: () -> Unit,
    onPhotoOcr: () -> Unit,
    onLocalPdf: () -> Unit,
    onPasteText: () -> Unit
) {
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
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        sourceFileName?.let { "Loaded: $it" }
                            ?: "Supports PDF, HTML, Image/Photo OCR, CSV/TXT & Pasted Text",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = onUploadFile,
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
                    onClick = onPhotoOcr,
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
                    onClick = onLocalPdf,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("exam_pick_local_btn")
                ) {
                    Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Local PDF")
                }
                OutlinedButton(
                    onClick = onPasteText,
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

@Composable
private fun OfficialAnswerKeyCard(
    answerKeySourceName: String?,
    purpleAccent: androidx.compose.ui.graphics.Color,
    title: String,
    onUploadKey: () -> Unit,
    onPasteKey: () -> Unit
) {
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
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        answerKeySourceName?.let { "Applied Key: $it" }
                            ?: "Upload or paste if your sheet doesn't include correct answers.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onUploadKey,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("exam_upload_key_btn")
                ) { Text("Upload Key File") }
                OutlinedButton(
                    onClick = onPasteKey,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("exam_paste_key_btn")
                ) { Text("Paste Key") }
            }
        }
    }
}

@Composable
private fun MarkingSchemeCard(
    markingScheme: MarkingScheme,
    purpleAccent: androidx.compose.ui.graphics.Color,
    customPosInput: String,
    customNegInput: String,
    title: String = "Marking Scheme",
    onSelectPreset: (MarkingPreset) -> Unit,
    onCustomPosChange: (String) -> Unit,
    onCustomNegChange: (String) -> Unit
) {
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
            Text(title, style = MaterialTheme.typography.titleMedium)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(MarkingPreset.entries) { preset ->
                    FilterChip(
                        selected = markingScheme.preset == preset,
                        onClick = { onSelectPreset(preset) },
                        label = { Text(preset.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ExamPurple600.copy(alpha = 0.16f),
                            selectedLabelColor = purpleAccent
                        ),
                        modifier = Modifier.testTag("exam_preset_${preset.name.lowercase()}")
                    )
                }
            }
            if (markingScheme.preset == MarkingPreset.CUSTOM) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = customPosInput,
                        onValueChange = onCustomPosChange,
                        label = { Text("+ Correct") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = customNegInput,
                        onValueChange = onCustomNegChange,
                        label = { Text("- Wrong") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}
