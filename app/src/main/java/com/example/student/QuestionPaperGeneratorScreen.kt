package com.example.student

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.SfEditorContainer
import com.example.core.storage.ExportOutputFormat
import com.example.core.storage.ExportSource
import com.example.core.storage.ExportSourceKind
import com.example.core.ui.InSectionResultExportSheet
import com.example.core.ui.SfStatusBanner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.ceil

data class PaperQuestionItem(
    val text: String,
    val marks: Int,
    val isMcq: Boolean,
    val optionA: String = "",
    val optionB: String = "",
    val optionC: String = "",
    val optionD: String = ""
)

enum class AnswerSheetStyle(val label: String) {
    BLANK_OMR("Blank OMR Bubble Sheet"),
    LINED_BOOKLET("Ruled Exam Answer Sheet")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuestionPaperGeneratorScreen(
    container: SfEditorContainer,
    onBack: () -> Unit,
    onOpenReader: (Long) -> Unit
) {
    BackHandler { onBack() }
    val scope = rememberCoroutineScope()

    var activeTab by remember { mutableIntStateOf(0) } // 0 = Question Paper, 1 = Answer Sheet

    // Question Paper State
    var instituteName by remember { mutableStateOf("Model Public Academy") }
    var examTitle by remember { mutableStateOf("Unit Assessment Examination 2026") }
    var subjectName by remember { mutableStateOf("General Studies / Science") }
    var timeAllowed by remember { mutableStateOf("2 Hours") }
    var instructions by remember { mutableStateOf("All questions are compulsory. Write neatly and legibly.") }
    var questions by remember {
        mutableStateOf(
            listOf(
                PaperQuestionItem(
                    text = "Which article of the Indian Constitution guarantees Right to Equality?",
                    marks = 2,
                    isMcq = true,
                    optionA = "Article 12",
                    optionB = "Article 14",
                    optionC = "Article 19",
                    optionD = "Article 21"
                ),
                PaperQuestionItem(
                    text = "Explain the principle of conservation of energy with two practical examples.",
                    marks = 5,
                    isMcq = false
                )
            )
        )
    }
    var showAddQuestionDialog by remember { mutableStateOf(false) }

    // Answer Sheet State
    var sheetStyle by remember { mutableStateOf(AnswerSheetStyle.BLANK_OMR) }
    var sheetTitle by remember { mutableStateOf("OMR / Examination Answer Sheet") }
    var omrQuestions by remember { mutableIntStateOf(50) }
    var omrOptions by remember { mutableIntStateOf(4) }
    var linedPages by remember { mutableIntStateOf(2) }

    var statusMsg by remember { mutableStateOf<String?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var exportSource by remember { mutableStateOf<ExportSource?>(null) }

    val totalMarks = remember(questions) { questions.sumOf { it.marks } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Paper & Answer Sheet Maker", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("paper_maker_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            TabRow(selectedTabIndex = activeTab) {
                Tab(
                    selected = activeTab == 0,
                    onClick = { activeTab = 0 },
                    text = { Text("Question Paper") },
                    modifier = Modifier.testTag("tab_question_paper")
                )
                Tab(
                    selected = activeTab == 1,
                    onClick = { activeTab = 1 },
                    text = { Text("Answer Sheet") },
                    modifier = Modifier.testTag("tab_answer_sheet")
                )
            }

            if (activeTab == 0) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    errorMsg?.let { item { SfStatusBanner(it, isError = true, onDismiss = { errorMsg = null }) } }
                    statusMsg?.let { item { SfStatusBanner(it, isError = false, onDismiss = { statusMsg = null }) } }

                    item {
                        Card(shape = RoundedCornerShape(14.dp)) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Exam Header Details", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                OutlinedTextField(value = instituteName, onValueChange = { instituteName = it }, label = { Text("School / Institute Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(value = examTitle, onValueChange = { examTitle = it }, label = { Text("Exam Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(value = subjectName, onValueChange = { subjectName = it }, label = { Text("Subject") }, singleLine = true, modifier = Modifier.weight(1.3f))
                                    OutlinedTextField(value = timeAllowed, onValueChange = { timeAllowed = it }, label = { Text("Time") }, singleLine = true, modifier = Modifier.weight(0.7f))
                                }
                                OutlinedTextField(value = instructions, onValueChange = { instructions = it }, label = { Text("General Instructions") }, maxLines = 2, modifier = Modifier.fillMaxWidth())
                                Text("Total Marks: $totalMarks • Questions: ${questions.size}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }

                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Questions (${questions.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            OutlinedButton(
                                onClick = { showAddQuestionDialog = true },
                                modifier = Modifier.testTag("paper_add_question_btn")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Add Question")
                            }
                        }
                    }

                    itemsIndexed(questions) { idx, q ->
                        Card(shape = RoundedCornerShape(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        "Q${idx + 1}. ${q.text}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    if (q.isMcq) {
                                        Text(
                                            "(A) ${q.optionA}   (B) ${q.optionB}   (C) ${q.optionC}   (D) ${q.optionD}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        "${if (q.isMcq) "MCQ" else "Descriptive"} • ${q.marks} Marks",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                IconButton(onClick = { questions = questions.filterIndexed { i, _ -> i != idx } }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Delete question")
                                }
                            }
                        }
                    }

                    item {
                        Button(
                            onClick = {
                                if (questions.isEmpty()) {
                                    errorMsg = "Add at least one question before generating the PDF."
                                    return@Button
                                }
                                scope.launch {
                                    runCatching {
                                        val out = container.fileManager.createUniqueFile(
                                            container.fileManager.documentsDir,
                                            "QuestionPaper_${subjectName.take(16).replace(" ", "_")}",
                                            "pdf"
                                        )
                                        val pages = generateQuestionPaperPdf(
                                            institute = instituteName,
                                            examTitle = examTitle,
                                            subject = subjectName,
                                            time = timeAllowed,
                                            totalMarks = totalMarks,
                                            instructions = instructions,
                                            questions = questions,
                                            outputFile = out
                                        )
                                        val doc = container.repository.registerLocalFile(out, out.name, "application/pdf", pages)
                                        exportSource = ExportSource(
                                            title = "Printable Question Paper Ready",
                                            summary = "${doc.name} • $pages page(s) • $totalMarks Marks",
                                            baseName = out.nameWithoutExtension,
                                            files = listOf(out),
                                            sourceKind = ExportSourceKind.PDF,
                                            defaultFormat = ExportOutputFormat.PDF,
                                            savedDocumentId = doc.id,
                                            pageCount = pages
                                        )
                                    }.onFailure { errorMsg = it.localizedMessage ?: "PDF generation failed." }
                                }
                            },
                            modifier = Modifier.fillMaxWidth().testTag("paper_generate_pdf_btn")
                        ) {
                            Icon(Icons.Filled.PictureAsPdf, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Generate Printable Question Paper PDF")
                        }
                    }
                }
            } else {
                // Tab 2: Blank OMR / Ruled Answer Sheet Generator
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    errorMsg?.let { item { SfStatusBanner(it, isError = true, onDismiss = { errorMsg = null }) } }
                    statusMsg?.let { item { SfStatusBanner(it, isError = false, onDismiss = { statusMsg = null }) } }

                    item {
                        Text("Answer Sheet Template", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AnswerSheetStyle.entries.forEach { st ->
                                FilterChip(
                                    selected = sheetStyle == st,
                                    onClick = { sheetStyle = st },
                                    label = { Text(st.label) }
                                )
                            }
                        }
                    }

                    item {
                        Card(shape = RoundedCornerShape(14.dp)) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = sheetTitle,
                                    onValueChange = { sheetTitle = it },
                                    label = { Text("Sheet Header Title") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                if (sheetStyle == AnswerSheetStyle.BLANK_OMR) {
                                    Text("Number of Questions", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf(20, 50, 100, 150).forEach { count ->
                                            FilterChip(
                                                selected = omrQuestions == count,
                                                onClick = { omrQuestions = count },
                                                label = { Text("$count Qs") }
                                            )
                                        }
                                    }
                                    Text("Bubble Options per Question", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        FilterChip(selected = omrOptions == 4, onClick = { omrOptions = 4 }, label = { Text("4 Options (A–D)") })
                                        FilterChip(selected = omrOptions == 5, onClick = { omrOptions = 5 }, label = { Text("5 Options (A–E)") })
                                    }
                                } else {
                                    Text("Number of Ruled Pages", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf(1, 2, 4, 6, 8).forEach { p ->
                                            FilterChip(
                                                selected = linedPages == p,
                                                onClick = { linedPages = p },
                                                label = { Text("$p Pages") }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Button(
                            onClick = {
                                scope.launch {
                                    runCatching {
                                        val prefix = if (sheetStyle == AnswerSheetStyle.BLANK_OMR) "OMR_Sheet_${omrQuestions}Q" else "Ruled_AnswerSheet_${linedPages}P"
                                        val out = container.fileManager.createUniqueFile(
                                            container.fileManager.documentsDir,
                                            prefix,
                                            "pdf"
                                        )
                                        val pages = if (sheetStyle == AnswerSheetStyle.BLANK_OMR) {
                                            generateBlankOmrSheetPdf(sheetTitle, omrQuestions, omrOptions, out)
                                        } else {
                                            generateRuledAnswerSheetPdf(sheetTitle, linedPages, out)
                                        }
                                        val doc = container.repository.registerLocalFile(out, out.name, "application/pdf", pages)
                                        exportSource = ExportSource(
                                            title = "Printable Answer Sheet Ready",
                                            summary = "${doc.name} • $pages page(s) A4",
                                            baseName = out.nameWithoutExtension,
                                            files = listOf(out),
                                            sourceKind = ExportSourceKind.PDF,
                                            defaultFormat = ExportOutputFormat.PDF,
                                            savedDocumentId = doc.id,
                                            pageCount = pages
                                        )
                                    }.onFailure { errorMsg = it.localizedMessage ?: "Failed to build answer sheet." }
                                }
                            },
                            modifier = Modifier.fillMaxWidth().testTag("answer_sheet_generate_btn")
                        ) {
                            Icon(Icons.Filled.PictureAsPdf, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Generate Printable Answer Sheet PDF")
                        }
                    }
                }
            }
        }
    }

    if (showAddQuestionDialog) {
        var qText by remember { mutableStateOf("") }
        var qMarks by remember { mutableStateOf("2") }
        var isMcq by remember { mutableStateOf(true) }
        var optA by remember { mutableStateOf("") }
        var optB by remember { mutableStateOf("") }
        var optC by remember { mutableStateOf("") }
        var optD by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddQuestionDialog = false },
            title = { Text("Add Question") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = isMcq, onClick = { isMcq = true }, label = { Text("MCQ") })
                        FilterChip(selected = !isMcq, onClick = { isMcq = false }, label = { Text("Descriptive") })
                    }
                    OutlinedTextField(value = qText, onValueChange = { qText = it }, label = { Text("Question (English or Hindi)") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = qMarks, onValueChange = { qMarks = it.filter(Char::isDigit) }, label = { Text("Marks") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    if (isMcq) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(value = optA, onValueChange = { optA = it }, label = { Text("Option A") }, singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = optB, onValueChange = { optB = it }, label = { Text("Option B") }, singleLine = true, modifier = Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(value = optC, onValueChange = { optC = it }, label = { Text("Option C") }, singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = optD, onValueChange = { optD = it }, label = { Text("Option D") }, singleLine = true, modifier = Modifier.weight(1f))
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = qText.isNotBlank(),
                    onClick = {
                        questions = questions + PaperQuestionItem(
                            text = qText.trim(),
                            marks = qMarks.toIntOrNull()?.coerceAtLeast(1) ?: 1,
                            isMcq = isMcq,
                            optionA = optA.trim(),
                            optionB = optB.trim(),
                            optionC = optC.trim(),
                            optionD = optD.trim()
                        )
                        showAddQuestionDialog = false
                    }
                ) { Text("Add") }
            },
            dismissButton = {
                TextButton(onClick = { showAddQuestionDialog = false }) { Text("Cancel") }
            }
        )
    }

    exportSource?.let { src ->
        InSectionResultExportSheet(
            source = src,
            container = container,
            onDismiss = { exportSource = null },
            onOpenInViewer = { docId ->
                exportSource = null
                onOpenReader(docId)
            }
        )
    }
}

private suspend fun generateQuestionPaperPdf(
    institute: String,
    examTitle: String,
    subject: String,
    time: String,
    totalMarks: Int,
    instructions: String,
    questions: List<PaperQuestionItem>,
    outputFile: File
): Int = withContext(Dispatchers.IO) {
    val pageW = 595
    val pageH = 842
    val margin = 42f
    val contentW = (pageW - margin * 2).toInt()

    val headerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        textSize = 15.5f
        typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    val subHeaderPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(30, 41, 59)
        textSize = 11.5f
        typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    val metaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(30, 41, 59)
        textSize = 10.5f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }
    val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        textSize = 11.2f
    }
    val linePaint = Paint().apply {
        color = Color.rgb(51, 65, 85)
        strokeWidth = 1.2f
    }

    val pdfDoc = PdfDocument()
    var pageNum = 1
    var page = pdfDoc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
    var canvas = page.canvas
    canvas.drawColor(Color.WHITE)

    // Exam Paper Header Block on Page 1
    var y = 50f
    canvas.drawText(institute.uppercase(), pageW / 2f, y, headerPaint)
    y += 20f
    canvas.drawText(examTitle, pageW / 2f, y, subHeaderPaint)
    y += 22f
    canvas.drawText("Subject: $subject", margin, y, metaPaint)
    val rightMeta = "Time: $time   |   Max Marks: $totalMarks"
    canvas.drawText(rightMeta, pageW - margin - metaPaint.measureText(rightMeta), y, metaPaint)
    y += 10f
    canvas.drawLine(margin, y, pageW - margin, y, linePaint)
    y += 14f

    if (instructions.isNotBlank()) {
        val instLayout = StaticLayout.Builder
            .obtain("Instructions: $instructions", 0, "Instructions: $instructions".length, bodyPaint, contentW)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .build()
        canvas.save()
        canvas.translate(margin, y)
        instLayout.draw(canvas)
        canvas.restore()
        y += instLayout.height + 12f
        canvas.drawLine(margin, y, pageW - margin, y, linePaint)
        y += 16f
    }

    try {
        questions.forEachIndexed { idx, q ->
            val blockText = buildString {
                append("Q${idx + 1}. ${q.text}   [${q.marks} Marks]")
                if (q.isMcq) {
                    append("\n    (A) ${q.optionA.ifBlank { "____" }}      (B) ${q.optionB.ifBlank { "____" }}")
                    append("\n    (C) ${q.optionC.ifBlank { "____" }}      (D) ${q.optionD.ifBlank { "____" }}")
                }
            }
            val layout = StaticLayout.Builder
                .obtain(blockText, 0, blockText.length, bodyPaint, contentW)
                .setLineSpacing(3.5f, 1.0f)
                .build()

            if (y + layout.height > pageH - 48f) {
                pdfDoc.finishPage(page)
                pageNum++
                page = pdfDoc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
                canvas = page.canvas
                canvas.drawColor(Color.WHITE)
                y = 48f
            }

            canvas.save()
            canvas.translate(margin, y)
            layout.draw(canvas)
            canvas.restore()
            y += layout.height + 14f
        }
        pdfDoc.finishPage(page)
        FileOutputStream(outputFile).use { pdfDoc.writeTo(it) }
        pageNum
    } finally {
        pdfDoc.close()
    }
}

private suspend fun generateBlankOmrSheetPdf(
    title: String,
    questionCount: Int,
    optionsCount: Int,
    outputFile: File
): Int = withContext(Dispatchers.IO) {
    val pageW = 595
    val pageH = 842
    val pdfDoc = PdfDocument()
    val page = pdfDoc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, 1).create())
    val canvas: Canvas = page.canvas
    canvas.drawColor(Color.WHITE)

    val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(30, 27, 75)
        textSize = 15f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        textSize = 9.5f
    }
    val bubbleStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(76, 29, 149)
        style = Paint.Style.STROKE
        strokeWidth = 1.1f
    }
    val bubbleLetterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(76, 29, 149)
        textSize = 7.2f
        textAlign = Paint.Align.CENTER
    }
    val boxStroke = Paint().apply {
        color = Color.rgb(51, 65, 85)
        style = Paint.Style.STROKE
        strokeWidth = 1f
    }
    val fiducialPaint = Paint().apply {
        color = Color.BLACK
        style = Paint.Style.FILL
    }

