package com.example.home

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.automirrored.filled.CallMerge
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.BorderColor
import androidx.compose.material.icons.filled.BrandingWatermark
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhotoSizeSelectLarge
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.TextSnippet
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.SfEditorContainer
import com.example.core.ui.SfBrandMark
import com.example.core.ui.SfDocumentRowCard
import com.example.core.ui.SfEmptyDocumentsCard
import com.example.core.ui.SfSectionHeader
import com.example.core.ui.SfStatusBanner
import com.example.core.ui.SfToolActionTile
import com.example.examtools.ExamImageToolType
import com.example.pdftools.PdfToolId
import com.example.ui.theme.AmberGold
import com.example.ui.theme.BrandDarkSurface
import com.example.ui.theme.BrandDeepPurple
import com.example.ui.theme.BrandError
import com.example.ui.theme.BrandPrimary
import com.example.ui.theme.BrandSecondary
import com.example.ui.theme.BrandSuccess
import com.example.ui.theme.ExamLavender200
import com.example.ui.theme.ExamLavender400
import com.example.ui.theme.IndigoAccent
import com.example.ui.theme.PureWhite
import com.example.ui.theme.TealCyan
import kotlinx.coroutines.launch

private data class HomeMainAction(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val color: Color,
    val testTag: String,
    val onClick: () -> Unit
)

