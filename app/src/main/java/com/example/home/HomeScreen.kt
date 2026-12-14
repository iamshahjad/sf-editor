package com.example.home

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.CallMerge
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.BorderColor
import androidx.compose.material.icons.filled.BrandingWatermark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.DynamicForm
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.FolderSpecial
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PhotoSizeSelectLarge
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.QuestionAnswer
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Summarize
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.TextSnippet
import androidx.compose.material.icons.filled.TipsAndUpdates
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ai.DocumentIntelligenceTool
import com.example.core.SfEditorContainer
import com.example.core.preferences.LocalAppLangStrings
import com.example.core.ui.SfBrandMark
import com.example.core.ui.SfDocumentRowCard
import com.example.core.ui.SfEmptyDocumentsCard
import com.example.core.ui.SfSectionHeader
import com.example.core.ui.SfStatusBanner
import com.example.core.ui.SfToolActionTile
import com.example.core.ui.takePersistableReadPermissionSafe
import com.example.examtools.ExamImageToolType
import com.example.pdftools.PdfToolId
import com.example.ui.theme.AmberGold
import com.example.ui.theme.BrandDarkBorder
import com.example.ui.theme.BrandDarkPrimary
import com.example.ui.theme.BrandDarkPrimaryContainer
import com.example.ui.theme.BrandDarkSurface
import com.example.ui.theme.BrandDarkSurfaceVariant
import com.example.ui.theme.BrandDarkTextPrimary
import com.example.ui.theme.BrandDarkTextSecondary
import com.example.ui.theme.BrandDeepPurple
import com.example.ui.theme.BrandError
import com.example.ui.theme.BrandPrimary
import com.example.ui.theme.BrandSuccess
import com.example.ui.theme.HeroCardBorder
import com.example.ui.theme.HeroDarkPurpleText
import com.example.ui.theme.HeroLavenderBorder
import com.example.ui.theme.HeroLavenderEnd
import com.example.ui.theme.HeroLavenderMid
import com.example.ui.theme.HeroLavenderStart
import com.example.ui.theme.HeroRadialVioletGlow
import com.example.ui.theme.HeroScanBtnBg
import com.example.ui.theme.HeroScanBtnBorder
import com.example.ui.theme.IndigoAccent
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SecurityActionPurple
import com.example.ui.theme.SfWordmarkTextStyle
import com.example.ui.theme.SoftLavenderCardBg
import com.example.ui.theme.SoftLavenderCardBorder
import com.example.ui.theme.TealCyan
import com.example.ui.theme.sfHeadingColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class HomeQuickTool(
    val title: String,
    val subtitle: String,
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
    onOpenIdCardScanner: () -> Unit = onOpenScanner,
    onOpenQrScanner: () -> Unit = {},
    onOpenReader: (Long) -> Unit,
    onOpenEditor: (Long, Boolean) -> Unit,
    onOpenTool: (PdfToolId) -> Unit,
    onOpenAllTools: () -> Unit = {},
    onOpenOcr: () -> Unit,
    onOpenAi: () -> Unit,
    onOpenAiTool: (DocumentIntelligenceTool) -> Unit = { onOpenAi() },
    onOpenExamAnalyzer: () -> Unit,
    onOpenExamImageTool: (ExamImageToolType) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAllDocuments: () -> Unit,
    onOpenNotesScanner: () -> Unit = onOpenScanner,
    onOpenCertificateScanner: () -> Unit = onOpenScanner,
    onOpenHandwritingOcr: () -> Unit = onOpenOcr,
    onOpenTranslator: () -> Unit = {},
    onOpenExamFormAssistant: () -> Unit = {},
    onOpenOmrChecker: () -> Unit = {},
    onOpenQuestionPaperMaker: () -> Unit = {},
    onOpenStudyOrganizer: () -> Unit = {},
    onOpenComparePdf: () -> Unit = {},
    onOpenAccessibilityChecker: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val langStrings = LocalAppLangStrings.current
    val allDocs by container.repository.allDocuments.collectAsStateWithLifecycle(initialValue = emptyList())
    val recentDocs by container.repository.recentDocuments.collectAsStateWithLifecycle(initialValue = emptyList())
    val favoriteDocs by container.repository.favoriteDocuments.collectAsStateWithLifecycle(initialValue = emptyList())

    var pendingPdfAction by remember { mutableStateOf("VIEW") } // "VIEW", "EDIT", "SIGN"
    var statusBanner by remember { mutableStateOf<String?>(null) }

    val importPdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            context.takePersistableReadPermissionSafe(uri)
            val action = pendingPdfAction
            scope.launch {
                runCatching { container.repository.importFromSafUri(uri) }
                    .onSuccess { doc ->
                        statusBanner = "Loaded ${doc.name}"
                        when (action) {
                            "EDIT" -> onOpenEditor(doc.id, false)
                            "SIGN" -> onOpenEditor(doc.id, true)
                            else -> onOpenReader(doc.id)
                        }
                    }
                    .onFailure { statusBanner = it.localizedMessage ?: "Import failed" }
            }
        }
    }

    val pdfToolsList = listOf(
        HomeQuickTool("Edit PDF", "Text, ink & annotate", Icons.Filled.EditNote, IndigoAccent, "home_edit_pdf") {
            pendingPdfAction = "EDIT"
            importPdfLauncher.launch(arrayOf("application/pdf"))
        },
        HomeQuickTool("View PDF", "Fast smooth reader", Icons.Filled.PictureAsPdf, BrandError, "home_view_pdf") {
            pendingPdfAction = "VIEW"
            importPdfLauncher.launch(arrayOf("application/pdf"))
        },
        HomeQuickTool("Merge PDF", "Combine 2+ PDFs", Icons.AutoMirrored.Filled.CallMerge, BrandDeepPurple, "home_merge_pdf") {
            onOpenTool(PdfToolId.MERGE)
        },
        HomeQuickTool("Compress", "Reduce PDF size", Icons.Filled.Compress, BrandSuccess, "home_compress_pdf") {
            onOpenTool(PdfToolId.COMPRESS)
        },
        HomeQuickTool("Convert", "PDF ↔ Word/Img", Icons.Filled.SwapHoriz, AmberGold, "home_convert_pdf") {
            onOpenTool(PdfToolId.PDF_TO_WORD)
        },
        HomeQuickTool("Sign PDF", "Digital signatures", Icons.Filled.Draw, Color(0xFF9333EA), "home_sign_pdf") {
            pendingPdfAction = "SIGN"
            importPdfLauncher.launch(arrayOf("application/pdf"))
        },
        HomeQuickTool("Fill Form", "AcroForm fields", Icons.Filled.DynamicForm, BrandPrimary, "home_fill_form") {
            onOpenTool(PdfToolId.FORM_FILLER)
        },
        HomeQuickTool("Redact PDF", "Scrub sensitive text", Icons.Filled.VisibilityOff, BrandError, "home_redact_pdf") {
            onOpenTool(PdfToolId.REDACT_PDF)
        },
        HomeQuickTool("Compare", "Side-by-side diff", Icons.Filled.Compare, IndigoAccent, "quick_compare_pdf", onOpenComparePdf),
        HomeQuickTool("Booklet", "Printable 2-up PDF", Icons.Filled.MenuBook, TealCyan, "quick_booklet_pdf") {
            onOpenTool(PdfToolId.BOOKLET_PDF)
        },
        HomeQuickTool("Watermark", "Stamp text or logo", Icons.Filled.BrandingWatermark, BrandPrimary, "quick_watermark") {
            onOpenTool(PdfToolId.WATERMARK)
        },
        HomeQuickTool("PDF/UA Audit", "Accessibility check", Icons.Filled.AccessibilityNew, BrandSuccess, "quick_accessibility", onOpenAccessibilityChecker),
        HomeQuickTool("OCR Scan", "Offline EN & Hindi", Icons.Filled.TextSnippet, TealCyan, "home_ocr_scanner", onOpenOcr)
    )

    val aiToolsList = listOf(
        HomeQuickTool("Ask Your PDF", "Interactive Q&A chat", Icons.Filled.QuestionAnswer, IndigoAccent, "home_ai_ask_pdf") {
            onOpenAiTool(DocumentIntelligenceTool.ASK_PDF)
        },
        HomeQuickTool("Summarize PDF", "Short, medium or detailed", Icons.Filled.Summarize, BrandPrimary, "home_ai_summarize") {
            onOpenAiTool(DocumentIntelligenceTool.SUMMARIZE_PDF)
        },
        HomeQuickTool("Important Points", "Exam-ready takeaways", Icons.Filled.TipsAndUpdates, AmberGold, "home_ai_key_points") {
            onOpenAiTool(DocumentIntelligenceTool.IMPORTANT_POINTS)
        },
        HomeQuickTool("PDF to MCQ", "MCQs with explanations", Icons.Filled.Quiz, BrandDeepPurple, "home_ai_pdf_to_mcq") {
            onOpenAiTool(DocumentIntelligenceTool.PDF_TO_MCQ)
        },
        HomeQuickTool("PDF to Notes", "Structured study notes", Icons.Filled.EditNote, BrandSuccess, "home_ai_pdf_to_notes") {
            onOpenAiTool(DocumentIntelligenceTool.PDF_TO_NOTES)
        },
        HomeQuickTool("PDF Translation", "Context-aware EN ↔ HI", Icons.Filled.Translate, TealCyan, "home_ai_translate") {
            onOpenAiTool(DocumentIntelligenceTool.PDF_TRANSLATION)
        },
        HomeQuickTool("Extract Tables", "Detect tables & export CSV", Icons.Filled.TableChart, IndigoAccent, "home_ai_extract_tables") {
            onOpenAiTool(DocumentIntelligenceTool.EXTRACT_TABLES)
        },
        HomeQuickTool("Extract Images", "Save PDF images offline", Icons.Filled.Image, BrandSuccess, "home_ai_extract_images") {
            onOpenAiTool(DocumentIntelligenceTool.EXTRACT_IMAGES)
        },
        HomeQuickTool("AI Compare Docs", "Semantic diff of 2 docs", Icons.Filled.Compare, BrandPrimary, "home_ai_compare_docs") {
            onOpenAiTool(DocumentIntelligenceTool.AI_COMPARE_DOCS)
        },
        HomeQuickTool("Explain Text", "Simple English or Hindi", Icons.Filled.AutoAwesome, Color(0xFF9333EA), "home_ai_explain_text") {
            onOpenAiTool(DocumentIntelligenceTool.EXPLAIN_TEXT)
        }
    )

    val studentUtilitiesList = listOf(
        HomeQuickTool("Exam Form Assistant", "SSC, Railway, UPSC presets", Icons.Filled.School, BrandPrimary, "student_exam_form", onOpenExamFormAssistant),
        HomeQuickTool("OMR Checker", "Auto-grade bubble sheets", Icons.Filled.FactCheck, BrandDeepPurple, "student_omr_checker", onOpenOmrChecker),
        HomeQuickTool("Question Paper Maker", "Build printable exams", Icons.Filled.Assignment, IndigoAccent, "student_paper_maker", onOpenQuestionPaperMaker),
        HomeQuickTool("Study Organizer", "Subject & chapter vault", Icons.Filled.FolderSpecial, BrandSuccess, "student_study_organizer", onOpenStudyOrganizer),
        HomeQuickTool("Notes Scanner", "Clean whiteboard & pages", Icons.Filled.EditNote, TealCyan, "student_notes_scan", onOpenNotesScanner),
        HomeQuickTool("Certificate Scanner", "Crisp A4 marksheets", Icons.Filled.Badge, AmberGold, "student_cert_scan", onOpenCertificateScanner),
        HomeQuickTool("Handwriting OCR", "Notes to editable text", Icons.Filled.Draw, BrandPrimary, "student_handwriting_ocr", onOpenHandwritingOcr),
        HomeQuickTool("Offline Translator", "English ↔ Hindi docs", Icons.Filled.Translate, IndigoAccent, "student_translator", onOpenTranslator),
        HomeQuickTool("PDF to MCQ", "Practice quiz generator", Icons.Filled.Quiz, BrandDeepPurple, "student_pdf_to_mcq_unified") {
            onOpenAiTool(DocumentIntelligenceTool.PDF_TO_MCQ)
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
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            SfBrandMark(sizeDp = 34)
                            Text(
                                text = stringResource(R.string.app_name),
                                style = SfWordmarkTextStyle.copy(
                                    fontSize = 23.sp,
                                    lineHeight = 28.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = (-0.02).em
                                ),
                                color = sfHeadingColor()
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
                HorizontalDivider(color = MaterialTheme.colorScheme.outline, thickness = 0.8.dp)
            }
        }
    ) { padding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            val isWideScreen = maxWidth >= 600.dp
            val pdfGridCols = if (isWideScreen) 5 else 3
            val twoColCount = if (isWideScreen) 4 else 2
            val isDarkSurface = MaterialTheme.colorScheme.background.red < 0.2f

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                statusBanner?.let { msg ->
                    item { SfStatusBanner(message = msg, isError = false, onDismiss = { statusBanner = null }) }
                }

                // 1. Professional Header Smart Search Bar
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        shadowElevation = 1.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .testTag("home_smart_search_bar")
                            .clickable(onClick = onOpenSearch)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Search,
                                contentDescription = "Smart Search",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = langStrings.homeSearchHint,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f)
                            ) {
                                Text(
                                    text = "${allDocs.size} files",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }

                // 2. Document Scanner Hero Banner & Quick Actions
                item {
                    DocumentScannerHeroBanner(
                        isDarkSurface = isDarkSurface,
                        onScanPdf = onOpenScanner,
                        onScanIdCard = onOpenIdCardScanner,
                        onScanQr = onOpenQrScanner
                    )
                }

                // 3. PDF Tools Section
                item {
                    SfSectionHeader(
                        title = langStrings.sectionPdfTools,
                        actionLabel = "All Tools",
                        onActionClick = onOpenAllTools
                    )
                }
                val pdfRows = pdfToolsList.chunked(pdfGridCols)
                items(pdfRows.size, key = { "pdf_row_$it" }) { rowIdx ->
                    val rowItems = pdfRows[rowIdx]
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowItems.forEach { tool ->
                            HomeRichToolCard(
                                item = tool,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        repeat(pdfGridCols - rowItems.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }

                // 4. Exam & Application Tools Section
                item {
                    SfSectionHeader(title = langStrings.sectionExamTools)
                }
                item {
                    ExamResponseAnalyzerHeroCard(
                        isDarkSurface = isDarkSurface,
                        onClick = onOpenExamAnalyzer
                    )
                }
                item {
                    val examTools = listOf(
                        HomeQuickTool("Photo Resizer", "Exact KB & px", Icons.Filled.PhotoSizeSelectLarge, BrandPrimary, "home_photo_resizer") {
                            onOpenExamImageTool(ExamImageToolType.PHOTO_RESIZER)
                        },
                        HomeQuickTool("Signature Resizer", "Crisp ink crop", Icons.Filled.BorderColor, IndigoAccent, "home_signature_resizer") {
                            onOpenExamImageTool(ExamImageToolType.SIGNATURE_RESIZER)
                        },
                        HomeQuickTool("Thumb Resizer", "Exam impression", Icons.Filled.Fingerprint, TealCyan, "home_thumb_resizer") {
                            onOpenExamImageTool(ExamImageToolType.THUMB_RESIZER)
                        },
                        HomeQuickTool("Passport Photo", "4x6 printable sheet", Icons.Filled.Badge, BrandDeepPurple, "home_passport_photo_maker") {
                            onOpenExamImageTool(ExamImageToolType.PASSPORT_PHOTO_MAKER)
                        }
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        examTools.chunked(twoColCount).forEach { row ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                row.forEach { item ->
                                    SfToolActionTile(
                                        title = item.title,
                                        subtitle = item.subtitle,
                                        icon = item.icon,
                                        accentColor = item.color,
                                        testTagName = item.testTag,
                                        onClick = item.onClick,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                repeat(twoColCount - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }

                // 5. Document Intelligence (Optional AI Workspace — 10 Tools)
                item {
                    SfSectionHeader(
                        title = langStrings.sectionDocIntelligence,
                        actionLabel = "Open AI",
                        onActionClick = onOpenAi
                    )
                }
                item {
                    DocumentIntelligenceBannerCard(
                        isDarkSurface = isDarkSurface,
                        onOpenAi = onOpenAi
                    )
                }
                val aiRows = aiToolsList.chunked(pdfGridCols)
                items(aiRows.size, key = { "ai_row_$it" }) { rowIdx ->
                    val row = aiRows[rowIdx]
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        row.forEach { item ->
                            HomeRichToolCard(
                                item = item,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        repeat(pdfGridCols - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }

                // 6. Student Utilities Section
                item {
                    SfSectionHeader(title = langStrings.sectionStudentUtilities)
                }
                val studentRows = studentUtilitiesList.chunked(pdfGridCols)
                items(studentRows.size, key = { "student_row_$it" }) { rowIdx ->
                    val row = studentRows[rowIdx]
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        row.forEach { item ->
                            HomeRichToolCard(
                                item = item,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        repeat(pdfGridCols - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }

                // 7. Recent Documents
                item {
                    SfSectionHeader(
                        title = langStrings.sectionRecentDocs,
                        actionLabel = "View All",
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

                // 8. Favorite Documents (shown when user has favorites)
                if (favoriteDocs.isNotEmpty()) {
                    item {
                        SfSectionHeader(
                            title = langStrings.sectionFavoriteDocs,
                            actionLabel = "See All",
                            onActionClick = onOpenAllDocuments
                        )
                    }
                    items(favoriteDocs.take(4), key = { "fav_${it.id}" }) { doc ->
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

                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }
}

private data class HeroSlideContent(
    val title: String,
    val subtitle: String
)

@Composable
private fun DocumentScannerHeroBanner(
    isDarkSurface: Boolean,
    onScanPdf: () -> Unit,
    onScanIdCard: () -> Unit,
    onScanQr: () -> Unit
) {
    val slides = remember {
        listOf(
            HeroSlideContent(
                title = "Smart Document Studio",
                subtitle = "Scan paper docs, ID cards & QR codes into clean PDFs instantly."
            ),
            HeroSlideContent(
                title = "All-in-One PDF Toolkit",
                subtitle = "Merge, split, compress, sign & fill forms offline with zero limits."
            ),
            HeroSlideContent(
                title = "Exam & Student Ready",
                subtitle = "Resize photos, signatures & evaluate OMR sheets accurately."
            )
        )
    }

    var currentSlide by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(3_000L)
            currentSlide = (currentSlide + 1) % slides.size
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "lavender_studio_hero")

    // Softly pulsing dot in the status badge
    val dotPulseScale by infiniteTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dot_pulse_scale"
    )
    val dotPulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dot_pulse_alpha"
    )

    // Continuous laser scan sweep across the document illustration
    val scanLineProgress by infiniteTransition.animateFloat(
        initialValue = 0.08f,
        targetValue = 0.92f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scan_line_sweep"
    )

    // Staggered gentle floating offsets for the 4 badges
    val floatA by infiniteTransition.animateFloat(
        initialValue = -3.5f,
        targetValue = 3.5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "float_badge_a"
    )
    val floatB by infiniteTransition.animateFloat(
        initialValue = 3.5f,
        targetValue = -3.5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2300, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "float_badge_b"
    )

    val cardBorderColor = if (isDarkSurface) BrandDarkBorder else HeroCardBorder
    val pillBorderColor = if (isDarkSurface) BrandDarkBorder else HeroLavenderBorder
    val pillBgColor = if (isDarkSurface) BrandDarkSurface else PureWhite
    val primaryHeadingColor = if (isDarkSurface) BrandDarkTextPrimary else HeroDarkPurpleText
    val secondarySubtitleColor = if (isDarkSurface) BrandDarkTextSecondary else HeroDarkPurpleText.copy(alpha = 0.78f)
    val badgeTextColor = if (isDarkSurface) BrandDarkPrimary else HeroDarkPurpleText

    Card(
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.2.dp, cardBorderColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("home_scanner_hero_banner")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    val cornerPx = 22.dp.toPx()
                    if (isDarkSurface) {
                        // Dark mode radiant plum-violet studio backdrop
                        drawRect(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    BrandDarkSurface,
                                    BrandDarkSurfaceVariant,
                                    BrandDarkPrimaryContainer.copy(alpha = 0.75f)
                                ),
                                start = Offset.Zero,
                                end = Offset(size.width, size.height)
                            )
                        )
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    HeroRadialVioletGlow.copy(alpha = 0.24f),
                                    Color.Transparent
                                ),
                                center = Offset(size.width * 0.80f, size.height * 0.42f),
                                radius = size.width * 0.56f
                            ),
                            radius = size.width * 0.56f,
                            center = Offset(size.width * 0.80f, size.height * 0.42f)
                        )
                        drawRoundRect(
                            color = PureWhite.copy(alpha = 0.08f),
                            topLeft = Offset(1.dp.toPx(), 1.dp.toPx()),
                            size = Size(
                                (size.width - 2.dp.toPx()).coerceAtLeast(0f),
                                (size.height - 2.dp.toPx()).coerceAtLeast(0f)
                            ),
                            cornerRadius = CornerRadius(cornerPx, cornerPx),
                            style = Stroke(width = 1.dp.toPx())
                        )
                    } else {
                        // 1. Vibrant multi-stop lavender-orchid-periwinkle diagonal base gradient
                        drawRect(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    HeroLavenderStart,
                                    HeroLavenderMid,
                                    HeroLavenderEnd
                                ),
                                start = Offset.Zero,
                                end = Offset(size.width, size.height)
                            )
                        )
                        // 2. Warm luminous violet radial glow behind the right document illustration
                        val violetCenter = Offset(size.width * 0.80f, size.height * 0.42f)
                        val violetRadius = (size.width * 0.58f).coerceAtLeast(1f)
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    HeroRadialVioletGlow.copy(alpha = 0.44f),
                                    HeroLavenderEnd.copy(alpha = 0.18f),
                                    Color.Transparent
                                ),
                                center = violetCenter,
                                radius = violetRadius
                            ),
                            radius = violetRadius,
                            center = violetCenter
                        )
                        // 3. Soft pearl-white highlight glow near top-left
                        val pearlCenter = Offset(size.width * 0.14f, size.height * 0.08f)
                        val pearlRadius = (size.width * 0.56f).coerceAtLeast(1f)
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    PureWhite.copy(alpha = 0.80f),
                                    PureWhite.copy(alpha = 0.24f),
                                    Color.Transparent
                                ),
                                center = pearlCenter,
                                radius = pearlRadius
                            ),
                            radius = pearlRadius,
                            center = pearlCenter
                        )
                        // 4. Subtle diagonal top inner sheen
                        drawRect(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    PureWhite.copy(alpha = 0.36f),
                                    PureWhite.copy(alpha = 0.08f),
                                    Color.Transparent
                                ),
                                start = Offset(0f, 0f),
                                end = Offset(size.width * 0.42f, size.height * 0.46f)
                            )
                        )
                        // 5. Crisp subtle inner luminous rim sheen
                        val inset = 1.dp.toPx()
                        drawRoundRect(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    PureWhite.copy(alpha = 0.72f),
                                    PureWhite.copy(alpha = 0.18f),
                                    HeroRadialVioletGlow.copy(alpha = 0.22f)
                                ),
                                start = Offset.Zero,
                                end = Offset(size.width, size.height)
                            ),
                            topLeft = Offset(inset, inset),
                            size = Size(
                                (size.width - inset * 2f).coerceAtLeast(0f),
                                (size.height - inset * 2f).coerceAtLeast(0f)
                            ),
                            cornerRadius = CornerRadius(
                                (cornerPx - inset).coerceAtLeast(0f),
                                (cornerPx - inset).coerceAtLeast(0f)
                            ),
                            style = Stroke(width = 1.dp.toPx())
                        )
                    }
                }
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Top Status Row: Offline Pill (left) + 3-Dot Slide Indicator (right)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = pillBgColor,
                    border = BorderStroke(0.8.dp, pillBorderColor),
                    shadowElevation = 1.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier.size(10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .graphicsLayer {
                                        scaleX = dotPulseScale
                                        scaleY = dotPulseScale
                                        alpha = dotPulseAlpha * 0.35f
                                    }
                                    .clip(CircleShape)
                                    .background(SecurityActionPurple)
                            )
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .graphicsLayer { alpha = dotPulseAlpha }
                                    .clip(CircleShape)
                                    .background(SecurityActionPurple)
                            )
                        }
                        Text(
                            text = "100% Offline • On-Device",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = badgeTextColor,
                            maxLines = 1
                        )
                    }
                }

                // 3-Dot Slide Indicator synced with rotating slides
                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.testTag("hero_slide_dots")
                ) {
                    slides.indices.forEach { index ->
                        val isActive = index == currentSlide
                        val dotWidth by animateDpAsState(
                            targetValue = if (isActive) 18.dp else 6.dp,
                            animationSpec = tween(260),
                            label = "hero_dot_width_$index"
                        )
                        Box(
                            modifier = Modifier
                                .height(6.dp)
                                .width(dotWidth)
                                .clip(CircleShape)
                                .background(
                                    if (isActive) SecurityActionPurple
                                    else SecurityActionPurple.copy(alpha = 0.28f)
                                )
                                .clickable { currentSlide = index }
                        )
                    }
                }
            }

            // 2. Middle 2-Column Content (~60% rotating copy | ~40% animated document studio illustration)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Left Column (~60%): Smoothly cross-fading title & subtitle
                Crossfade(
                    targetState = currentSlide,
                    animationSpec = tween(durationMillis = 420),
                    label = "hero_slide_crossfade",
                    modifier = Modifier
                        .weight(0.58f)
                        .heightIn(min = 104.dp)
                ) { slideIdx ->
                    val slide = slides[slideIdx]
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = slide.title,
                            fontSize = 20.sp,
                            lineHeight = 24.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = primaryHeadingColor,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = slide.subtitle,
                            fontSize = 12.5.sp,
                            lineHeight = 17.5.sp,
                            color = secondarySubtitleColor,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Right Column (~40%): Tilted Document Illustration + Laser Sweep + 4 Floating Pill Badges
                Box(
                    modifier = Modifier
                        .weight(0.42f)
                        .height(126.dp),
                    contentAlignment = Alignment.Center
                ) {
                    // Tilted Purple-Outlined Document Illustration with Laser Sweep
                    Box(
                        modifier = Modifier
                            .size(width = 78.dp, height = 96.dp)
                            .graphicsLayer { rotationZ = -6f }
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isDarkSurface) BrandDarkSurface else PureWhite,
                            border = BorderStroke(1.6.dp, SecurityActionPurple),
                            shadowElevation = 4.dp,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 9.dp, vertical = 9.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    // Top PDF tag + mini bar
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(4.dp),
                                            color = SecurityActionPurple
                                        ) {
                                            Text(
                                                text = "PDF",
                                                color = PureWhite,
                                                fontSize = 7.5.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(4.dp)
                                                .clip(CircleShape)
                                                .background(SecurityActionPurple.copy(alpha = 0.25f))
                                        )
                                    }
                                    Spacer(Modifier.height(2.dp))
                                    // Horizontal document text lines
                                    val lineWidths = listOf(1f, 0.84f, 0.94f, 0.72f, 0.62f)
                                    lineWidths.forEach { frac ->
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(frac)
                                                .height(4.dp)
                                                .clip(CircleShape)
                                                .background(SecurityActionPurple.copy(alpha = 0.22f))
                                        )
                                    }
                                }

                                // Sweeping Glowing Purple Horizontal Scanning Laser Line
                                Canvas(
                                    modifier = Modifier
                                        .matchParentSize()
                                        .clip(RoundedCornerShape(12.dp))
                                ) {
                                    val yPos = size.height * scanLineProgress
                                    val trailHeight = 20.dp.toPx()
                                    drawRect(
                                        brush = Brush.verticalGradient(
                                            colors = listOf(
                                                Color.Transparent,
                                                SecurityActionPurple.copy(alpha = 0.26f)
                                            ),
                                            startY = (yPos - trailHeight).coerceAtLeast(0f),
                                            endY = yPos
                                        ),
                                        topLeft = Offset(0f, (yPos - trailHeight).coerceAtLeast(0f)),
                                        size = Size(size.width, trailHeight.coerceAtMost(yPos))
                                    )
                                    // Soft glow behind laser line
                                    drawLine(
                                        color = SecurityActionPurple.copy(alpha = 0.35f),
                                        start = Offset(4.dp.toPx(), yPos),
                                        end = Offset(size.width - 4.dp.toPx(), yPos),
                                        strokeWidth = 5.dp.toPx(),
                                        cap = StrokeCap.Round
                                    )
                                    // Sharp glowing laser beam
                                    drawLine(
                                        color = SecurityActionPurple,
                                        start = Offset(4.dp.toPx(), yPos),
                                        end = Offset(size.width - 4.dp.toPx(), yPos),
                                        strokeWidth = 2.dp.toPx(),
                                        cap = StrokeCap.Round
                                    )
                                }
                            }
                        }

                        // Corner Checkmark Badge
                        Surface(
                            shape = CircleShape,
                            color = SecurityActionPurple,
                            border = BorderStroke(1.5.dp, PureWhite),
                            shadowElevation = 2.dp,
                            modifier = Modifier
                                .size(22.dp)
                                .align(Alignment.BottomEnd)
                                .offset(x = 5.dp, y = 5.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = "Verified offline document",
                                    tint = PureWhite,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }
                    }

                    // 4 Compact Floating White/Lavender Pill Badges around the document
                    FloatingHeroPillBadge(
                        text = "SCAN",
                        isDarkSurface = isDarkSurface,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .offset(x = 0.dp, y = (2f + floatA).dp)
                    )
                    FloatingHeroPillBadge(
                        text = "EDIT",
                        isDarkSurface = isDarkSurface,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 0.dp, y = (6f + floatB).dp)
                    )
                    FloatingHeroPillBadge(
                        text = "OCR",
                        isDarkSurface = isDarkSurface,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .offset(x = 0.dp, y = (-4f + floatB).dp)
                    )
                    FloatingHeroPillBadge(
                        text = "SIGN",
                        isDarkSurface = isDarkSurface,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .offset(x = 0.dp, y = (-2f + floatA).dp)
                    )
                }
            }

            // 3. Bottom 2-Row Action Buttons (Zero Overlap, Clean Alignment)
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Row 1: Full-Width Pastel-Lavender Button ("Scan PDF")
                val scanBtnBg = if (isDarkSurface) BrandDarkPrimaryContainer else HeroScanBtnBg
                val scanBtnBorder = if (isDarkSurface) BrandDarkBorder else HeroScanBtnBorder
                val scanBtnFg = if (isDarkSurface) BrandDarkTextPrimary else HeroDarkPurpleText
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = scanBtnBg,
                    border = BorderStroke(1.dp, scanBtnBorder),
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .testTag("home_scan_doc")
                        .clickable(onClick = onScanPdf)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DocumentScanner,
                            contentDescription = "Scan PDF",
                            tint = scanBtnFg,
                            modifier = Modifier.size(19.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Scan PDF",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = scanBtnFg,
                            maxLines = 1
                        )
                    }
                }

                // Row 2: 2 Equal Columns (50%-50% Width with 10dp gap) — "ID Card" | "QR Scan"
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HeroSecondaryWhiteButton(
                        label = "ID Card",
                        icon = Icons.Filled.Badge,
                        isDarkSurface = isDarkSurface,
                        testTag = "home_id_card_scan",
                        onClick = onScanIdCard,
                        modifier = Modifier.weight(1f)
                    )
                    HeroSecondaryWhiteButton(
                        label = "QR Scan",
                        icon = Icons.Filled.QrCodeScanner,
                        isDarkSurface = isDarkSurface,
                        testTag = "home_qr_scan",
                        onClick = onScanQr,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun FloatingHeroPillBadge(
    text: String,
    isDarkSurface: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (isDarkSurface) BrandDarkSurface else PureWhite,
        border = BorderStroke(0.9.dp, if (isDarkSurface) BrandDarkBorder else HeroLavenderBorder),
        shadowElevation = 2.dp,
        modifier = modifier
    ) {
        Text(
            text = text,
            fontSize = 8.5.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.4.sp,
            color = if (isDarkSurface) BrandDarkPrimary else HeroDarkPurpleText,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.5.dp)
        )
    }
}

