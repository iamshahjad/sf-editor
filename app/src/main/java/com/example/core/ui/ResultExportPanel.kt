package com.example.core.ui

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.SfEditorContainer
import com.example.core.storage.ExportOutputFormat
import com.example.core.storage.ExportSource
import com.example.core.storage.ExportSourceKind
import com.example.core.storage.MultiFormatExportEngine
import com.example.core.storage.SavedDeviceExportResult
import com.example.ui.theme.BrandDeepPurple
import com.example.ui.theme.EmeraldSoft
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.SecurityActionPurple
import kotlinx.coroutines.launch

/**
 * In-section Result & Export bottom sheet that keeps the user inside the current editing screen
 * after completing a tool/edit, offering format switching (PDF / PNG / JPEG), direct Save to Device
 * (`Downloads/SF PDF Tools`), and immediate native Share.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InSectionResultExportSheet(
    source: ExportSource,
    container: SfEditorContainer,
    onDismiss: () -> Unit,
    onOpenInViewer: ((Long) -> Unit)? = null,
    extraActionLabel: String? = null,
    onExtraAction: (() -> Unit)? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        ResultExportBody(
            source = source,
            container = container,
            onDismiss = onDismiss,
            onOpenInViewer = onOpenInViewer,
            extraActionLabel = extraActionLabel,
            onExtraAction = onExtraAction,
            showDoneAction = true,
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        )
    }
}

/**
 * Inline Result & Export card for screens that display live processed output directly on screen
 * (e.g., Photo / Signature / Thumb / Passport Resizer).
 */
@Composable
fun InSectionResultExportCard(
    source: ExportSource,
    container: SfEditorContainer,
    modifier: Modifier = Modifier,
    onOpenInViewer: ((Long) -> Unit)? = null,
    extraActionLabel: String? = null,
    onExtraAction: (() -> Unit)? = null
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        ResultExportBody(
            source = source,
            container = container,
            onDismiss = null,
            onOpenInViewer = onOpenInViewer,
            extraActionLabel = extraActionLabel,
            onExtraAction = onExtraAction,
            showDoneAction = false,
            modifier = Modifier.padding(16.dp)
        )
    }
}

