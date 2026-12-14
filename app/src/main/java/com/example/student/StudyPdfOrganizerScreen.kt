package com.example.student

import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.SfEditorContainer
import com.example.core.database.DocumentEntity
import com.example.core.ui.SfStatusBanner
import com.example.core.ui.rememberSinglePdfPicker
import kotlinx.coroutines.launch

private val StudyExams = listOf("All", "UPSC", "BPSC", "SSC", "JEE", "NEET", "Railway", "Board", "College")
private val StudySubjects = listOf("All", "Polity", "History", "Geography", "Maths", "Physics", "Chemistry", "Biology", "English", "Hindi", "Current Affairs")
private val QuickRevisionTags = listOf("High-Yield", "Revise Soon", "Formula Sheet", "PYQ", "Completed")

private data class StudyMeta(
    val exam: String,
    val subject: String,
    val chapter: String,
    val revisionTags: List<String>
)

private fun parseStudyMeta(tagsCsv: String): StudyMeta {
    val tokens = tagsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }
    var exam = ""
    var subject = ""
    var chapter = ""
    val rev = mutableListOf<String>()
    for (t in tokens) {
        when {
            t.startsWith("Exam:", ignoreCase = true) -> exam = t.substringAfter(":").trim()
            t.startsWith("Subject:", ignoreCase = true) -> subject = t.substringAfter(":").trim()
            t.startsWith("Chapter:", ignoreCase = true) -> chapter = t.substringAfter(":").trim()
            else -> rev.add(t)
        }
    }
    return StudyMeta(exam, subject, chapter, rev)
}

