package com.example.scanner

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.storage.DocumentFileManager
import com.example.core.ui.SfStatusBanner
import com.example.ui.theme.PureWhite
import java.io.File
import java.util.Locale

private val StudioPurple = Color(0xFF7C3AED)
private val StudioLavenderBg = Color(0xFFF3EEFF)
private val StudioBorder = Color(0xFFE9E4F5)

private enum class ActiveStudioTray {
    NONE,
    FILTERS,
    REORDER
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ScannerReviewStage(
    state: ScannerUiState,
    fileManager: DocumentFileManager,
    onBack: () -> Unit,
    onSelectPage: (Int) -> Unit,
    onAddMoreCamera: () -> Unit,
    onAddMoreGallery: () -> Unit,
    onEditCrop: () -> Unit,
    onRotate: () -> Unit,
    onRetake: () -> Unit,
    onDeletePage: () -> Unit,
    onReorderPage: (Int, Int) -> Unit,
    onFilterChange: (ScanFilterType) -> Unit,
    onBrightnessChange: (Float) -> Unit,
    onContrastChange: (Float) -> Unit,
    onSharpnessChange: (Float) -> Unit,
    onDismissBanner: () -> Unit,
    onShareClick: () -> Unit,
    onSaveClick: () -> Unit
) {
    val currentPage = state.pages.getOrNull(state.selectedPageIndex)
    var activeTray by remember { mutableStateOf(ActiveStudioTray.FILTERS) }
    var showAddPageSheet by remember { mutableStateOf(false) }
    var showFineTuneSliders by remember { mutableStateOf(false) }

    val previewBitmap by produceState<Bitmap?>(
        initialValue = null,
        key1 = currentPage?.processedFilePath,
        key2 = state.previewRevision
    ) {
        value = currentPage?.let {
            fileManager.decodeSampledBitmapFromFile(File(it.processedFilePath), 1600)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Scan Studio",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (state.pages.isNotEmpty()) {
                            Surface(
                                shape = CircleShape,
                                color = StudioLavenderBg,
                                border = BorderStroke(1.dp, StudioPurple.copy(alpha = 0.25f)),
                                modifier = Modifier.testTag("scanner_page_counter_badge")
                            ) {
                                Text(
                                    text = "Page ${state.selectedPageIndex + 1} of ${state.pages.size}",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = StudioPurple,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("review_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    OutlinedButton(
                        onClick = onShareClick,
                        enabled = state.pages.isNotEmpty() && !state.isProcessing,
                        border = BorderStroke(1.dp, StudioPurple.copy(alpha = 0.45f)),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("scanner_share_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Share,
                            contentDescription = "Share scan",
                            tint = StudioPurple,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Share",
                            color = StudioPurple,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Button(
                        onClick = onSaveClick,
                        enabled = state.pages.isNotEmpty() && !state.isProcessing,
                        colors = ButtonDefaults.buttonColors(containerColor = StudioPurple),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .testTag("scanner_save_pdf_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Save,
                            contentDescription = "Save scan",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Save",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }
                }
            )
        },
        bottomBar = {
            // Rearranged Bottom Editing Toolbar: Add Page | Filters | Reorder | Rotate | Delete
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 4.dp,
                shadowElevation = 6.dp
            ) {
                Column(modifier = Modifier.navigationBarsPadding()) {
                    HorizontalDivider(color = StudioBorder)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BottomToolButton(
                            icon = Icons.Filled.AddCircleOutline,
                            label = "Add Page",
                            selected = false,
                            enabled = !state.isProcessing,
                            testTag = "review_add_page_btn",
                            onClick = { showAddPageSheet = true }
                        )
                        BottomToolButton(
                            icon = Icons.Filled.AutoAwesome,
                            label = "Filters",
                            selected = activeTray == ActiveStudioTray.FILTERS,
                            enabled = currentPage != null,
                            testTag = "review_filters_btn",
                            onClick = {
                                activeTray = if (activeTray == ActiveStudioTray.FILTERS) {
                                    ActiveStudioTray.NONE
                                } else {
                                    ActiveStudioTray.FILTERS
                                }
                            }
                        )
                        BottomToolButton(
                            icon = Icons.Filled.SwapHoriz,
                            label = "Reorder",
                            selected = activeTray == ActiveStudioTray.REORDER,
                            enabled = state.pages.size > 1,
                            testTag = "review_reorder_btn",
                            onClick = {
                                activeTray = if (activeTray == ActiveStudioTray.REORDER) {
                                    ActiveStudioTray.NONE
                                } else {
                                    ActiveStudioTray.REORDER
                                }
                            }
                        )
                        BottomToolButton(
                            icon = Icons.AutoMirrored.Filled.RotateRight,
                            label = "Rotate",
                            selected = false,
                            enabled = currentPage != null && !state.isProcessing,
                            testTag = "scan_rotate_btn",
                            onClick = onRotate
                        )
                        BottomToolButton(
                            icon = Icons.Filled.DeleteOutline,
                            label = "Delete",
                            selected = false,
                            enabled = currentPage != null && !state.isProcessing,
                            tint = MaterialTheme.colorScheme.error,
                            testTag = "scan_delete_btn",
                            onClick = onDeletePage
                        )
                    }
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            state.errorMessage?.let {
                SfStatusBanner(message = it, isError = true, onDismiss = onDismissBanner)
            }
            state.statusMessage?.let {
                SfStatusBanner(message = it, isError = false, onDismiss = onDismissBanner)
            }

            // Document Preview Card with Quick Crop & Retake pills
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, StudioBorder)
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    if (previewBitmap != null && !previewBitmap!!.isRecycled) {
                        Image(
                            bitmap = previewBitmap!!.asImageBitmap(),
                            contentDescription = "Scanned page ${state.selectedPageIndex + 1} preview",
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(10.dp),
                            contentScale = ContentScale.Fit
                        )
                    } else if (!state.isProcessing) {
                        CircularProgressIndicator(
                            color = StudioPurple,
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }

                    // Quick Crop & Retake overlay chips
                    if (currentPage != null) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color.Black.copy(alpha = 0.65f),
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable(onClick = onEditCrop)
                                    .testTag("scan_crop_btn")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Filled.Crop, contentDescription = "Adjust Crop", tint = PureWhite, modifier = Modifier.size(14.dp))
                                    Text("Crop", color = PureWhite, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            Surface(
                                shape = CircleShape,
                                color = Color.Black.copy(alpha = 0.65f),
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable(onClick = onRetake)
                                    .testTag("scan_retake_btn")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Filled.Refresh, contentDescription = "Retake", tint = PureWhite, modifier = Modifier.size(14.dp))
                                    Text("Retake", color = PureWhite, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }

                    if (state.isProcessing) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.28f)),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = StudioPurple)
                        }
                    }
                }
            }

