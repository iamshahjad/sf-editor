package com.example.scanner

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.storage.DocumentFileManager
import com.example.ocr.OcrLanguage
import java.io.File

internal val StudioDarkBar = Color(0xFF121212)
internal val StudioDarkCanvas = Color(0xFF2A2A2A)
internal val StudioDarkSurface = Color(0xFF1E1E22)
internal val StudioDarkBorder = Color(0xFF34343B)
internal val StudioAccentPurple = Color(0xFF7C3AED)
internal val StudioLightPurple = Color(0xFFA78BFA)
internal val StudioTextPrimary = Color(0xFFF5F5F7)
internal val StudioTextMuted = Color(0xFFA1A1AA)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StudioPageSwitcherSheet(
    pages: List<ScannedPageItem>,
    selectedIndex: Int,
    revision: Int,
    fileManager: DocumentFileManager,
    onSelectPage: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = StudioDarkBar,
        contentColor = StudioTextPrimary,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Jump to Page (${pages.size})",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = StudioTextPrimary
            )
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                itemsIndexed(pages, key = { _, p -> "switch_${p.id}" }) { idx, page ->
                    val thumb by produceState<Bitmap?>(initialValue = null, key1 = page.processedFilePath, key2 = revision) {
                        value = fileManager.decodeSampledBitmapFromFile(File(page.processedFilePath), 280)
                    }
                    val selected = idx == selectedIndex
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = StudioDarkSurface,
                        border = BorderStroke(
                            width = if (selected) 2.5.dp else 1.dp,
                            color = if (selected) StudioAccentPurple else StudioDarkBorder
                        ),
                        modifier = Modifier
                            .aspectRatio(0.75f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                onSelectPage(idx)
                                onDismiss()
                            }
                            .testTag("page_switcher_item_$idx")
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            if (thumb != null && !thumb!!.isRecycled) {
                                Image(
                                    bitmap = thumb!!.asImageBitmap(),
                                    contentDescription = "Page ${idx + 1}",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                            }
                            Surface(
                                shape = CircleShape,
                                color = if (selected) StudioAccentPurple else Color.Black.copy(alpha = 0.72f),
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 6.dp)
                            ) {
                                Text(
                                    text = "Page ${idx + 1}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = StudioTextPrimary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StudioReorderGridSheet(
    pages: List<ScannedPageItem>,
    selectedIndex: Int,
    revision: Int,
    fileManager: DocumentFileManager,
    onSelectPage: (Int) -> Unit,
    onReorder: (Int, Int) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = StudioDarkBar,
        contentColor = StudioTextPrimary,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.DragIndicator, contentDescription = null, tint = StudioLightPurple)
                    Column {
                        Text(
                            text = "Reorder Pages",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = StudioTextPrimary
                        )
                        Text(
                            text = "Drag cards or tap arrows to rearrange",
                            style = MaterialTheme.typography.bodySmall,
                            color = StudioTextMuted
                        )
                    }
                }
                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = StudioAccentPurple),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Text("Done", fontWeight = FontWeight.SemiBold)
                }
            }

            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .testTag("studio_reorder_grid"),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                itemsIndexed(pages, key = { _, p -> "reorder_grid_${p.id}" }) { idx, page ->
                    val thumb by produceState<Bitmap?>(initialValue = null, key1 = page.processedFilePath, key2 = revision) {
                        value = fileManager.decodeSampledBitmapFromFile(File(page.processedFilePath), 300)
                    }
                    var dragAccumX by remember(page.id) { mutableFloatStateOf(0f) }
                    val selected = idx == selectedIndex

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = StudioDarkSurface,
                        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) StudioAccentPurple else StudioDarkBorder),
                        modifier = Modifier
                            .pointerInput(page.id, idx) {
                                detectDragGestures(
                                    onDragEnd = { dragAccumX = 0f },
                                    onDragCancel = { dragAccumX = 0f },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        dragAccumX += dragAmount.x
                                        if (dragAccumX > 85f && idx < pages.lastIndex) {
                                            dragAccumX = 0f
                                            onReorder(idx, idx + 1)
                                        } else if (dragAccumX < -85f && idx > 0) {
                                            dragAccumX = 0f
                                            onReorder(idx, idx - 1)
                                        }
                                    }
                                )
                            }
                    ) {
                        Column(
                            modifier = Modifier.padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(128.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color.White)
                                    .clickable { onSelectPage(idx) }
                            ) {
                                if (thumb != null && !thumb!!.isRecycled) {
                                    Image(
                                        bitmap = thumb!!.asImageBitmap(),
                                        contentDescription = "Page ${idx + 1}",
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop
                                    )
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = StudioAccentPurple,
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(6.dp)
                                ) {
                                    Text(
                                        text = "${idx + 1}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = StudioTextPrimary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = { if (idx > 0) onReorder(idx, idx - 1) },
                                    enabled = idx > 0,
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.KeyboardArrowLeft,
                                        contentDescription = "Move earlier",
                                        tint = if (idx > 0) StudioTextPrimary else StudioTextMuted.copy(alpha = 0.35f)
                                    )
                                }
                                Text(
                                    text = "Page ${idx + 1}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = StudioTextMuted
                                )
                                IconButton(
                                    onClick = { if (idx < pages.lastIndex) onReorder(idx, idx + 1) },
                                    enabled = idx < pages.lastIndex,
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.KeyboardArrowRight,
                                        contentDescription = "Move later",
                                        tint = if (idx < pages.lastIndex) StudioTextPrimary else StudioTextMuted.copy(alpha = 0.35f)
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StudioOcrSheet(
    pageNumber: Int,
    isRunning: Boolean,
    extractedText: String?,
    selectedLanguage: OcrLanguage,
    onSelectLanguage: (OcrLanguage) -> Unit,
    onDismiss: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var copiedFeedback by remember(extractedText) { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = StudioDarkBar,
        contentColor = StudioTextPrimary,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "OCR Text — Page $pageNumber",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = StudioTextPrimary
                    )
                    Text(
                        text = "On-device text recognition • Long-press to select",
                        style = MaterialTheme.typography.bodySmall,
                        color = StudioTextMuted
                    )
                }
                if (!isRunning && !extractedText.isNullOrBlank()) {
                    Button(
                        onClick = {
                            clipboard.setText(AnnotatedString(extractedText))
                            copiedFeedback = true
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = StudioAccentPurple),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("studio_ocr_copy_btn")
                    ) {
                        Icon(
                            imageVector = if (copiedFeedback) Icons.Filled.Check else Icons.Filled.ContentCopy,
                            contentDescription = "Copy text",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (copiedFeedback) "Copied" else "Copy All")
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OcrLanguage.entries.forEach { lang ->
                    val active = lang == selectedLanguage
                    FilterChip(
                        selected = active,
                        onClick = { onSelectLanguage(lang) },
                        label = {
                            Text(
                                text = when (lang) {
                                    OcrLanguage.ENGLISH_LATIN -> "English"
                                    OcrLanguage.HINDI_DEVANAGARI -> "Hindi"
                                    OcrLanguage.MULTILINGUAL -> "EN + HI"
                                    OcrLanguage.HANDWRITING_NOTES -> "Handwriting"
                                }
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = StudioAccentPurple,
                            selectedLabelColor = StudioTextPrimary,
                            containerColor = StudioDarkSurface,
                            labelColor = StudioTextMuted
                        )
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = StudioDarkSurface,
                border = BorderStroke(1.dp, StudioDarkBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 160.dp, max = 340.dp)
            ) {
                if (isRunning) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(color = StudioLightPurple, modifier = Modifier.size(28.dp))
                            Text("Recognizing text offline...", color = StudioTextMuted, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                } else {
                    SelectionContainer {
                        Text(
                            text = extractedText ?: "",
                            style = MaterialTheme.typography.bodyMedium,
                            color = StudioTextPrimary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(14.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StudioAddPageSheet(
    currentCount: Int,
    onCameraClick: () -> Unit,
    onGalleryClick: () -> Unit,
    onSmartScanClick: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = StudioDarkBar,
        contentColor = StudioTextPrimary,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Add Page to Document",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = StudioTextPrimary
            )
            Text(
                text = "$currentCount page(s) currently in this scan session",
                style = MaterialTheme.typography.bodyMedium,
                color = StudioTextMuted
            )
            if (onSmartScanClick != null) {
                Button(
                    onClick = {
                        onDismiss()
                        onSmartScanClick()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StudioAccentPurple),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("add_page_smart_scan_option")
                ) {
                    Icon(Icons.Filled.AutoAwesome, contentDescription = null)
                    Spacer(Modifier.width(10.dp))
                    Text("Smart Document Scan (Auto Corners)", fontWeight = FontWeight.SemiBold)
                }
            }
            Button(
                onClick = {
                    onDismiss()
                    onCameraClick()
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (onSmartScanClick != null) StudioDarkSurface else StudioAccentPurple
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("add_page_camera_option")
            ) {
                Icon(Icons.Filled.AddAPhoto, contentDescription = null)
                Spacer(Modifier.width(10.dp))
                Text("Scan Another Page (Camera)", fontWeight = FontWeight.SemiBold)
            }
            OutlinedButton(
                onClick = {
                    onDismiss()
                    onGalleryClick()
                },
                border = BorderStroke(1.dp, StudioLightPurple.copy(alpha = 0.6f)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("add_page_gallery_option")
            ) {
                Icon(Icons.Filled.PhotoLibrary, contentDescription = null, tint = StudioLightPurple)
                Spacer(Modifier.width(10.dp))
                Text("Import Photos from Gallery", color = StudioTextPrimary, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StudioSaveShareSheet(
    documentTitle: String,
    pageCount: Int,
    isProcessing: Boolean,
    onDismiss: () -> Unit,
    onSave: (ExportFormat, ExportQuality) -> Unit,
    onShare: (ExportFormat, ExportQuality) -> Unit
) {
    var selectedFormat by remember { mutableStateOf(ExportFormat.PDF) }
    var selectedQuality by remember { mutableStateOf(ExportQuality.HIGH) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = StudioDarkBar,
        contentColor = StudioTextPrimary,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Save or Share Scan",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = StudioTextPrimary
                )
                Text(
                    text = "\"${documentTitle.ifBlank { "SF Scan" }}\" • ${
                        if (selectedFormat == ExportFormat.PDF) {
                            "$pageCount page(s) combined into 1 PDF"
                        } else {
                            "$pageCount page(s) as ${selectedFormat.label} image(s)"
                        }
                    }",
                    style = MaterialTheme.typography.bodySmall,
                    color = StudioTextMuted
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Format",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = StudioTextPrimary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ExportFormat.entries.forEach { format ->
                        val active = selectedFormat == format
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) StudioAccentPurple else StudioDarkSurface,
                            border = BorderStroke(
                                1.dp,
                                if (active) StudioLightPurple else StudioDarkBorder
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { selectedFormat = format }
                                .testTag("share_format_${format.name.lowercase()}")
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = format.label,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = if (active) StudioTextPrimary else StudioTextMuted
                                )
                            }
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Quality",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = StudioTextPrimary
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExportQuality.entries.forEach { quality ->
                        val active = selectedQuality == quality
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) StudioAccentPurple.copy(alpha = 0.22f) else StudioDarkSurface,
                            border = BorderStroke(
                                width = if (active) 1.5.dp else 1.dp,
                                color = if (active) StudioAccentPurple else StudioDarkBorder
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { selectedQuality = quality }
                                .testTag("share_quality_${quality.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(
                                        text = quality.label,
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (active) StudioLightPurple else StudioTextPrimary
                                    )
                                    Text(
                                        text = quality.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = StudioTextMuted
                                    )
                                }
                                if (active) {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = "Selected",
                                        tint = StudioLightPurple,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { onSave(selectedFormat, selectedQuality) },
                    enabled = !isProcessing,
                    border = BorderStroke(1.dp, StudioLightPurple.copy(alpha = 0.7f)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("scanner_confirm_save")
                ) {
                    Icon(Icons.Filled.Save, contentDescription = null, tint = StudioLightPurple, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save ${selectedFormat.label}", color = StudioTextPrimary, fontWeight = FontWeight.SemiBold)
                }

                Button(
                    onClick = { onShare(selectedFormat, selectedQuality) },
                    enabled = !isProcessing,
                    colors = ButtonDefaults.buttonColors(containerColor = StudioAccentPurple),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("scanner_confirm_share_btn")
                ) {
                    if (isProcessing) {
                        CircularProgressIndicator(color = StudioTextPrimary, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Share ${selectedFormat.label}", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