private data class QuickToolCardItem(
    val title: String,
    val icon: ImageVector,
    val color: Color,
    val testTag: String,
    val onClick: () -> Unit
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    container: SfEditorContainer,
    onOpenScanner: () -> Unit,
    onOpenReader: (Long) -> Unit,
    onOpenEditor: (Long, Boolean) -> Unit,
    onOpenTool: (PdfToolId) -> Unit,
    onOpenOcr: () -> Unit,
    onOpenAi: () -> Unit,
    onOpenExamAnalyzer: () -> Unit,
    onOpenExamImageTool: (ExamImageToolType) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAllDocuments: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val allDocs by container.repository.allDocuments.collectAsStateWithLifecycle(initialValue = emptyList())
    val recentDocs by container.repository.recentDocuments.collectAsStateWithLifecycle(initialValue = emptyList())
    val favoriteDocs by container.repository.favoriteDocuments.collectAsStateWithLifecycle(initialValue = emptyList())
    val pdfDocs = remember(allDocs) { allDocs.filter { it.name.endsWith(".pdf", true) } }

    var docPickerMode by remember { mutableStateOf<String?>(null) } // "VIEW", "EDIT", "SIGN"
    var statusBanner by remember { mutableStateOf<String?>(null) }

    val importPdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching { container.repository.importFromSafUri(uri) }
                    .onSuccess { doc ->
                        statusBanner = "Imported ${doc.name}"
                        if (doc.name.endsWith(".pdf", true)) onOpenReader(doc.id)
                    }
                    .onFailure { statusBanner = it.localizedMessage ?: "Import failed" }
            }
        }
    }

    val workspaceActions = listOf(
        HomeMainAction("Scan Document", "Auto-crop & enhance", Icons.Filled.DocumentScanner, BrandPrimary, "home_scan_doc", onOpenScanner),
        HomeMainAction("Edit PDF", "Text, notes & draw", Icons.Filled.EditNote, IndigoAccent, "home_edit_pdf") {
            if (pdfDocs.size == 1) onOpenEditor(pdfDocs.first().id, false) else docPickerMode = "EDIT"
        },
        HomeMainAction("View PDF", "Reader & search", Icons.Filled.PictureAsPdf, BrandError, "home_view_pdf") {
            if (pdfDocs.size == 1) onOpenReader(pdfDocs.first().id) else docPickerMode = "VIEW"
        },
        HomeMainAction("Merge PDF", "Combine documents", Icons.AutoMirrored.Filled.CallMerge, BrandDeepPurple, "home_merge_pdf") {
            onOpenTool(PdfToolId.MERGE)
        },
        HomeMainAction("Compress PDF", "Reduce file size", Icons.Filled.Compress, BrandSuccess, "home_compress_pdf") {
            onOpenTool(PdfToolId.COMPRESS)
        },
        HomeMainAction("Convert PDF", "Word, Excel, JPG", Icons.Filled.SwapHoriz, AmberGold, "home_convert_pdf") {
            onOpenTool(PdfToolId.PDF_TO_WORD)
        },
        HomeMainAction("Sign PDF", "Electronic signature", Icons.Filled.Draw, Color(0xFF9333EA), "home_sign_pdf") {
            if (pdfDocs.size == 1) onOpenEditor(pdfDocs.first().id, true) else docPickerMode = "SIGN"
        },
        HomeMainAction("OCR Scanner", "Offline EN & Hindi", Icons.Filled.TextSnippet, TealCyan, "home_ocr_scanner", onOpenOcr)
    )

    val examShortcuts = listOf(
        HomeMainAction(
            title = "Photo Resizer",
            subtitle = "Exact px & KB",
            icon = Icons.Filled.PhotoSizeSelectLarge,
            color = BrandPrimary,
            testTag = "home_photo_resizer",
            onClick = { onOpenExamImageTool(ExamImageToolType.PHOTO_RESIZER) }
        ),
        HomeMainAction(
            title = "Signature Resizer",
            subtitle = "Crisp ink & KB",
            icon = Icons.Filled.BorderColor,
            color = IndigoAccent,
            testTag = "home_signature_resizer",
            onClick = { onOpenExamImageTool(ExamImageToolType.SIGNATURE_RESIZER) }
        ),
        HomeMainAction(
            title = "Thumb Resizer",
            subtitle = "Left & right",
            icon = Icons.Filled.Fingerprint,
            color = TealCyan,
            testTag = "home_thumb_resizer",
            onClick = { onOpenExamImageTool(ExamImageToolType.THUMB_RESIZER) }
        ),
        HomeMainAction(
            title = "Passport Photo Maker",
            subtitle = "Size & print PDF",
            icon = Icons.Filled.Badge,
            color = BrandDeepPurple,
            testTag = "home_passport_photo_maker",
            onClick = { onOpenExamImageTool(ExamImageToolType.PASSPORT_PHOTO_MAKER) }
        )
    )

    val quickTools = listOf(
        QuickToolCardItem("Split PDF", Icons.AutoMirrored.Filled.CallSplit, BrandPrimary, "quick_split_pdf") {
            onOpenTool(PdfToolId.SPLIT)
        },
        QuickToolCardItem("Lock PDF", Icons.Filled.Lock, BrandError, "quick_lock_pdf") {
            onOpenTool(PdfToolId.ADD_PASSWORD)
        },
        QuickToolCardItem("Watermark", Icons.Filled.BrandingWatermark, TealCyan, "quick_watermark") {
            onOpenTool(PdfToolId.WATERMARK)
        },
        QuickToolCardItem("Image to PDF", Icons.Filled.Image, AmberGold, "quick_image_to_pdf") {
            onOpenTool(PdfToolId.IMAGES_TO_PDF)
        }
    )

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SfBrandMark(sizeDp = 38)
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = onOpenSearch,
                            modifier = Modifier.testTag("home_search_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Search,
                                contentDescription = "Search documents",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier.testTag("home_settings_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Settings,
                                contentDescription = "Settings",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline, thickness = 1.dp)
            }
        }
    ) { padding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            val isWideScreen = maxWidth >= 600.dp
            val workspaceColumns = if (isWideScreen) 4 else 2
            val isDarkSurface = MaterialTheme.colorScheme.background.red < 0.2f

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                statusBanner?.let { msg ->
                    item { SfStatusBanner(message = msg, isError = false, onDismiss = { statusBanner = null }) }
                }

                // 2. Document Studio Hero Banner (Large Rounded Lavender Banner + Right Scanner Illustration)
                item {
                    val heroContainerColor = if (isDarkSurface) Color(0xFF211A3A) else Color(0xFFE7EAFD)
                    val heroBorderColor = if (isDarkSurface) Color(0xFF3A2E66) else BrandSecondary.copy(alpha = 0.65f)
                    val heroGradient = if (isDarkSurface) {
                        Brush.horizontalGradient(listOf(Color(0xFF231B3E), Color(0xFF1C1633)))
                    } else {
                        Brush.horizontalGradient(listOf(Color(0xFFF1EDFE), Color(0xFFE7EAFD)))
                    }

                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = heroContainerColor,
                        border = BorderStroke(1.dp, heroBorderColor),
                        shadowElevation = 2.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("home_hero_banner")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(heroGradient)
                                .padding(horizontal = 18.dp, vertical = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "Your Complete Document Studio",
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Scan, edit, convert and resize everything in one place.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                // Attractive Document Scanner Illustration on the Right
                                Image(
                                    painter = painterResource(id = R.drawable.img_hero_scanner_art_1796913723311),
                                    contentDescription = "Document scanner illustration",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(if (isWideScreen) 132.dp else 96.dp)
                                        .clip(RoundedCornerShape(18.dp))
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Button(
                                    onClick = onOpenScanner,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = BrandPrimary,
                                        contentColor = PureWhite
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("hero_scan_cta")
                                ) {
                                    Text(
                                        text = "Scan Document",
                                        style = MaterialTheme.typography.labelLarge,
                                        maxLines = 1
                                    )
                                }
                                OutlinedButton(
                                    onClick = { importPdfLauncher.launch(arrayOf("application/pdf")) },
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = if (isDarkSurface) BrandDarkSurface else PureWhite,
                                        contentColor = if (isDarkSurface) BrandSecondary else BrandDeepPurple
                                    ),
                                    border = BorderStroke(
                                        1.dp,
                                        if (isDarkSurface) BrandSecondary.copy(alpha = 0.5f) else BrandSecondary
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("hero_import_pdf_cta")
                                ) {
                                    Text(
                                        text = "Open PDF",
                                        style = MaterialTheme.typography.labelLarge,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }

                // 3. Workspace (4-Column Responsive Grid on Larger Screens / 2-Column on Narrow Mobile)
                item {
                    SfSectionHeader(title = "Workspace")
                    Spacer(Modifier.height(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        workspaceActions.chunked(workspaceColumns).forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                rowItems.forEach { action ->
                                    SfToolActionTile(
                                        title = action.title,
                                        subtitle = action.subtitle,
                                        icon = action.icon,
                                        accentColor = action.color,
                                        testTagName = action.testTag,
                                        onClick = action.onClick,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                repeat(workspaceColumns - rowItems.size) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                // 4. Prominent Full-Width Lavender Section: Exam & Application Tools
                item {
                    val sectionSurfaceColor = if (isDarkSurface) Color(0xFF1D1732) else Color(0xFFF1EDFD)
                    val sectionBorderColor = if (isDarkSurface) Color(0xFF362A5C) else Color(0xFFDDD5FA)
                    val featuredCardGradient = if (isDarkSurface) {
                        Brush.horizontalGradient(listOf(Color(0xFF3B1E7A), Color(0xFF5B21B6)))
                    } else {
                        Brush.horizontalGradient(listOf(BrandDeepPurple, BrandPrimary))
                    }

                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = sectionSurfaceColor,
                        border = BorderStroke(1.dp, sectionBorderColor),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("home_exam_section")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Exam & Application Tools",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )

                            // Main Featured Card: Exam Response Sheet Analyzer
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                border = BorderStroke(1.dp, ExamLavender400.copy(alpha = 0.45f)),
                                shadowElevation = 3.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .testTag("home_exam_analyzer_card")
                                    .clickable(onClick = onOpenExamAnalyzer)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(featuredCardGradient)
                                        .padding(horizontal = 14.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(50.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(PureWhite.copy(alpha = 0.18f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.FactCheck,
                                            contentDescription = "Exam Response Sheet Analyzer",
                                            tint = PureWhite,
                                            modifier = Modifier.size(26.dp)
                                        )
                                    }
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = PureWhite.copy(alpha = 0.20f)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Shield,
                                                    contentDescription = null,
                                                    tint = ExamLavender200,
                                                    modifier = Modifier.size(11.dp)
                                                )
                                                Text(
                                                    text = "100% Offline",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = PureWhite,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }
                                        Text(
                                            text = "Exam Response Sheet Analyzer",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = PureWhite
                                        )
                                        Text(
                                            text = "Upload response sheets and generate estimated scorecards.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = ExamLavender200
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(PureWhite.copy(alpha = 0.16f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
                                            contentDescription = "Open Exam Response Sheet Analyzer",
                                            tint = PureWhite,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }

                            // Four Compact Tool Shortcuts Below Analyzer
                            val shortcutColumns = if (isWideScreen) 4 else 2
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                examShortcuts.chunked(shortcutColumns).forEach { rowItems ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        rowItems.forEach { shortcut ->
                                            CompactExamShortcutCard(
                                                action = shortcut,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                        repeat(shortcutColumns - rowItems.size) {
                                            Spacer(Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 5. Quick Tools (Horizontal 4-Column Card Layout)
                item {
                    SfSectionHeader(title = stringResource(R.string.section_quick_tools))
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        quickTools.forEach { tool ->
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(16.dp))
                                    .testTag(tool.testTag)
                                    .clickable(onClick = tool.onClick)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 6.dp, vertical = 12.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(RoundedCornerShape(11.dp))
                                            .background(tool.color.copy(alpha = 0.14f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = tool.icon,
                                            contentDescription = tool.title,
                                            tint = tool.color,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Text(
                                        text = tool.title,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        textAlign = TextAlign.Center,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                // 6. Recent Documents (Thumbnails, Filenames, Dates & See All)
                item {
                    SfSectionHeader(
                        title = stringResource(R.string.section_recent_documents),
                        actionLabel = "See All",
                        onActionClick = onOpenAllDocuments
                    )
                }
                if (recentDocs.isEmpty() && allDocs.isEmpty()) {
                    item {
                        SfEmptyDocumentsCard(
                            title = stringResource(R.string.empty_documents_title),
                            subtitle = stringResource(R.string.empty_documents_subtitle),
                            primaryActionLabel = "Scan Document",
                            onPrimaryAction = onOpenScanner,
                            secondaryActionLabel = "Import PDF",
                            onSecondaryAction = { importPdfLauncher.launch(arrayOf("application/pdf")) }
                        )
                    }
                } else {
                    val displayList = (recentDocs.ifEmpty { allDocs }).take(6)
                    items(displayList, key = { "rec_${it.id}" }) { doc ->
                        SfDocumentRowCard(
                            doc = doc,
                            onOpen = {
                                if (doc.name.endsWith(".pdf", true)) onOpenReader(doc.id) else onOpenAllDocuments()
                            },
                            onToggleFavorite = { scope.launch { container.repository.toggleFavorite(doc) } },
                            onMoreClick = { onOpenAllDocuments() }
                        )
                    }
                }

                // Preserved Favorite Documents Section (when user marks favorites)
                if (favoriteDocs.isNotEmpty()) {
                    item {
                        SfSectionHeader(
                            title = stringResource(R.string.section_favorite_documents),
                            actionLabel = "See All",
                            onActionClick = onOpenAllDocuments
                        )
                    }
                    items(favoriteDocs.take(3), key = { "fav_${it.id}" }) { doc ->
                        SfDocumentRowCard(
                            doc = doc,
                            onOpen = {
                                if (doc.name.endsWith(".pdf", true)) onOpenReader(doc.id) else onOpenAllDocuments()
                            },
                            onToggleFavorite = { scope.launch { container.repository.toggleFavorite(doc) } },
                            onMoreClick = { onOpenAllDocuments() }
                        )
                    }
                }

                item { Spacer(Modifier.height(14.dp)) }
            }
        }
    }

    // PDF Picker Dialog for View / Edit / Sign shortcuts when 0 or 2+ PDFs exist
    docPickerMode?.let { mode ->
        AlertDialog(
            onDismissRequest = { docPickerMode = null },
            title = {
                Text(
                    when (mode) {
                        "EDIT" -> "Select PDF to Edit"
                        "SIGN" -> "Select PDF to Sign"
                        else -> "Select PDF to View"
                    }
                )
            },
            text = {
                if (pdfDocs.isEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("No local PDFs found yet. Scan a paper document or import a PDF from your device.")
                        Button(
                            onClick = {
                                docPickerMode = null
                                importPdfLauncher.launch(arrayOf("application/pdf"))
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Import PDF from Device") }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        pdfDocs.take(8).forEach { doc ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        docPickerMode = null
                                        when (mode) {
                                            "EDIT" -> onOpenEditor(doc.id, false)
                                            "SIGN" -> onOpenEditor(doc.id, true)
                                            else -> onOpenReader(doc.id)
                                        }
                                    }
                            ) {
                                Text(
                                    "${doc.name} (${doc.pageCount} pg)",
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    docPickerMode = null
                    importPdfLauncher.launch(arrayOf("application/pdf"))
                }) { Text("Import Other PDF") }
            },
            dismissButton = {
                TextButton(onClick = { docPickerMode = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun CompactExamShortcutCard(
    action: HomeMainAction,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .testTag(action.testTag)
            .clickable(onClick = action.onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(action.color.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = action.icon,
                    contentDescription = action.title,
                    tint = action.color,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = action.title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = action.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