@Composable
private fun ResultExportBody(
    source: ExportSource,
    container: SfEditorContainer,
    onDismiss: (() -> Unit)?,
    onOpenInViewer: ((Long) -> Unit)?,
    extraActionLabel: String?,
    onExtraAction: (() -> Unit)?,
    showDoneAction: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedFormat by remember(source) { mutableStateOf(source.defaultFormat) }
    var isSaving by remember(source) { mutableStateOf(false) }
    var isSharing by remember(source) { mutableStateOf(false) }
    var savedResult by remember(source) { mutableStateOf<SavedDeviceExportResult?>(null) }
    var errorMessage by remember(source) { mutableStateOf<String?>(null) }

    val isMultiFormat = source.sourceKind != ExportSourceKind.OTHER_FILE
    val isBusy = isSaving || isSharing

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header row with success badge
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(EmeraldSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = "Ready to export",
                    tint = EmeraldSuccess,
                    modifier = Modifier.size(26.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = source.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = source.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Format switcher chips (PDF | PNG | JPEG)
        if (isMultiFormat) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Export Format",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ExportOutputFormat.entries.forEach { format ->
                        val isSelected = selectedFormat == format
                        val tag = when (format) {
                            ExportOutputFormat.PDF -> "export_fmt_pdf"
                            ExportOutputFormat.PNG -> "export_fmt_png"
                            ExportOutputFormat.JPEG -> "export_fmt_jpeg"
                        }
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                if (!isBusy) {
                                    selectedFormat = format
                                    errorMessage = null
                                }
                            },
                            enabled = !isBusy,
                            label = {
                                Text(
                                    text = format.chipLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = BrandDeepPurple,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag(tag)
                        )
                    }
                }
                if (source.sourceKind == ExportSourceKind.PDF &&
                    source.pageCount > 1 &&
                    selectedFormat != ExportOutputFormat.PDF
                ) {
                    Text(
                        text = "Exports all ${source.pageCount} pages as numbered ${selectedFormat.shortLabel} images.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Inline saved confirmation banner
        savedResult?.let { saved ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = EmeraldSoft,
                border = BorderStroke(1.dp, EmeraldSuccess.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("result_export_saved_banner")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = EmeraldSuccess,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        val filesLabel = if (saved.savedFileNames.size == 1) {
                            saved.savedFileNames.first()
                        } else {
                            "${saved.savedFileNames.size} ${saved.formatLabel} files (${saved.savedFileNames.first()}, ...)"
                        }
                        Text(
                            text = "Saved to ${saved.locationLabel}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = EmeraldSuccess
                        )
                        Text(
                            text = filesLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = EmeraldSuccess.copy(alpha = 0.9f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Inline error message
        errorMessage?.let { err ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.ErrorOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Primary Actions: Save to Device & Share
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = {
                    if (isBusy) return@Button
                    isSaving = true
                    errorMessage = null
                    scope.launch {
                        runCatching {
                            MultiFormatExportEngine.saveToDevice(
                                fileManager = container.fileManager,
                                repository = container.repository,
                                source = source,
                                targetFormat = selectedFormat
                            )
                        }.onSuccess { result ->
                            savedResult = result
                        }.onFailure { ex ->
                            errorMessage = ex.localizedMessage ?: "Failed to save file to device."
                        }
                        isSaving = false
                    }
                },
                enabled = !isBusy,
                colors = ButtonDefaults.buttonColors(
                    containerColor = SecurityActionPurple,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1.15f)
                    .height(50.dp)
                    .testTag("result_export_save_device_btn")
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.Download,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (isSaving) "Saving..." else "Save to Device",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }

            OutlinedButton(
                onClick = {
                    if (isBusy) return@OutlinedButton
                    isSharing = true
                    errorMessage = null
                    scope.launch {
                        runCatching {
                            MultiFormatExportEngine.prepareForShare(
                                fileManager = container.fileManager,
                                source = source,
                                targetFormat = selectedFormat
                            )
                        }.onSuccess { (files, mime) ->
                            val shareIntent = container.fileManager.createMultiShareIntent(
                                files = files,
                                mimeType = mime,
                                subject = "${source.baseName} (${selectedFormat.shortLabel})"
                            )
                            context.startActivity(
                                Intent.createChooser(shareIntent, "Share ${selectedFormat.shortLabel}")
                            )
                        }.onFailure { ex ->
                            errorMessage = ex.localizedMessage ?: "Failed to prepare file for sharing."
                        }
                        isSharing = false
                    }
                },
                enabled = !isBusy,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, SecurityActionPurple.copy(alpha = 0.6f)),
                modifier = Modifier
                    .weight(0.85f)
                    .height(50.dp)
                    .testTag("result_export_share_btn")
            ) {
                if (isSharing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = SecurityActionPurple
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.Share,
                        contentDescription = null,
                        tint = SecurityActionPurple,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (isSharing) "Preparing..." else "Share",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = SecurityActionPurple,
                    maxLines = 1
                )
            }
        }

        // Optional secondary actions (Open in Viewer / Extra action / Done)
        val hasViewer = onOpenInViewer != null && source.savedDocumentId != null
        val hasExtra = !extraActionLabel.isNullOrBlank() && onExtraAction != null
        if (hasViewer || hasExtra || (showDoneAction && onDismiss != null)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (hasViewer) {
                    TextButton(
                        onClick = {
                            onDismiss?.invoke()
                            onOpenInViewer?.invoke(source.savedDocumentId!!)
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("result_export_open_viewer_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Open in Viewer")
                    }
                }
                if (hasExtra) {
                    TextButton(
                        onClick = { onExtraAction?.invoke() },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("result_export_extra_btn")
                    ) {
                        Text(extraActionLabel!!)
                    }
                }
                Spacer(Modifier.weight(1f))
                if (showDoneAction && onDismiss != null) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("result_export_done_btn")
                    ) {
                        Text("Done", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