private fun encodeStudyMeta(exam: String, subject: String, chapter: String, revisionTags: Set<String>): String {
    val parts = mutableListOf<String>()
    if (exam.isNotBlank() && exam != "All") parts.add("Exam:$exam")
    if (subject.isNotBlank() && subject != "All") parts.add("Subject:$subject")
    if (chapter.isNotBlank()) parts.add("Chapter:${chapter.trim()}")
    revisionTags.forEach { parts.add(it) }
    return parts.joinToString(", ")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudyPdfOrganizerScreen(
    container: SfEditorContainer,
    onBack: () -> Unit,
    onOpenReader: (Long) -> Unit,
    onOpenAiAssistant: (Long) -> Unit
) {
    BackHandler { onBack() }
    val scope = rememberCoroutineScope()
    val allDocs by container.repository.allDocuments.collectAsStateWithLifecycle(initialValue = emptyList())

    var selectedExam by remember { mutableStateOf("All") }
    var selectedSubject by remember { mutableStateOf("All") }
    var selectedRevTag by remember { mutableStateOf<String?>(null) }
    var editingDoc by remember { mutableStateOf<DocumentEntity?>(null) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val importStudyPdf = rememberSinglePdfPicker(
        fileManager = container.fileManager,
        onPicked = { file ->
            scope.launch {
                runCatching {
                    val doc = container.repository.registerLocalFile(file, file.name, "application/pdf", 1)
                    val initialTags = encodeStudyMeta(
                        exam = if (selectedExam == "All") "UPSC" else selectedExam,
                        subject = if (selectedSubject == "All") "Polity" else selectedSubject,
                        chapter = "",
                        revisionTags = setOf("Revise Soon")
                    )
                    val initialTagList = initialTags.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                    container.repository.updateCategoryAndTags(doc, "Study Notes", initialTagList)
                    editingDoc = doc.copy(category = "Study Notes", tagsCsv = initialTags)
                    statusMsg = "Added ${doc.name} to Study Organizer!"
                }.onFailure { errorMsg = it.localizedMessage ?: "Import failed." }
            }
        },
        onError = { errorMsg = it }
    )

    val pdfDocs = remember(allDocs, selectedExam, selectedSubject, selectedRevTag) {
        allDocs.filter { it.mimeType.contains("pdf", ignoreCase = true) || it.name.endsWith(".pdf", true) }
            .filter { doc ->
                val meta = parseStudyMeta(doc.tagsCsv)
                val matchExam = selectedExam == "All" || meta.exam.equals(selectedExam, ignoreCase = true)
                val matchSub = selectedSubject == "All" || meta.subject.equals(selectedSubject, ignoreCase = true)
                val matchTag = selectedRevTag == null || meta.revisionTags.any { it.equals(selectedRevTag, ignoreCase = true) }
                matchExam && matchSub && matchTag
            }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Study PDF Organizer", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("study_org_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = importStudyPdf,
                modifier = Modifier.testTag("study_org_import_fab")
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Import Study PDF")
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            errorMsg?.let { item { SfStatusBanner(it, isError = true, onDismiss = { errorMsg = null }) } }
            statusMsg?.let { item { SfStatusBanner(it, isError = false, onDismiss = { statusMsg = null }) } }

            item {
                Text("Filter by Exam", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(StudyExams) { exam ->
                        FilterChip(
                            selected = selectedExam == exam,
                            onClick = { selectedExam = exam },
                            label = { Text(exam) }
                        )
                    }
                }
            }

            item {
                Text("Filter by Subject", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(StudySubjects) { subject ->
                        FilterChip(
                            selected = selectedSubject == subject,
                            onClick = { selectedSubject = subject },
                            label = { Text(subject) }
                        )
                    }
                }
            }

            item {
                Text("Quick Revision Tags", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(QuickRevisionTags) { tag ->
                        FilterChip(
                            selected = selectedRevTag == tag,
                            onClick = { selectedRevTag = if (selectedRevTag == tag) null else tag },
                            label = { Text(tag) }
                        )
                    }
                }
            }

            if (pdfDocs.isEmpty()) {
                item {
                    Card(shape = RoundedCornerShape(16.dp)) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.MenuBook, contentDescription = null, modifier = Modifier.size(36.dp), tint = MaterialTheme.colorScheme.primary)
                            Text("No Study PDFs Match Filters", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                "Tap + to import a study PDF, or switch Exam/Subject filters to All to tag your existing PDFs by Chapter & Revision Status.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(pdfDocs, key = { it.id }) { doc ->
                    val meta = remember(doc.tagsCsv) { parseStudyMeta(doc.tagsCsv) }
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenReader(doc.id) }
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFFF3E8FF)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Filled.PictureAsPdf, contentDescription = null, tint = Color(0xFF6D28D9))
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        doc.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val subtitle = buildList {
                                        if (meta.exam.isNotBlank()) add(meta.exam)
                                        if (meta.subject.isNotBlank()) add(meta.subject)
                                        if (meta.chapter.isNotBlank()) add(meta.chapter)
                                    }.joinToString(" • ").ifBlank { "Tap edit icon to assign Exam, Subject & Chapter" }
                                    Text(
                                        subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(onClick = { editingDoc = doc }) {
                                    Icon(Icons.Filled.Edit, contentDescription = "Organize Study PDF")
                                }
                                IconButton(onClick = { onOpenAiAssistant(doc.id) }) {
                                    Icon(Icons.Filled.AutoAwesome, contentDescription = "AI Study Summary", tint = Color(0xFF6D28D9))
                                }
                            }
                            if (meta.revisionTags.isNotEmpty()) {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(meta.revisionTags) { tag ->
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (tag == "Completed") Color(0xFFDCFCE7) else Color(0xFFF3E8FF)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                Icon(
                                                    Icons.Filled.Bookmark,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(12.dp),
                                                    tint = if (tag == "Completed") Color(0xFF15803D) else Color(0xFF6D28D9)
                                                )
                                                Text(
                                                    tag,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (tag == "Completed") Color(0xFF14532D) else Color(0xFF4C1D95)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(72.dp)) }
        }
    }

    editingDoc?.let { doc ->
        val meta = remember(doc.id, doc.tagsCsv) { parseStudyMeta(doc.tagsCsv) }
        var examChoice by remember(doc.id) { mutableStateOf(meta.exam.ifBlank { "UPSC" }) }
        var subjectChoice by remember(doc.id) { mutableStateOf(meta.subject.ifBlank { "Polity" }) }
        var chapterInput by remember(doc.id) { mutableStateOf(meta.chapter) }
        var revTags by remember(doc.id) { mutableStateOf(meta.revisionTags.toSet()) }

        AlertDialog(
            onDismissRequest = { editingDoc = null },
            title = { Text("Organize Study Material") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(doc.name, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("Exam", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(StudyExams.filter { it != "All" }) { ex ->
                            FilterChip(selected = examChoice == ex, onClick = { examChoice = ex }, label = { Text(ex) })
                        }
                    }
                    Text("Subject", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(StudySubjects.filter { it != "All" }) { sub ->
                            FilterChip(selected = subjectChoice == sub, onClick = { subjectChoice = sub }, label = { Text(sub) })
                        }
                    }
                    OutlinedTextField(
                        value = chapterInput,
                        onValueChange = { chapterInput = it },
                        label = { Text("Chapter / Topic (e.g., Ch 3: Electrostatics)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Revision Tags", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(QuickRevisionTags) { t ->
                            FilterChip(
                                selected = t in revTags,
                                onClick = { revTags = if (t in revTags) revTags - t else revTags + t },
                                label = { Text(t) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val encoded = encodeStudyMeta(examChoice, subjectChoice, chapterInput, revTags)
                    val tagList = encoded.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                    scope.launch {
                        container.repository.updateCategoryAndTags(doc, "Study Notes", tagList)
                        statusMsg = "Updated study tags for ${doc.name}"
                        editingDoc = null
                    }
                }) { Text("Save Tags") }
            },
            dismissButton = {
                TextButton(onClick = { editingDoc = null }) { Text("Cancel") }
            }
        )
    }
}