            // Selectable Multi-Page Thumbnail Strip
            if (state.pages.size > 1 && activeTray != ActiveStudioTray.REORDER) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(vertical = 2.dp)
                ) {
                    itemsIndexed(state.pages, key = { _, p -> p.id }) { idx, item ->
                        PageThumbnailCard(
                            page = item,
                            pageNumber = idx + 1,
                            selected = idx == state.selectedPageIndex,
                            revision = state.previewRevision,
                            fileManager = fileManager,
                            onClick = { onSelectPage(idx) }
                        )
                    }
                }
            }

            // Expandable Filters Tray
            AnimatedVisibility(visible = activeTray == ActiveStudioTray.FILTERS && currentPage != null) {
                if (currentPage != null) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, StudioBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Document Filters",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                )
                                Surface(
                                    shape = CircleShape,
                                    color = if (showFineTuneSliders) StudioLavenderBg else MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable { showFineTuneSliders = !showFineTuneSliders }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Tune,
                                            contentDescription = "Fine tune",
                                            tint = StudioPurple,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = if (showFineTuneSliders) "Hide Tune" else "Fine Tune",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = StudioPurple
                                        )
                                    }
                                }
                            }

                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(ScanFilterType.quickToolbarFilters) { filter ->
                                    val selected = currentPage.adjustments.filter == filter
                                    FilterChip(
                                        selected = selected,
                                        onClick = { onFilterChange(filter) },
                                        label = {
                                            Text(
                                                text = filter.label,
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = StudioPurple,
                                            selectedLabelColor = PureWhite
                                        ),
                                        modifier = Modifier.testTag("scan_filter_${filter.name.lowercase()}")
                                    )
                                }
                            }

                            AnimatedVisibility(visible = showFineTuneSliders) {
                                var brightnessSlider by remember(currentPage.id) { mutableFloatStateOf(currentPage.adjustments.brightness) }
                                var contrastSlider by remember(currentPage.id) { mutableFloatStateOf(currentPage.adjustments.contrast) }
                                var sharpnessSlider by remember(currentPage.id) { mutableFloatStateOf(currentPage.adjustments.sharpness) }

                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("Brightness (${brightnessSlider.toInt()})", style = MaterialTheme.typography.labelMedium)
                                    Slider(
                                        value = brightnessSlider,
                                        onValueChange = { brightnessSlider = it },
                                        onValueChangeFinished = { onBrightnessChange(brightnessSlider) },
                                        valueRange = -50f..50f
                                    )
                                    Text("Contrast (${String.format(Locale.US, "%.2f", contrastSlider)}x)", style = MaterialTheme.typography.labelMedium)
                                    Slider(
                                        value = contrastSlider,
                                        onValueChange = { contrastSlider = it },
                                        onValueChangeFinished = { onContrastChange(contrastSlider) },
                                        valueRange = 0.6f..1.8f
                                    )
                                    Text("Sharpness (${(sharpnessSlider * 100).toInt()}%)", style = MaterialTheme.typography.labelMedium)
                                    Slider(
                                        value = sharpnessSlider,
                                        onValueChange = { sharpnessSlider = it },
                                        onValueChangeFinished = { onSharpnessChange(sharpnessSlider) },
                                        valueRange = 0f..1f
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Expandable Multi-Page Reorder Tray (drag horizontally OR tap move arrows)
            AnimatedVisibility(visible = activeTray == ActiveStudioTray.REORDER && state.pages.size > 1) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, StudioBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("scanner_reorder_panel")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Filled.DragIndicator, contentDescription = null, tint = StudioPurple, modifier = Modifier.size(18.dp))
                            Text(
                                text = "Reorder Pages (Drag or Tap Arrows)",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                        }

                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(vertical = 4.dp)
                        ) {
                            itemsIndexed(state.pages, key = { _, p -> "reorder_${p.id}" }) { idx, item ->
                                ReorderPageCard(
                                    page = item,
                                    index = idx,
                                    totalCount = state.pages.size,
                                    selected = idx == state.selectedPageIndex,
                                    revision = state.previewRevision,
                                    fileManager = fileManager,
                                    onSelect = { onSelectPage(idx) },
                                    onMoveLeft = { if (idx > 0) onReorderPage(idx, idx - 1) },
                                    onMoveRight = { if (idx < state.pages.lastIndex) onReorderPage(idx, idx + 1) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Add Page Bottom Sheet (Scan another page via Camera OR Import from Gallery)
    if (showAddPageSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAddPageSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Add Page to Document",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                )
                Text(
                    text = "Currently ${state.pages.size} page(s) in this session.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = {
                        showAddPageSheet = false
                        onAddMoreCamera()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StudioPurple),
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
                        showAddPageSheet = false
                        onAddMoreGallery()
                    },
                    border = BorderStroke(1.dp, StudioPurple.copy(alpha = 0.45f)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("add_page_gallery_option")
                ) {
                    Icon(Icons.Filled.PhotoLibrary, contentDescription = null, tint = StudioPurple)
                    Spacer(Modifier.width(10.dp))
                    Text("Import from Gallery", color = StudioPurple, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun BottomToolButton(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    enabled: Boolean,
    tint: Color = if (selected) StudioPurple else MaterialTheme.colorScheme.onSurface,
    testTag: String,
    onClick: () -> Unit
) {
    val activeTint = if (enabled) tint else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.32f)
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) StudioLavenderBg else Color.Transparent)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = activeTint,
            modifier = Modifier.size(22.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = activeTint,
            maxLines = 1
        )
    }
}

@Composable
private fun PageThumbnailCard(
    page: ScannedPageItem,
    pageNumber: Int,
    selected: Boolean,
    revision: Int,
    fileManager: DocumentFileManager,
    onClick: () -> Unit
) {
    val thumb by produceState<Bitmap?>(initialValue = null, key1 = page.processedFilePath, key2 = revision) {
        value = fileManager.decodeSampledBitmapFromFile(File(page.processedFilePath), 240)
    }

    Surface(
        modifier = Modifier
            .size(width = 62.dp, height = 84.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(
            width = if (selected) 2.5.dp else 1.dp,
            color = if (selected) StudioPurple else StudioBorder
        ),
        color = PureWhite
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (thumb != null && !thumb!!.isRecycled) {
                Image(
                    bitmap = thumb!!.asImageBitmap(),
                    contentDescription = "Page $pageNumber thumbnail",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            }
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 4.dp),
                shape = CircleShape,
                color = if (selected) StudioPurple else Color.Black.copy(alpha = 0.65f)
            ) {
                Text(
                    text = "$pageNumber",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = PureWhite,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp)
                )
            }
        }
    }
}

