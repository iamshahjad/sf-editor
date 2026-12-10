package com.example.examtools

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.BorderColor
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PhotoSizeSelectLarge
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.SfEditorContainer
import com.example.core.ui.SfStatusBanner
import com.example.core.ui.rememberSingleImagePicker
import com.example.core.ui.takePersistableReadPermissionSafe
import com.example.ui.theme.AmberGold
import com.example.ui.theme.Cobalt500
import com.example.ui.theme.Cobalt600
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.ExamLavender100
import com.example.ui.theme.ExamLavender200
import com.example.ui.theme.ExamLavender400
import com.example.ui.theme.ExamLavender50
import com.example.ui.theme.ExamPurple600
import com.example.ui.theme.ExamPurple700
import com.example.ui.theme.ExamPurpleDarkSurface
import com.example.ui.theme.IndigoAccent
import com.example.ui.theme.PureWhite
import com.example.ui.theme.TealCyan
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExamImageStudioScreen(
    toolType: ExamImageToolType,
    container: SfEditorContainer,
    onBack: () -> Unit,
    onOpenPdfReader: (Long) -> Unit
) {
    val context = LocalContext.current
    val vm: ExamImageStudioViewModel = viewModel(
        key = "exam_image_tool_${toolType.name}",
        factory = ExamImageStudioViewModel.Factory(container, toolType)
    )
    val state by vm.uiState.collectAsStateWithLifecycle()
    val presets = remember(toolType) { ExamPortalPresets.presetsFor(toolType) }

    val isDark = MaterialTheme.colorScheme.background.red < 0.2f
    val accentColor = when (toolType) {
        ExamImageToolType.PHOTO_RESIZER -> Cobalt600
        ExamImageToolType.SIGNATURE_RESIZER -> IndigoAccent
        ExamImageToolType.THUMB_RESIZER -> TealCyan
        ExamImageToolType.PASSPORT_PHOTO_MAKER -> ExamPurple600
    }
    val toolIcon = when (toolType) {
        ExamImageToolType.PHOTO_RESIZER -> Icons.Filled.PhotoSizeSelectLarge
        ExamImageToolType.SIGNATURE_RESIZER -> Icons.Filled.BorderColor
        ExamImageToolType.THUMB_RESIZER -> Icons.Filled.Fingerprint
        ExamImageToolType.PASSPORT_PHOTO_MAKER -> Icons.Filled.Badge
    }

    // Zero-permission Android Photo Picker with GetContent("image/*") fallback
    val launchPhotoPicker = rememberSingleImagePicker { uri ->
        vm.selectImageFromUri(uri)
    }

    // SAF fallback for image files stored in Drive/Downloads
    val safImageLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            context.takePersistableReadPermissionSafe(uri)
            vm.selectImageFromUri(uri)
        }
    }

    // Immediately open native Photos / Albums when launching this image tool
    var autoLaunchedPicker by rememberSaveable(toolType) { mutableStateOf(false) }
    LaunchedEffect(toolType) {
        if (!autoLaunchedPicker && !state.hasSourceImage) {
            autoLaunchedPicker = true
            launchPhotoPicker()
        }
    }

    // SAF JPG export
    val exportJpgLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("image/jpeg")
    ) { uri ->
        if (uri != null) vm.exportProcessedJpgToSaf(uri)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("exam_img_back_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Column {
                        Text(toolType.title, style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = "100% Offline • Exact Portal Sizing",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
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
            state.errorMessage?.let { err ->
                item { SfStatusBanner(message = err, isError = true, onDismiss = vm::dismissBanner) }
            }
            state.statusMessage?.let { msg ->
                item { SfStatusBanner(message = msg, isError = false, onDismiss = vm::dismissBanner) }
            }

            // Header Banner
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = if (isDark) ExamPurpleDarkSurface else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shadowElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(accentColor),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(toolIcon, contentDescription = toolType.title, tint = PureWhite, modifier = Modifier.size(26.dp))
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Filled.Shield, contentDescription = null, tint = EmeraldSuccess, modifier = Modifier.size(14.dp))
                                Text(
                                    text = "100% Offline Processing",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmeraldSuccess,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Text(
                                text = toolType.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Upload / Pick Image Controls
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("1. Select Source Image", style = MaterialTheme.typography.titleMedium)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = launchPhotoPicker,
                                colors = ButtonDefaults.buttonColors(containerColor = accentColor, contentColor = PureWhite),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("exam_img_pick_gallery")
                            ) {
                                Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Gallery")
                            }
                            OutlinedButton(
                                onClick = { safImageLauncher.launch(arrayOf("image/*")) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("exam_img_pick_files")
                            ) {
                                Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Files")
                            }
                        }
                        state.sourceFileName?.let { fileName ->
                            Text(
                                text = "Loaded: $fileName",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Live Processed Preview Card
            if (state.hasSourceImage) {
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Live Output Preview", style = MaterialTheme.typography.titleMedium)
                                IconButton(
                                    onClick = vm::rotate90,
                                    modifier = Modifier.testTag("exam_img_rotate_btn")
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = "Rotate 90 degrees")
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 160.dp, max = 260.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center
                            ) {
                                val res = state.processedResult
                                if (state.isProcessing) {
                                    CircularProgressIndicator(color = accentColor)
                                } else if (res != null) {
                                    Image(
                                        bitmap = res.previewBitmap.asImageBitmap(),
                                        contentDescription = "Processed ${toolType.title} preview",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 150.dp, max = 240.dp)
                                            .padding(10.dp)
                                    )
                                }
                            }

                            state.processedResult?.let { res ->
                                val withinLimit = res.sizeKb <= state.config.maxKb + 0.2
                                val statusColor = if (withinLimit) EmeraldSuccess else AmberGold
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = statusColor.copy(alpha = 0.14f)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = statusColor, modifier = Modifier.size(15.dp))
                                            Text(
                                                text = String.format(Locale.US, "%.1f KB / Max %d KB", res.sizeKb, state.config.maxKb),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = statusColor,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                    Text(
                                        text = "${res.widthPx} × ${res.heightPx} px • Q${res.qualityUsed}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Left / Right Thumb Selector (only for Thumb Resizer)
            if (toolType == ExamImageToolType.THUMB_RESIZER) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Thumb Impression Side", style = MaterialTheme.typography.titleMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                ThumbSide.entries.forEach { side ->
                                    FilterChip(
                                        selected = state.config.thumbSide == side,
                                        onClick = { vm.setThumbSide(side) },
                                        label = { Text(side.label) },
                                        modifier = Modifier.testTag("thumb_side_${side.name.lowercase()}")
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Exam Portal Presets & Custom Sizing
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("2. Portal Preset & Target Size", style = MaterialTheme.typography.titleMedium)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(presets, key = { it.id }) { preset ->
                                val selected = state.selectedPresetId == preset.id
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selected) accentColor.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant,
                                    border = BorderStroke(
                                        width = if (selected) 1.5.dp else 1.dp,
                                        color = if (selected) accentColor else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                                    ),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { vm.applyPreset(preset) }
                                        .testTag("preset_${preset.id}")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = preset.label,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (selected) accentColor else MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = preset.detail,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = state.widthInput,
                                onValueChange = { vm.updateCustomDimensions(it.filter(Char::isDigit), state.heightInput, state.maxKbInput) },
                                label = { Text("Width px") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("exam_img_width_input")
                            )
                            OutlinedTextField(
                                value = state.heightInput,
                                onValueChange = { vm.updateCustomDimensions(state.widthInput, it.filter(Char::isDigit), state.maxKbInput) },
                                label = { Text("Height px") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("exam_img_height_input")
                            )
                            OutlinedTextField(
                                value = state.maxKbInput,
                                onValueChange = { vm.updateCustomDimensions(state.widthInput, state.heightInput, it.filter(Char::isDigit)) },
                                label = { Text("Max KB") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("exam_img_maxkb_input")
                            )
                        }
                    }
                }
            }

            // Enhancement & Formatting Options
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("3. Quality & Formatting", style = MaterialTheme.typography.titleMedium)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Center-Crop to Exact Aspect", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    "Fill frame cleanly without white margins",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = state.config.centerCropToAspect,
                                onCheckedChange = vm::setCenterCrop
                            )
                        }

                        if (toolType == ExamImageToolType.SIGNATURE_RESIZER || toolType == ExamImageToolType.THUMB_RESIZER) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Auto Ink Cleanup & White Background", style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        "Removes paper shadows and sharpens ink strokes",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = state.config.enhanceInkAndWhitenBg,
                                    onCheckedChange = vm::setEnhanceInk
                                )
                            }
                        }

                        if (toolType == ExamImageToolType.PHOTO_RESIZER || toolType == ExamImageToolType.PASSPORT_PHOTO_MAKER) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Add Crisp Studio Border", style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        "Thin outline for clean cutting & form upload",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = state.config.addStudioBorder,
                                    onCheckedChange = vm::setStudioBorder
                                )
                            }

                            Text("Canvas Fill Style", style = MaterialTheme.typography.labelLarge)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(PassportBgStyle.entries) { style ->
                                    FilterChip(
                                        selected = state.config.backgroundStyle == style,
                                        onClick = { vm.setBackgroundStyle(style) },
                                        label = { Text(style.label) }
                                    )
                                }
                            }

                            Text("Optional Name & Date Strip (SSC / Exam Forms)", style = MaterialTheme.typography.labelLarge)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = state.config.captionName,
                                    onValueChange = { vm.setCaption(it, state.config.captionDate) },
                                    label = { Text("Candidate Name") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = state.config.captionDate,
                                    onValueChange = { vm.setCaption(state.config.captionName, it) },
                                    label = { Text("Photo Date") },
                                    placeholder = { Text("DD-MM-YYYY") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            // Passport Photo Printable Sheet Generator (exclusive to Passport Photo Maker)
            if (toolType == ExamImageToolType.PASSPORT_PHOTO_MAKER) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, ExamPurple600.copy(alpha = 0.45f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("Printable Passport Sheet (PDF)", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Arrange copies with exact millimeter dimensions and subtle cut lines ready for studio printing.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(PassportSheetLayout.entries) { layout ->
                                    FilterChip(
                                        selected = state.selectedSheetLayout == layout,
                                        onClick = { vm.setSheetLayout(layout) },
                                        label = { Text(layout.label) }
                                    )
                                }
                            }
                            Button(
                                onClick = vm::generatePrintablePassportSheetPdf,
                                enabled = state.processedResult != null && !state.isProcessing,
                                colors = ButtonDefaults.buttonColors(containerColor = ExamPurple700, contentColor = PureWhite),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("passport_generate_sheet_pdf")
                            ) {
                                Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Generate Printable Photo Sheet PDF")
                            }
                            state.savedSheetPdfDoc?.let { pdfDoc ->
                                OutlinedButton(
                                    onClick = { onOpenPdfReader(pdfDoc.id) },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Open Printable Sheet in PDF Reader")
                                }
                            }
                        }
                    }
                }
            }

            // Save / Export / Share Actions
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = vm::saveProcessedJpgToDocuments,
                        enabled = state.processedResult != null && !state.isProcessing,
                        colors = ButtonDefaults.buttonColors(containerColor = Cobalt500, contentColor = PureWhite),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("exam_img_save_jpg")
                    ) {
                        Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Save Resized JPG to SF Editor")
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val defaultName = "${toolType.name.lowercase()}_${state.config.targetWidthPx}x${state.config.targetHeightPx}.jpg"
                                exportJpgLauncher.launch(defaultName)
                            },
                            enabled = state.processedResult != null && !state.isProcessing,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("exam_img_export_saf")
                        ) {
                            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Save As JPG")
                        }
                        OutlinedButton(
                            onClick = {
                                val savedFile = state.savedImageFile
                                if (savedFile != null && savedFile.exists()) {
                                    val shareIntent = container.fileManager.createShareIntent(savedFile, "image/jpeg")
                                    context.startActivity(Intent.createChooser(shareIntent, "Share ${toolType.title}"))
                                }
                            },
                            enabled = state.savedImageFile != null,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("exam_img_share_btn")
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Share")
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(18.dp)) }
        }
    }
}
