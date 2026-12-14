package com.example.filemanager

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.SfEditorContainer
import com.example.core.database.DocumentEntity
import com.example.core.repository.DuplicateFileGroup
import com.example.core.repository.SmartDocumentCategorizer
import com.example.core.repository.SmartDocumentCategory
import com.example.core.storage.DocumentFileManager
import com.example.pdftools.PdfProEngine
import com.example.ui.theme.CrimsonRed
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.IndigoAccent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class DocTypeFilter(val label: String) {
    ALL("All Types"),
    PDF("PDF"),
    IMAGE("Images"),
    OTHER("Text & Docs")
}

enum class DocSizeFilter(val label: String) {
    ANY("Any Size"),
    SMALL("< 500 KB"),
    MEDIUM("500 KB – 5 MB"),
    LARGE("> 5 MB")
}

enum class DocDateFilter(val label: String) {
    ANY("Any Time"),
    TODAY("Today"),
    WEEK("Last 7 Days"),
    MONTH("Last 30 Days")
}

data class AdvancedDocFilterState(
    val type: DocTypeFilter = DocTypeFilter.ALL,
    val size: DocSizeFilter = DocSizeFilter.ANY,
    val date: DocDateFilter = DocDateFilter.ANY
) {
    val activeCount: Int
        get() = (if (type != DocTypeFilter.ALL) 1 else 0) +
            (if (size != DocSizeFilter.ANY) 1 else 0) +
            (if (date != DocDateFilter.ANY) 1 else 0)

    fun matches(doc: DocumentEntity, nowMs: Long = System.currentTimeMillis()): Boolean {
        val nameLower = doc.name.lowercase(Locale.US)
        val mimeLower = doc.mimeType.lowercase(Locale.US)
        val isPdf = mimeLower.contains("pdf") || nameLower.endsWith(".pdf")
        val isImage = mimeLower.startsWith("image/") ||
            nameLower.endsWith(".jpg") || nameLower.endsWith(".jpeg") ||
            nameLower.endsWith(".png") || nameLower.endsWith(".webp")

        val typeOk = when (type) {
            DocTypeFilter.ALL -> true
            DocTypeFilter.PDF -> isPdf
            DocTypeFilter.IMAGE -> isImage
            DocTypeFilter.OTHER -> !isPdf && !isImage
        }
        if (!typeOk) return false

        val kb = doc.fileSizeBytes / 1024L
        val sizeOk = when (size) {
            DocSizeFilter.ANY -> true
            DocSizeFilter.SMALL -> kb < 500L
            DocSizeFilter.MEDIUM -> kb in 500L..5120L
            DocSizeFilter.LARGE -> kb > 5120L
        }
        if (!sizeOk) return false

        val ageMs = (nowMs - doc.updatedAt).coerceAtLeast(0L)
        val dayMs = 24L * 60L * 60L * 1000L
        return when (date) {
            DocDateFilter.ANY -> true
            DocDateFilter.TODAY -> ageMs <= dayMs
            DocDateFilter.WEEK -> ageMs <= 7L * dayMs
            DocDateFilter.MONTH -> ageMs <= 30L * dayMs
        }
    }
}