@Composable
private fun HeroSecondaryWhiteButton(
    label: String,
    icon: ImageVector,
    isDarkSurface: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor = if (isDarkSurface) BrandDarkSurface else PureWhite
    val borderColor = if (isDarkSurface) BrandDarkBorder else HeroLavenderBorder
    val fgColor = if (isDarkSurface) BrandDarkPrimary else HeroDarkPurpleText
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = 1.dp,
        modifier = modifier
            .heightIn(min = 48.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = fgColor,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(7.dp))
            Text(
                text = label,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = fgColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun HomeRichToolCard(
    item: HomeQuickTool,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .testTag(item.testTag)
            .clickable(onClick = item.onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(item.color.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = item.icon,
                    contentDescription = item.title,
                    tint = item.color,
                    modifier = Modifier.size(22.dp)
                )
            }
            Text(
                text = item.title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = item.subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ExamResponseAnalyzerHeroCard(
    isDarkSurface: Boolean,
    onClick: () -> Unit
) {
    val bg = if (isDarkSurface) MaterialTheme.colorScheme.surfaceVariant else SoftLavenderCardBg
    val border = if (isDarkSurface) MaterialTheme.colorScheme.outline else SoftLavenderCardBorder
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = bg),
        border = BorderStroke(1.dp, border),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .testTag("home_exam_analyzer_card")
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(BrandDeepPurple),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.FactCheck,
                    contentDescription = "Exam Response Sheet Analyzer",
                    tint = PureWhite,
                    modifier = Modifier.size(26.dp)
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = "Exam Response Sheet Analyzer",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = sfHeadingColor()
                )
                Text(
                    text = "Evaluate BSEB, SSC, RRB, NTA, TCS iON & BPSC PDFs, HTML or photos offline with instant scorecard export.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = "Open Exam Response Sheet Analyzer",
                tint = BrandDeepPurple,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun DocumentIntelligenceBannerCard(
    isDarkSurface: Boolean,
    onOpenAi: () -> Unit
) {
    val bg = if (isDarkSurface) Color(0xFF231942) else SoftLavenderCardBg
    val border = if (isDarkSurface) MaterialTheme.colorScheme.outline else SoftLavenderCardBorder
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = bg),
        border = BorderStroke(1.dp, border),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .testTag("home_doc_intelligence_banner")
            .clickable(onClick = onOpenAi)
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
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(IndigoAccent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.AutoAwesome,
                    contentDescription = "Document Intelligence AI",
                    tint = IndigoAccent,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Optional AI Document Workspace",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = sfHeadingColor()
                )
                Text(
                    text = "Core PDF tools stay 100% offline. Use AI below only when you want chat, summaries, MCQs, or study notes.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = "Open AI Workspace",
                tint = IndigoAccent,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