    // 4 Corner Alignment Fiducial Squares (helps OMR Sheet Checker align accurately)
    canvas.drawRect(22f, 22f, 36f, 36f, fiducialPaint)
    canvas.drawRect(pageW - 36f, 22f, pageW - 22f, 36f, fiducialPaint)
    canvas.drawRect(22f, pageH - 36f, 36f, pageH - 22f, fiducialPaint)
    canvas.drawRect(pageW - 36f, pageH - 36f, pageW - 22f, pageH - 22f, fiducialPaint)

    // Header
    canvas.drawText(title.uppercase(), pageW / 2f, 44f, titlePaint)
    canvas.drawRect(44f, 56f, pageW - 44f, 118f, boxStroke)
    canvas.drawText("Candidate Name: ___________________________________   Date: ___________", 54f, 78f, labelPaint)
    canvas.drawText("Roll No.: ___________________   Booklet Set: [ A ] [ B ] [ C ] [ D ]   Sign: _________", 54f, 104f, labelPaint)

    // Bubble Grid Area
    val gridLeft = 44f
    val gridTop = 136f
    val gridRight = pageW - 44f
    val gridBottom = pageH - 48f
    canvas.drawRect(gridLeft, gridTop, gridRight, gridBottom, boxStroke)

    val cols = when {
        questionCount <= 25 -> 1
        questionCount <= 60 -> 2
        questionCount <= 120 -> 4
        else -> 5
    }
    val rowsPerCol = ceil(questionCount.toDouble() / cols).toInt().coerceAtLeast(1)
    val colW = (gridRight - gridLeft) / cols
    val rowH = ((gridBottom - gridTop - 16f) / rowsPerCol).coerceIn(13f, 26f)
    val letters = listOf("A", "B", "C", "D", "E").take(optionsCount.coerceIn(4, 5))
    val radius = (minOf(rowH * 0.34f, (colW * 0.72f) / (letters.size * 2.5f))).coerceIn(4.5f, 8.2f)

