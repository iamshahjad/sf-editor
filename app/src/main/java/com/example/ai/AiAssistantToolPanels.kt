package com.example.ai

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.SfEditorContainer
import com.example.core.database.DocumentEntity
import com.example.ui.theme.BrandSuccess

@Composable
internal fun AiConsentGatePanel(
    activeTool: DocumentIntelligenceTool,
    onAccept: () -> Unit,
    onSwitchOfflineExtractImages: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = Icons.Filled.PrivacyTip,
            contentDescription = "AI Privacy Notice",
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(56.dp)
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = "Optional Document Intelligence",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Selected tool: ${activeTool.title}",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.ai_privacy_disclosure),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(22.dp))
        Button(
            onClick = onAccept,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ai_accept_consent_btn")
        ) {
            Icon(Icons.Filled.AutoAwesome, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Enable Optional Online AI")
        }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(
            onClick = onSwitchOfflineExtractImages,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ai_use_offline_extract_images_btn")
        ) {
            Icon(Icons.Filled.Image, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Use Extract Images Offline")
        }
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) {
            Text("Stay 100% Offline")
        }
    }
}

@Composable
internal fun AiExtractImagesPanel(
    uiState: AiAssistantScreenState,
    container: SfEditorContainer,
    onPickPdf: () -> Unit,
    onPickLibrary: () -> Unit,
    onSaveSingleToGallery: (ExtractedPdfImage) -> Unit,
    onSaveAllToGallery: () -> Unit
) {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = BrandSuccess.copy(alpha = 0.12f),
            border = BorderStroke(1.dp, BrandSuccess.copy(alpha = 0.35f))
        ) {
            Text(
                text = "100% Offline Engine: Extracts embedded raster images directly from any PDF using Apache PDFBox — no internet required.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(12.dp)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onPickPdf,
                modifier = Modifier
                    .weight(1f)
                    .testTag("ai_extract_img_pick_pdf_btn")
            ) {
                Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Pick PDF", maxLines = 1)
            }
            OutlinedButton(
                onClick = onPickLibrary,
                modifier = Modifier
                    .weight(1f)
                    .testTag("ai_extract_img_pick_lib_btn")
            ) {
                Text("From Library", maxLines = 1)
            }
        }

        if (uiState.isExtractingImages) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.5.dp)
                Text("Scanning PDF pages for embedded images…", style = MaterialTheme.typography.bodyMedium)
            }
        }

        if (uiState.extractedImages.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onSaveAllToGallery,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ai_extract_img_save_all_btn")
                ) {
                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save All (${uiState.extractedImages.size}) to Gallery", maxLines = 1)
                }
                OutlinedButton(
                    onClick = {
                        val shareIntent = container.fileManager.createMultiShareIntent(
                            files = uiState.extractedImages.map { it.file },
                            mimeType = "image/*",
                            subject = "Extracted PDF Images"
                        )
                        context.startActivity(Intent.createChooser(shareIntent, "Share Extracted Images"))
                    },
                    modifier = Modifier.testTag("ai_extract_img_share_all_btn")
                ) {
                    Icon(Icons.Filled.Share, contentDescription = "Share images", modifier = Modifier.size(18.dp))
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                uiState.extractedImages.chunked(2).forEach { rowPair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowPair.forEach { img ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(
                                    modifier = Modifier.padding(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    AsyncImage(
                                        model = img.file,
                                        contentDescription = "Page ${img.pageNumber} image",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(1.25f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant)
                                    )
                                    Text(
                                        text = "Page ${img.pageNumber} • ${img.width}×${img.height}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    OutlinedButton(
                                        onClick = { onSaveSingleToGallery(img) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Save Gallery", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                        if (rowPair.size == 1) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun AiOutputResultCard(
    title: String,
    content: String,
    showCsvExport: Boolean,
    onCopy: (() -> Unit)?,
    onExportPdf: (() -> Unit)?,
    onExportCsv: (() -> Unit)?
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                if (onCopy != null) {
                    IconButton(
                        onClick = onCopy,
                        modifier = Modifier.testTag("ai_copy_result_btn")
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = "Copy result")
                    }
                }
            }
            Text(content, style = MaterialTheme.typography.bodyMedium)
            if (onExportPdf != null || (showCsvExport && onExportCsv != null)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (onExportPdf != null) {
                        OutlinedButton(
                            onClick = onExportPdf,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ai_export_pdf_btn")
                        ) {
                            Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Export PDF", maxLines = 1)
                        }
                    }
                    if (showCsvExport && onExportCsv != null) {
                        Button(
                            onClick = onExportCsv,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ai_export_csv_btn")
                        ) {
                            Icon(Icons.Filled.TableChart, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Export CSV", maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun AiChatSection(
    messages: List<AiChatMessage>,
    questionInput: String,
    isBusy: Boolean,
    onQuestionChange: (String) -> Unit,
    onSend: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "Ask Your PDF (Interactive Q&A)",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        messages.forEach { msg ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (msg.isUser) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = if (msg.isUser) "You" else "SF Document Intelligence",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(msg.text, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = questionInput,
                onValueChange = onQuestionChange,
                placeholder = { Text("Ask a question about this PDF…") },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("ai_question_input")
            )
            IconButton(
                onClick = onSend,
                enabled = questionInput.isNotBlank() && !isBusy,
                modifier = Modifier.testTag("ai_question_send_btn")
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send question")
            }
        }
    }
}

@Composable
internal fun AiLibraryDocPickerDialog(
    title: String,
    docs: List<DocumentEntity>,
    onSelect: (DocumentEntity) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            val eligible = docs.filter {
                it.name.endsWith(".pdf", true) ||
                    it.name.endsWith(".txt", true) ||
                    it.name.endsWith(".csv", true)
            }
            if (eligible.isEmpty()) {
                Text("No local PDF or TXT documents found in your library yet.")
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    eligible.take(12).forEach { doc ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelect(doc) }
                        ) {
                            Text(
                                text = doc.name,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