@Composable
private fun ReorderPageCard(
    page: ScannedPageItem,
    index: Int,
    totalCount: Int,
    selected: Boolean,
    revision: Int,
    fileManager: DocumentFileManager,
    onSelect: () -> Unit,
    onMoveLeft: () -> Unit,
    onMoveRight: () -> Unit
) {
    val thumb by produceState<Bitmap?>(initialValue = null, key1 = page.processedFilePath, key2 = revision) {
        value = fileManager.decodeSampledBitmapFromFile(File(page.processedFilePath), 240)
    }
    var accumulatedDrag by remember(page.id) { mutableFloatStateOf(0f) }

    Surface(
        modifier = Modifier
            .width(102.dp)
            .pointerInput(page.id, index) {
                detectHorizontalDragGestures(
                    onDragEnd = { accumulatedDrag = 0f },
                    onDragCancel = { accumulatedDrag = 0f },
                    onHorizontalDrag = { _, dragAmount ->
                        accumulatedDrag += dragAmount
                        if (accumulatedDrag > 72f && index < totalCount - 1) {
                            accumulatedDrag = 0f
                            onMoveRight()
                        } else if (accumulatedDrag < -72f && index > 0) {
                            accumulatedDrag = 0f
                            onMoveLeft()
                        }
                    }
                )
            },
        shape = RoundedCornerShape(12.dp),
        color = if (selected) StudioLavenderBg else MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) StudioPurple else StudioBorder)
    ) {
        Column(
            modifier = Modifier.padding(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(86.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(PureWhite)
                    .clickable(onClick = onSelect),
                contentAlignment = Alignment.Center
            ) {
                if (thumb != null && !thumb!!.isRecycled) {
                    Image(
                        bitmap = thumb!!.asImageBitmap(),
                        contentDescription = "Reorder page ${index + 1}",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                }
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(4.dp),
                    shape = CircleShape,
                    color = StudioPurple
                ) {
                    Text(
                        text = "${index + 1}",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = PureWhite,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onMoveLeft,
                    enabled = index > 0,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowLeft,
                        contentDescription = "Move earlier",
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = onMoveRight,
                    enabled = index < totalCount - 1,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowRight,
                        contentDescription = "Move later",
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ScannerShareBottomSheet(
    pageCount: Int,
    isProcessing: Boolean,
    onDismiss: () -> Unit,
    onConfirmShare: (ExportFormat, ExportQuality) -> Unit
) {
    var selectedFormat by remember { mutableStateOf(ExportFormat.PDF) }
    var selectedQuality by remember { mutableStateOf(ExportQuality.HIGH) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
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
                    text = "Share & Export Scan",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                )
                Text(
                    text = if (selectedFormat == ExportFormat.PDF) {
                        "Combines $pageCount page(s) into a single PDF document"
                    } else {
                        "Exports $pageCount page(s) as ${selectedFormat.label} image file(s)"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Format Selector: PDF, JPG, JPEG, PNG, WEBP
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "File Format",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ExportFormat.entries.forEach { format ->
                        val active = selectedFormat == format
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) StudioPurple else StudioLavenderBg,
                            border = BorderStroke(
                                1.dp,
                                if (active) StudioPurple else StudioBorder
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
                                    color = if (active) PureWhite else StudioPurple
                                )
                            }
                        }
                    }
                }
            }

            // Quality Selector: High, Medium, Compressed
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Export Quality",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExportQuality.entries.forEach { quality ->
                        val active = selectedQuality == quality
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) StudioLavenderBg else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                width = if (active) 1.5.dp else 1.dp,
                                color = if (active) StudioPurple else StudioBorder
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { selectedQuality = quality }
                                .testTag("share_quality_${quality.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(
                                        text = quality.label,
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (active) StudioPurple else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = quality.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (active) {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = "Selected",
                                        tint = StudioPurple,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Button(
                onClick = { onConfirmShare(selectedFormat, selectedQuality) },
                enabled = !isProcessing,
                colors = ButtonDefaults.buttonColors(containerColor = StudioPurple),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("scanner_confirm_share_btn")
            ) {
                if (isProcessing) {
                    CircularProgressIndicator(color = PureWhite, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Filled.Share, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Share as ${selectedFormat.label} (${selectedQuality.label})",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
