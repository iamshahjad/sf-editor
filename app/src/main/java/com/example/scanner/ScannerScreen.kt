package com.example.scanner

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.SfEditorContainer
import com.example.core.ui.InSectionResultExportSheet
import com.example.core.ui.rememberMultiImagePicker
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import java.io.File

private tailrec fun Context.findActivityOrNull(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivityOrNull()
    else -> null
}

@Composable
fun ScannerScreen(
    container: SfEditorContainer,
    initialMode: ScanMode? = null,
    onNavigateBack: () -> Unit,
    onOpenDocument: (Long) -> Unit
) {
    val vm: ScannerViewModel = viewModel(factory = ScannerViewModel.Factory(container))
    val state by vm.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LaunchedEffect(initialMode) {
        if (initialMode != null && state.pages.isEmpty() && state.mode != initialMode) {
            vm.setMode(initialMode)
        }
    }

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

    // Google ML Kit On-Device Document Scanner (SCANNER_MODE_FULL: auto edges, manual 4-point drag handles, perspective deskew, multi-page)
    val mlKitScanner = remember {
        val options = GmsDocumentScannerOptions.Builder()
            .setGalleryImportAllowed(true)
            .setPageLimit(25)
            .setResultFormats(
                GmsDocumentScannerOptions.RESULT_FORMAT_JPEG,
                GmsDocumentScannerOptions.RESULT_FORMAT_PDF
            )
            .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
            .build()
        GmsDocumentScanning.getClient(options)
    }

    val mlKitLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { activityResult ->
        if (activityResult.resultCode == Activity.RESULT_OK) {
            val scanResult = GmsDocumentScanningResult.fromActivityResultIntent(activityResult.data)
            val pageUris = scanResult?.pages?.mapNotNull { it.imageUri }.orEmpty()
            if (pageUris.isNotEmpty()) {
                vm.onImportMlKitPages(pageUris)
            }
        }
    }

    fun launchMlKitDocumentScanner() {
        val activity = context.findActivityOrNull() ?: return
        mlKitScanner.getStartScanIntent(activity)
            .addOnSuccessListener { intentSender ->
                runCatching {
                    mlKitLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
                }
            }
            .addOnFailureListener {
                // Play Services / ML Kit Document Scanner unavailable on this device; stay on built-in CameraX + 4-corner scanner
            }
    }

    // Automatically launch ML Kit Document Scanner when entering the primary "Scan PDF" flow
    var hasAutoLaunchedMlKit by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(initialMode) {
        if (initialMode == null && !hasAutoLaunchedMlKit && state.pages.isEmpty()) {
            hasAutoLaunchedMlKit = true
            launchMlKitDocumentScanner()
        }
    }

    var showSaveShareSheet by remember { mutableStateOf(false) }
    var showQualityCheckerSheet by remember { mutableStateOf(false) }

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
                putExtra(Intent.EXTRA_SUBJECT, "${state.documentTitle} (${files.size} pages)")
                clipData = clip
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        context.startActivity(Intent.createChooser(shareIntent, "Share Scanned Document"))
    }

    // Keep user right inside Scanner after saving so they can choose PDF/PNG/JPEG, Save to Device, or Share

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
                onLaunchSmartScanner = ::launchMlKitDocumentScanner,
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
                onTitleChange = vm::updateDocumentTitle,
                onSelectPage = vm::selectPage,
                onAddMoreCamera = vm::openCameraForMorePages,
                onAddMoreGallery = launchGalleryPicker,
                onAddMoreSmartScan = ::launchMlKitDocumentScanner,
                onEditCrop = { vm.openCropEditor(state.selectedPageIndex) },
                onRotate = vm::rotateCurrentPage,
                onRetake = { vm.startRetakePage(state.selectedPageIndex) },
                onDeletePage = { vm.deletePage(state.selectedPageIndex) },
                onReorderPage = vm::reorderPage,
                onSelectFilter = vm::selectFilter,
                onApplyFilterToAllChange = vm::setApplyFilterToAllPages,
                onFilterIntensityChange = vm::setFilterIntensity,
                onBrightnessChange = { b -> vm.updateCurrentAdjustments { it.copy(brightness = b) } },
                onContrastChange = { c -> vm.updateCurrentAdjustments { it.copy(contrast = c) } },
                onPageSizeChange = vm::setPageSizePreset,
                onCommitStrokes = vm::applyStrokesToCurrentPage,
                onRunOcr = vm::runOcrOnCurrentPage,
                onClearOcr = vm::clearOcrResult,
                onDismissBanner = vm::clearBanner,
                onAutoName = vm::runAutoDocumentNaming,
                onSelectIdCardPreset = vm::setIdCardPreset,
                onSmartClean = { vm.runSmartCleanCurrentPage(refreshQualityAfter = false) },
                onOpenQualityCheck = {
                    showQualityCheckerSheet = true
                    vm.runQualityCheck(state.qualityTargetKb)
                },
                onQuickSavePdf = {
                    showQualityCheckerSheet = true
                    vm.runQualityCheck(state.qualityTargetKb)
                },
                onOpenSaveShareSheet = { showSaveShareSheet = true }
            )
        }
    }

    if (showQualityCheckerSheet) {
        SmartDocumentQualitySheet(
            report = state.qualityReport,
            isAnalyzing = state.isAnalyzingQuality,
            selectedTargetKb = state.qualityTargetKb,
            onSelectTargetKb = { kb -> vm.runQualityCheck(kb) },
            onRunSmartClean = { vm.runSmartCleanCurrentPage(refreshQualityAfter = true) },
            onAdjustCrop = { vm.openCropEditor(state.selectedPageIndex) },
            onRetakePage = { vm.startRetakePage(state.selectedPageIndex) },
            onSaveCompressed = { quality ->
                vm.saveScan(
                    customName = state.documentTitle,
                    format = ExportFormat.PDF,
                    quality = quality
                )
            },
            onDismiss = { showQualityCheckerSheet = false }
        )
    }

    if (showSaveShareSheet) {
        StudioSaveShareSheet(
            documentTitle = state.documentTitle,
            pageCount = state.pages.size,
            isProcessing = state.isProcessing,
            onDismiss = { showSaveShareSheet = false },
            onSave = { format, quality ->
                showSaveShareSheet = false
                vm.saveScan(
                    customName = state.documentTitle,
                    format = format,
                    quality = quality
                )
            },
            onShare = { format, quality ->
                vm.exportForShare(
                    format = format,
                    quality = quality,
                    customName = state.documentTitle
                ) { files, mimeType ->
                    showSaveShareSheet = false
                    launchAndroidShareSheet(files, mimeType)
                }
            }
        )
    }

    state.lastExportSource?.let { exportSource ->
        InSectionResultExportSheet(
            source = exportSource,
            container = container,
            onDismiss = { vm.clearSavedDocumentEvent() },
            onOpenInViewer = { id ->
                vm.clearSavedDocumentEvent()
                onOpenDocument(id)
            }
        )
    }
}