// =========================================================================
// 1. DOCUMENT QUICK PREVIEW SHEET
// =========================================================================

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DocumentPreviewSheet(
    doc: DocumentEntity,
    container: SfEditorContainer,
    onDismiss: () -> Unit,
    onOpenReader: (Long) -> Unit,
    onOpenEditor: (Long) -> Unit,
    onShare: (DocumentEntity) -> Unit,
    onEditCategoryTags: (DocumentEntity) -> Unit,
    onViewHistory: (DocumentEntity) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var previewBitmap by remember(doc.id) { mutableStateOf<Bitmap?>(null) }
    var loadingPreview by remember(doc.id) { mutableStateOf(true) }

    val isPdf = doc.mimeType.contains("pdf", true) || doc.name.endsWith(".pdf", true)
    val isImage = doc.mimeType.startsWith("image/", true) ||
        doc.name.endsWith(".jpg", true) || doc.name.endsWith(".jpeg", true) ||
        doc.name.endsWith(".png", true) || doc.name.endsWith(".webp", true)

    LaunchedEffect(doc.id, doc.filePath) {
        loadingPreview = true
        previewBitmap = withContext(Dispatchers.IO) {
            runCatching {
                val file = if (doc.isEncryptedVault) {
                    container.repository.decryptVaultDocumentToTemp(doc)
                } else {
                    File(doc.filePath)
                }
                if (!file.exists()) return@runCatching null
                when {
                    isPdf -> PdfProEngine.renderPdfPagePreview(file, 0, 900).first
                    isImage -> {
                        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeFile(file.absolutePath, opts)
                        val maxSide = maxOf(opts.outWidth, opts.outHeight).coerceAtLeast(1)
                        var sample = 1
                        while (maxSide / sample > 900) sample *= 2
                        BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
                    }
                    else -> null
                }
            }.getOrNull()
        }
        loadingPreview = false
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = doc.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${DocumentFileManager.formatFileSize(doc.fileSizeBytes)} • ${doc.pageCount} page(s) • ${formatShortTimestamp(doc.updatedAt)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close preview")
                }
            }

            // Thumbnail preview card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    when {
                        loadingPreview -> CircularProgressIndicator()
                        previewBitmap != null -> Image(
                            bitmap = previewBitmap!!.asImageBitmap(),
                            contentDescription = "Document page preview",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(8.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                        else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                Icons.Filled.Description,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(44.dp)
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = doc.mimeType.ifBlank { "Local Document" },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Category & Tags row
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Filled.Label,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = doc.category.ifBlank { SmartDocumentCategory.GENERAL.label },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        TextButton(
                            onClick = { onDismiss(); onEditCategoryTags(doc) },
                            modifier = Modifier.testTag("preview_edit_tags_btn")
                        ) {
                            Text("Edit Tags")
                        }
                    }
                    val tags = doc.parsedTags()
                    if (tags.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            tags.forEach { tag ->
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Text(
                                        text = "#$tag",
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    } else {
                        Text(
                            text = "No tags yet — tap Edit Tags to add custom labels.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Primary actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isPdf) {
                    Button(
                        onClick = { onDismiss(); onOpenReader(doc.id) },
                        modifier = Modifier.weight(1f).testTag("preview_open_reader_btn")
                    ) {
                        Icon(Icons.Filled.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Open")
                    }
                    if (!doc.isEncryptedVault) {
                        OutlinedButton(
                            onClick = { onDismiss(); onOpenEditor(doc.id) },
                            modifier = Modifier.weight(1f).testTag("preview_open_editor_btn")
                        ) {
                            Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Edit")
                        }
                    }
                } else {
                    Button(
                        onClick = { onDismiss(); onShare(doc) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Share")
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { onDismiss(); onShare(doc) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Share")
                }
                OutlinedButton(
                    onClick = { onDismiss(); onViewHistory(doc) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.History, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Activity")
                }
            }
        }
    }
}

// =========================================================================
// 2. CATEGORY & TAGS EDITOR DIALOG
// =========================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategoryAndTagsDialog(
    doc: DocumentEntity,
    onDismiss: () -> Unit,
    onSave: (category: String, tags: List<String>) -> Unit
) {
    var selectedCategory by remember(doc.id) {
        mutableStateOf(doc.category.ifBlank { SmartDocumentCategory.GENERAL.label })
    }
    var tags by remember(doc.id) { mutableStateOf(doc.parsedTags()) }
    var newTagInput by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Category & Tags") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    doc.name,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Category", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    TextButton(
                        onClick = {
                            selectedCategory = SmartDocumentCategorizer.detectCategory(doc.name)
                            tags = (tags + SmartDocumentCategorizer.suggestTags(doc.name)).distinct()
                        }
                    ) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Auto-Detect")
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SmartDocumentCategory.allLabels.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat) }
                        )
                    }
                }

                HorizontalDivider()

                Text("Tags", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = newTagInput,
                        onValueChange = { newTagInput = it },
                        label = { Text("Add tag (e.g. Exam, Tax)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            val clean = newTagInput.trim().removePrefix("#")
                            if (clean.isNotEmpty() && clean !in tags) {
                                tags = tags + clean
                            }
                            newTagInput = ""
                        }
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "Add tag")
                    }
                }

                if (tags.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        tags.forEach { tag ->
                            InputChip(
                                selected = true,
                                onClick = { tags = tags - tag },
                                label = { Text("#$tag") },
                                trailingIcon = {
                                    Icon(Icons.Filled.Close, contentDescription = "Remove $tag", modifier = Modifier.size(14.dp))
                                }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val pending = newTagInput.trim().removePrefix("#")
                    val finalTags = if (pending.isNotEmpty()) (tags + pending).distinct() else tags
                    onSave(selectedCategory, finalTags)
                },
                modifier = Modifier.testTag("tags_save_btn")
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

// =========================================================================
// 3. SMART DUPLICATE FINDER SHEET (SHA-256 + Size)
// =========================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmartDuplicateFinderSheet(
    container: SfEditorContainer,
    onDismiss: () -> Unit,
    onCleanedMessage: (String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var isScanning by remember { mutableStateOf(true) }
    var groups by remember { mutableStateOf<List<DuplicateFileGroup>>(emptyList()) }

    suspend fun rescan() {
        isScanning = true
        groups = container.repository.findDuplicateGroups()
        isScanning = false
    }

    LaunchedEffect(Unit) { rescan() }

    val totalReclaimable = groups.sumOf { it.reclaimableBytes }
    val totalExtraFiles = groups.sumOf { (it.documents.size - 1).coerceAtLeast(0) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("Smart Duplicate Finder", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close duplicate finder")
                }
            }

            if (isScanning) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                    Spacer(Modifier.width(10.dp))
                    Text("Scanning SHA-256 checksums locally…")
                }
            } else if (groups.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = EmeraldSuccess.copy(alpha = 0.12f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Filled.Verified, contentDescription = null, tint = EmeraldSuccess, modifier = Modifier.size(28.dp))
                        Column {
                            Text("No Duplicate Files Found", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                "Your local Documents library has zero identical duplicate copies.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "${groups.size} Duplicate Group(s) • $totalExtraFiles Extra Copy(ies)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "Reclaimable space: ${DocumentFileManager.formatFileSize(totalReclaimable)} (moves extras safely to Trash)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Button(
                    onClick = {
                        scope.launch {
                            var moved = 0
                            groups.forEach { g ->
                                // Keep newest copy (index 0), move duplicates safely to Trash
                                g.documents.drop(1).forEach { dup ->
                                    container.repository.moveToTrash(dup)
                                    moved++
                                }
                            }
                            onCleanedMessage("Moved $moved duplicate file(s) safely to Trash.")
                            rescan()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonRed),
                    modifier = Modifier.fillMaxWidth().testTag("dup_clean_all_btn")
                ) {
                    Icon(Icons.Filled.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Clean All Duplicates ($totalExtraFiles)")
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(groups, key = { it.hashKey }) { group ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    "${group.documents.size} identical copies • ${DocumentFileManager.formatFileSize(group.fileSizeBytes)} each",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = IndigoAccent,
                                    fontWeight = FontWeight.Bold
                                )
                                group.documents.forEachIndexed { idx, doc ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                text = doc.name,
                                                style = MaterialTheme.typography.bodySmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                fontWeight = if (idx == 0) FontWeight.SemiBold else FontWeight.Normal
                                            )
                                            Text(
                                                text = if (idx == 0) "Newest Copy (Keep)" else formatShortTimestamp(doc.updatedAt),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (idx == 0) EmeraldSuccess else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (idx > 0) {
                                            TextButton(
                                                onClick = {
                                                    scope.launch {
                                                        container.repository.moveToTrash(doc)
                                                        onCleanedMessage("Moved duplicate \"${doc.name}\" to Trash")
                                                        rescan()
                                                    }
                                                }
                                            ) {
                                                Text("Trash", color = CrimsonRed)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// =========================================================================
// 4. DOCUMENT ACTIVITY HISTORY SHEET
// =========================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentActivityHistorySheet(
    container: SfEditorContainer,
    filterDoc: DocumentEntity? = null,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val activitiesFlow = remember(filterDoc?.id) {
        if (filterDoc != null) {
            container.repository.getActivitiesForDocument(filterDoc.id)
        } else {
            container.repository.recentActivities
        }
    }
    val activities by activitiesFlow.collectAsStateWithLifecycle(initialValue = emptyList())

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.History, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        text = if (filterDoc != null) "Activity: ${filterDoc.name}" else "Document Activity History",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (filterDoc == null && activities.isNotEmpty()) {
                    TextButton(
                        onClick = { scope.launch { container.repository.clearActivityHistory() } }
                    ) {
                        Text("Clear")
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close history")
                }
            }

            if (activities.isEmpty()) {
                Text(
                    text = "No activity logged yet. Scans, imports, edits, categorizations, and exports appear here automatically.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 16.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(activities, key = { it.id }) { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                            Column(Modifier.weight(1f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = item.action,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = formatShortTimestamp(item.timestamp),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = item.documentName,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (item.details.isNotBlank()) {
                                    Text(
                                        text = item.details,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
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

// =========================================================================
// 5. ADVANCED FILTER & SORT BOTTOM SHEET
// =========================================================================

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AdvancedDocFilterSheet(
    currentFilter: AdvancedDocFilterState,
    currentSort: DocSortOrder,
    onApply: (AdvancedDocFilterState, DocSortOrder) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var type by remember { mutableStateOf(currentFilter.type) }
    var size by remember { mutableStateOf(currentFilter.size) }
    var date by remember { mutableStateOf(currentFilter.date) }
    var sort by remember { mutableStateOf(currentSort) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.FilterList, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("Filter & Sort Documents", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                TextButton(
                    onClick = {
                        type = DocTypeFilter.ALL
                        size = DocSizeFilter.ANY
                        date = DocDateFilter.ANY
                        sort = DocSortOrder.DATE_DESC
                    }
                ) { Text("Reset") }
            }

            Text("File Type", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                DocTypeFilter.entries.forEach { opt ->
                    FilterChip(selected = type == opt, onClick = { type = opt }, label = { Text(opt.label) })
                }
            }

            Text("File Size", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                DocSizeFilter.entries.forEach { opt ->
                    FilterChip(selected = size == opt, onClick = { size = opt }, label = { Text(opt.label) })
                }
            }

            Text("Date Modified", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                DocDateFilter.entries.forEach { opt ->
                    FilterChip(selected = date == opt, onClick = { date = opt }, label = { Text(opt.label) })
                }
            }

            Text("Sort By", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                DocSortOrder.entries.forEach { opt ->
                    FilterChip(selected = sort == opt, onClick = { sort = opt }, label = { Text(opt.label) })
                }
            }

            Button(
                onClick = {
                    onApply(AdvancedDocFilterState(type = type, size = size, date = date), sort)
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth().testTag("filter_apply_btn")
            ) {
                Text("Apply Filters")
            }
        }
    }
}

internal fun formatShortTimestamp(ms: Long): String {
    if (ms <= 0L) return ""
    return runCatching {
        SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date(ms))
    }.getOrDefault("")
}
