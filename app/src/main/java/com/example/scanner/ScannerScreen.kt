package com.example.scanner

import android.Manifest
import android.content.ClipData
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.SfEditorContainer
import com.example.core.ui.rememberMultiImagePicker
import com.example.ui.theme.PureWhite
import java.io.File

private val PrimaryViolet = Color(0xFF7C3AED)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScannerScreen(
    container: SfEditorContainer,
    onNavigateBack: () -> Unit,
    onOpenDocument: (Long) -> Unit
) {
    val vm: ScannerViewModel = viewModel(factory = ScannerViewModel.Factory(container))
    val state by vm.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> hasCameraPermission = granted }

    val launchGalleryPicker = rememberMultiImagePicker(maxItems = 25) { uris ->
        vm.onImportImages(uris)
    }

    var showSaveDialog by remember { mutableStateOf(false) }
    var saveFileName by remember { mutableStateOf("") }
    var saveFormat by remember { mutableStateOf(ExportFormat.PDF) }
    var saveQuality by remember { mutableStateOf(ExportQuality.HIGH) }
    var showShareSheet by remember { mutableStateOf(false) }

    fun launchAndroidShareSheet(files: List<File>, mimeType: String) {
        if (files.isEmpty()) return
        val uris = ArrayList<Uri>(files.map { container.fileManager.getFileProviderUri(it) })
        val shareIntent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uris.first())
                putExtra(Intent.EXTRA_SUBJECT, files.first().name)
                clipData = ClipData.newRawUri(files.first().name, uris.first())
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            val clip = ClipData.newRawUri(files.first().name, uris.first()).apply {
                for (i in 1 until uris.size) {
                    addItem(ClipData.Item(uris[i]))
                }
            }
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = mimeType
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                putExtra(Intent.EXTRA_SUBJECT, "Scanned Document (${files.size} pages)")
                clipData = clip
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        context.startActivity(Intent.createChooser(shareIntent, "Share Scanned Document"))
    }

    LaunchedEffect(state.lastSavedDocument) {
        val saved = state.lastSavedDocument
        if (saved != null && saved.mimeType == "application/pdf") {
            vm.clearSavedDocumentEvent()
            onOpenDocument(saved.id)
        }
    }

    BackHandler {
        when (state.stage) {
            ScannerStage.CROP_ADJUST -> {
                if (state.pages.isNotEmpty()) vm.openReviewStudio() else onNavigateBack()
            }
            ScannerStage.REVIEW_AND_EDIT -> onNavigateBack()
            ScannerStage.CAMERA_CAPTURE -> {
                if (state.pages.isNotEmpty()) vm.openReviewStudio() else onNavigateBack()
            }
        }
    }

    when (state.stage) {
        ScannerStage.CAMERA_CAPTURE -> {
            ScannerCameraStage(
                state = state,
                hasCameraPermission = hasCameraPermission,
                onRequestPermission = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
                onImportGallery = launchGalleryPicker,
                onModeSelected = vm::setMode,
                onToggleFlash = vm::toggleFlash,
                onToggleAutoCapture = vm::toggleAutoCapture,
                onPhotoCaptured = vm::onCapturedFile,
                onOpenReview = vm::openReviewStudio,
                onBack = {
                    if (state.pages.isNotEmpty()) vm.openReviewStudio() else onNavigateBack()
                },
                tempDir = container.fileManager.tempDir
            )
        }

        ScannerStage.CROP_ADJUST -> {
            ScannerCropStage(
                state = state,
                fileManager = container.fileManager,
                onCornerDrag = vm::updateQuadCorner,
                onAutoDetect = vm::autoDetectCurrentQuad,
                onApplyCrop = vm::applyCropAndProceedToReview,
                onBack = { vm.openReviewStudio() }
            )
        }

        ScannerStage.REVIEW_AND_EDIT -> {
            ScannerReviewStage(
                state = state,
                fileManager = container.fileManager,
                onBack = onNavigateBack,
                onSelectPage = vm::selectPage,
                onAddMoreCamera = vm::openCameraForMorePages,
                onAddMoreGallery = launchGalleryPicker,
                onEditCrop = { vm.openCropEditor(state.selectedPageIndex) },
                onRotate = vm::rotateCurrentPage,
                onRetake = { vm.startRetakePage(state.selectedPageIndex) },
                onDeletePage = { vm.deletePage(state.selectedPageIndex) },
                onReorderPage = vm::reorderPage,
                onFilterChange = { filter -> vm.updateCurrentAdjustments { it.copy(filter = filter) } },
                onBrightnessChange = { b -> vm.updateCurrentAdjustments { it.copy(brightness = b) } },
                onContrastChange = { c -> vm.updateCurrentAdjustments { it.copy(contrast = c) } },
                onSharpnessChange = { sh -> vm.updateCurrentAdjustments { it.copy(sharpness = sh) } },
                onDismissBanner = vm::clearBanner,
                onShareClick = { showShareSheet = true },
                onSaveClick = {
                    saveFileName = ""
                    showSaveDialog = true
                }
            )
        }
    }

    if (showShareSheet) {
        ScannerShareBottomSheet(
            pageCount = state.pages.size,
            isProcessing = state.isProcessing,
            onDismiss = { showShareSheet = false },
            onConfirmShare = { format, quality ->
                vm.exportForShare(format = format, quality = quality) { files, mimeType ->
                    showShareSheet = false
                    launchAndroidShareSheet(files, mimeType)
                }
            }
        )
    }

    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text("Save Scanned Document") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = if (saveFormat == ExportFormat.PDF) {
                            "Saves ${state.pages.size} page(s) as a local PDF document offline."
                        } else {
                            "Saves ${state.pages.size} enhanced page(s) as ${saveFormat.label} image(s) in Documents."
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OutlinedTextField(
                        value = saveFileName,
                        onValueChange = { saveFileName = it },
                        label = { Text("Document Name (optional)") },
                        placeholder = { Text("e.g., Notes_Scan") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("scanner_save_name_input")
                    )
                    Text("Format", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ExportFormat.entries.forEach { fmt ->
                            val selected = saveFormat == fmt
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) PrimaryViolet else Color(0xFFF3EEFF),
                                border = BorderStroke(1.dp, if (selected) PrimaryViolet else Color(0xFFE9E4F5)),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { saveFormat = fmt }
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = fmt.label,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = if (selected) PureWhite else PrimaryViolet
                                    )
                                }
                            }
                        }
                    }
                    Text("Quality", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ExportQuality.entries.forEach { q ->
                            val selected = saveQuality == q
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) PrimaryViolet else Color(0xFFF3EEFF),
                                border = BorderStroke(1.dp, if (selected) PrimaryViolet else Color(0xFFE9E4F5)),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { saveQuality = q }
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = q.label,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (selected) PureWhite else PrimaryViolet
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showSaveDialog = false
                        vm.saveScan(saveFileName, saveFormat, saveQuality)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryViolet),
                    modifier = Modifier.testTag("scanner_confirm_save")
                ) {
                    Text("Save ${saveFormat.label}")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) { Text("Cancel") }
            }
        )
    }
}