    for (q in 0 until questionCount) {
        val c = q / rowsPerCol
        val r = q % rowsPerCol
        val xStart = gridLeft + c * colW
        val cy = gridTop + 14f + r * rowH + rowH / 2f
        if (cy + radius > gridBottom) continue

        canvas.drawText("${q + 1}.", xStart + 6f, cy + 3f, labelPaint)
        val bubblesX = xStart + colW * 0.22f
        val spacing = (colW * 0.74f) / letters.size
        letters.forEachIndexed { oIdx, letter ->
            val cx = bubblesX + oIdx * spacing + spacing / 2f
            canvas.drawCircle(cx, cy, radius, bubbleStroke)
            canvas.drawText(letter, cx, cy + 2.5f, bubbleLetterPaint)
        }
    }

    try {
        pdfDoc.finishPage(page)
        FileOutputStream(outputFile).use { pdfDoc.writeTo(it) }
        1
    } finally {
        pdfDoc.close()
    }
}

private suspend fun generateRuledAnswerSheetPdf(
    title: String,
    pageCount: Int,
    outputFile: File
): Int = withContext(Dispatchers.IO) {
    val pageW = 595
    val pageH = 842
    val pdfDoc = PdfDocument()

    val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(30, 27, 75)
        textSize = 14f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(51, 65, 85)
        textSize = 10f
    }
    val rulePaint = Paint().apply {
        color = Color.rgb(203, 213, 225)
        strokeWidth = 0.8f
    }
    val marginPaint = Paint().apply {
        color = Color.rgb(244, 63, 94)
        strokeWidth = 1.2f
    }
    val boxPaint = Paint().apply {
        color = Color.rgb(71, 85, 105)
        style = Paint.Style.STROKE
        strokeWidth = 1f
    }

    try {
        for (p in 1..pageCount.coerceIn(1, 12)) {
            val page = pdfDoc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, p).create())
            val canvas = page.canvas
            canvas.drawColor(Color.WHITE)

            // Vertical red margin line
            canvas.drawLine(64f, 0f, 64f, pageH.toFloat(), marginPaint)

            var startLineY = 58f
            if (p == 1) {
                canvas.drawText(title, pageW / 2f, 40f, titlePaint)
                canvas.drawRect(74f, 52f, pageW - 34f, 114f, boxPaint)
                canvas.drawText("Name: _____________________________   Roll No.: ______________", 84f, 76f, labelPaint)
                canvas.drawText("Subject: __________________________   Date: ________  Marks: ____", 84f, 100f, labelPaint)
                startLineY = 140f
            }

            var ly = startLineY
            while (ly < pageH - 40f) {
                canvas.drawLine(24f, ly, pageW - 24f, ly, rulePaint)
                ly += 24f
            }

            canvas.drawText("Page $p of $pageCount  •  SF PDF Tools", pageW - 155f, pageH - 18f, labelPaint)
            pdfDoc.finishPage(page)
        }
        FileOutputStream(outputFile).use { pdfDoc.writeTo(it) }
        pageCount.coerceIn(1, 12)
    } finally {
        pdfDoc.close()
    }
}
