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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.BorderColor
import androidx.compose.material.icons.filled.BrandingWatermark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.ContentCut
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
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WifiOff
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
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
import com.example.ui.theme.HeroNavyTitle
import com.example.ui.theme.HeroOrbitLilac
import com.example.ui.theme.HeroRadialVioletGlow
import com.example.ui.theme.HeroScanBtnBg
import com.example.ui.theme.HeroScanBtnBorder
import com.example.ui.theme.HeroSlateSubtitle
import com.example.ui.theme.HeroToolkitBgEnd
import com.example.ui.theme.HeroToolkitBgStart
import com.example.ui.theme.HeroToolkitBorder
import com.example.ui.theme.HeroVioletEnd
import com.example.ui.theme.HeroVioletStart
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
    val line1: String,
    val line2: String,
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
                line1 = "All-in-One",
                line2 = "PDF Toolkit",
                subtitle = "Merge, split, compress, sign & fill forms offline with zero limits."
            ),
            HeroSlideContent(
                line1 = "Smart Document",
                line2 = "Studio",
                subtitle = "Scan paper docs, ID cards & QR codes into clean PDFs instantly."
            ),
            HeroSlideContent(
                line1 = "Exam & Student",
                line2 = "Ready",
                subtitle = "Resize photos, signatures & evaluate OMR sheets accurately."
            )
        )
    }

    var currentSlide by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(5_000L)
            currentSlide = (currentSlide + 1) % slides.size
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "all_in_one_toolkit_hero")

    // Softly pulsing purple dot in the status badge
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
        initialValue = 0.6f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dot_pulse_alpha"
    )

    // Subtle 3D float animations for the document and 5 mini tool chips
    val floatA by infiniteTransition.animateFloat(
        initialValue = -2.5f,
        targetValue = 2.5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "float_chip_a"
    )
    val floatB by infiniteTransition.animateFloat(
        initialValue = 2.5f,
        targetValue = -2.5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "float_chip_b"
    )

    val cardBorderColor = if (isDarkSurface) BrandDarkBorder else HeroToolkitBorder
    val pillBorderColor = if (isDarkSurface) BrandDarkBorder else HeroToolkitBorder
    val pillBgColor = if (isDarkSurface) BrandDarkSurface else PureWhite
    val line1Color = if (isDarkSurface) BrandDarkTextPrimary else HeroNavyTitle
    val subtitleColor = if (isDarkSurface) BrandDarkTextSecondary else HeroSlateSubtitle
    val badgeTextColor = if (isDarkSurface) BrandDarkPrimary else HeroDarkPurpleText
    val dividerColor = if (isDarkSurface) BrandDarkBorder else HeroToolkitBorder
    val accentPurple = if (isDarkSurface) BrandDarkPrimary else HeroVioletStart

    Card(
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, cardBorderColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("home_scanner_hero_banner")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    val cornerPx = 24.dp.toPx()
                    if (isDarkSurface) {
                        // Dark mode glassmorphic lavender-charcoal surface with soft wave accents
                        drawRect(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    BrandDarkSurface,
                                    BrandDarkSurfaceVariant,
                                    BrandDarkPrimaryContainer.copy(alpha = 0.65f)
                                ),
                                start = Offset.Zero,
                                end = Offset(size.width, size.height)
                            )
                        )
                        val wavePath = Path().apply {
                            moveTo(0f, size.height * 0.78f)
                            quadraticTo(
                                size.width * 0.35f, size.height * 0.62f,
                                size.width * 0.72f, size.height * 0.74f
                            )
                            quadraticTo(
                                size.width * 0.88f, size.height * 0.80f,
                                size.width, size.height * 0.66f
                            )
                            lineTo(size.width, size.height)
                            lineTo(0f, size.height)
                            close()
                        }
                        drawPath(
                            path = wavePath,
                            brush = Brush.horizontalGradient(
                                colors = listOf(
                                    HeroVioletStart.copy(alpha = 0.06f),
                                    HeroOrbitLilac.copy(alpha = 0.14f)
                                )
                            )
                        )
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    HeroOrbitLilac.copy(alpha = 0.22f),
                                    Color.Transparent
                                ),
                                center = Offset(size.width * 0.78f, size.height * 0.42f),
                                radius = (size.width * 0.45f).coerceAtLeast(1f)
                            ),
                            radius = (size.width * 0.45f).coerceAtLeast(1f),
                            center = Offset(size.width * 0.78f, size.height * 0.42f)
                        )
                    } else {
                        // 1. Soft lavender-to-white glassmorphic gradient (#F4EBFF -> #FAF6FF)
                        drawRect(
                            brush = Brush.linearGradient(
                                colors = listOf(HeroToolkitBgStart, HeroToolkitBgEnd),
                                start = Offset(0f, 0f),
                                end = Offset(size.width, size.height)
                            )
                        )
                        // 2. Soft background wave accent 1 (sweeping across right/bottom)
                        val backWave = Path().apply {
                            moveTo(0f, size.height * 0.70f)
                            quadraticTo(
                                size.width * 0.30f, size.height * 0.56f,
                                size.width * 0.64f, size.height * 0.68f
                            )
                            quadraticTo(
                                size.width * 0.86f, size.height * 0.75f,
                                size.width, size.height * 0.56f
                            )
                            lineTo(size.width, size.height)
                            lineTo(0f, size.height)
                            close()
                        }
                        drawPath(
                            path = backWave,
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    HeroToolkitBorder.copy(alpha = 0.42f),
                                    HeroLavenderMid.copy(alpha = 0.28f),
                                    PureWhite.copy(alpha = 0.35f)
                                ),
                                start = Offset(0f, size.height * 0.55f),
                                end = Offset(size.width, size.height)
                            )
                        )
                        // 3. Soft background wave accent 2 (upper-right glass ribbon)
                        val topWave = Path().apply {
                            moveTo(size.width * 0.42f, 0f)
                            quadraticTo(
                                size.width * 0.68f, size.height * 0.16f,
                                size.width, size.height * 0.08f
                            )
                            lineTo(size.width, 0f)
                            close()
                        }
                        drawPath(
                            path = topWave,
                            brush = Brush.horizontalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    HeroToolkitBorder.copy(alpha = 0.55f)
                                )
                            )
                        )
                        // 4. Luminous violet ambient glow behind the 3D graphic on the right
                        val glowCenter = Offset(size.width * 0.77f, size.height * 0.40f)
                        val glowRadius = (size.width * 0.46f).coerceAtLeast(1f)
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    HeroOrbitLilac.copy(alpha = 0.34f),
                                    HeroToolkitBorder.copy(alpha = 0.18f),
                                    Color.Transparent
                                ),
                                center = glowCenter,
                                radius = glowRadius
                            ),
                            radius = glowRadius,
                            center = glowCenter
                        )
                        // 5. Soft pearl highlight top-left + subtle inner glass sheen rim
                        val pearlCenter = Offset(size.width * 0.12f, size.height * 0.10f)
                        val pearlRadius = (size.width * 0.48f).coerceAtLeast(1f)
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    PureWhite.copy(alpha = 0.78f),
                                    Color.Transparent
                                ),
                                center = pearlCenter,
                                radius = pearlRadius
                            ),
                            radius = pearlRadius,
                            center = pearlCenter
                        )
                        val inset = 1.dp.toPx()
                        drawRoundRect(
                            color = PureWhite.copy(alpha = 0.70f),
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
                .padding(horizontal = 14.dp, vertical = 13.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 1. Top Row: Compact White Pill Badge (left) + 3-Dot Carousel Indicator (right)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = pillBgColor,
                    border = BorderStroke(0.8.dp, pillBorderColor),
                    shadowElevation = 2.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier.size(9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .graphicsLayer {
                                        scaleX = dotPulseScale
                                        scaleY = dotPulseScale
                                        alpha = dotPulseAlpha * 0.32f
                                    }
                                    .clip(CircleShape)
                                    .background(HeroVioletStart)
                            )
                            Box(
                                modifier = Modifier
                                    .size(5.5.dp)
                                    .graphicsLayer { alpha = dotPulseAlpha }
                                    .clip(CircleShape)
                                    .background(HeroVioletStart)
                            )
                        }
                        Text(
                            text = "100% Offline • On-Device",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = badgeTextColor,
                            maxLines = 1
                        )
                        Icon(
                            imageVector = Icons.Filled.VerifiedUser,
                            contentDescription = "On-device security verified",
                            tint = accentPurple,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }

                // Existing 3-Dot/Pill Carousel Indicator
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
                                    if (isActive) HeroVioletStart
                                    else HeroVioletStart.copy(alpha = 0.25f)
                                )
                                .clickable { currentSlide = index }
                        )
                    }
                }
            }

            // 2. Middle Section: Two-Column Layout (Left Content + Right 3D Graphic)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Left Column: Headline + Curved Swoop + Subtitle + Feature Badges Row
                Column(
                    modifier = Modifier.weight(0.54f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Crossfade(
                        targetState = currentSlide,
                        animationSpec = tween(durationMillis = 360),
                        label = "hero_toolkit_slide_crossfade"
                    ) { slideIdx ->
                        val slide = slides[slideIdx]
                        Column(
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = slide.line1,
                                fontSize = 22.sp,
                                lineHeight = 24.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = line1Color,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = slide.line2,
                                style = TextStyle(
                                    brush = Brush.horizontalGradient(
                                        colors = if (isDarkSurface) {
                                            listOf(BrandDarkPrimary, HeroOrbitLilac)
                                        } else {
                                            listOf(HeroVioletStart, HeroVioletEnd)
                                        }
                                    ),
                                    fontSize = 24.sp,
                                    lineHeight = 26.sp,
                                    fontWeight = FontWeight.Black
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            // Graceful curved purple wave underline swoop directly underneath Line 2
                            Canvas(
                                modifier = Modifier
                                    .fillMaxWidth(0.84f)
                                    .height(7.dp)
                            ) {
                                val w = size.width
                                val h = size.height
                                val swoopPath = Path().apply {
                                    moveTo(2f, h * 0.72f)
                                    quadraticTo(w * 0.44f, -h * 0.18f, w - 2f, h * 0.52f)
                                }
                                // Soft glow stroke behind swoop
                                drawPath(
                                    path = swoopPath,
                                    brush = Brush.horizontalGradient(
                                        colors = listOf(
                                            HeroVioletStart.copy(alpha = 0.28f),
                                            HeroOrbitLilac.copy(alpha = 0.16f)
                                        )
                                    ),
                                    style = Stroke(width = 4.5.dp.toPx(), cap = StrokeCap.Round)
                                )
                                // Crisp curved violet swoop
                                drawPath(
                                    path = swoopPath,
                                    brush = Brush.horizontalGradient(
                                        colors = listOf(HeroVioletStart, HeroVioletEnd, HeroOrbitLilac)
                                    ),
                                    style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
                                )
                            }
                            Spacer(Modifier.height(1.dp))
                            Text(
                                text = slide.subtitle,
                                fontSize = 11.5.sp,
                                lineHeight = 15.5.sp,
                                color = subtitleColor,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Compact Feature Badges Row: Fast | Secure | Offline
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        HeroFeatureMicroBadge(
                            icon = Icons.Filled.Bolt,
                            label = "Fast",
                            iconTint = accentPurple,
                            textColor = subtitleColor
                        )
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(10.dp)
                                .background(dividerColor)
                        )
                        HeroFeatureMicroBadge(
                            icon = Icons.Filled.VerifiedUser,
                            label = "Secure",
                            iconTint = accentPurple,
                            textColor = subtitleColor
                        )
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(10.dp)
                                .background(dividerColor)
                        )
                        HeroFeatureMicroBadge(
                            icon = Icons.Filled.WifiOff,
                            label = "Offline",
                            iconTint = accentPurple,
                            textColor = subtitleColor
                        )
                    }
                }

                // Right Column: 3D Translucent Lavender/White Document + Glowing Orbital Torus Ring + 5 Floating Mini Chips
                Box(
                    modifier = Modifier
                        .weight(0.46f)
                        .height(132.dp),
                    contentAlignment = Alignment.Center
                ) {
                    // Layer 1 (Back): Rear arc of the glowing purple 3D orbital torus ring
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val ringW = size.width * 0.86f
                        val ringH = size.height * 0.34f
                        val topLeft = Offset((size.width - ringW) / 2f, (size.height - ringH) / 2f + 4.dp.toPx())
                        rotate(degrees = -18f, pivot = center) {
                            // Outer glow
                            drawArc(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(
                                        HeroOrbitLilac.copy(alpha = 0.25f),
                                        HeroVioletStart.copy(alpha = 0.32f),
                                        HeroVioletEnd.copy(alpha = 0.22f)
                                    )
                                ),
                                startAngle = 180f,
                                sweepAngle = 180f,
                                useCenter = false,
                                topLeft = topLeft,
                                size = Size(ringW, ringH),
                                style = Stroke(width = 11.dp.toPx(), cap = StrokeCap.Round)
                            )
                            // Rear torus body
                            drawArc(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(
                                        HeroOrbitLilac.copy(alpha = 0.65f),
                                        HeroVioletStart.copy(alpha = 0.72f),
                                        HeroOrbitLilac.copy(alpha = 0.55f)
                                    )
                                ),
                                startAngle = 180f,
                                sweepAngle = 180f,
                                useCenter = false,
                                topLeft = topLeft,
                                size = Size(ringW, ringH),
                                style = Stroke(width = 4.5.dp.toPx(), cap = StrokeCap.Round)
                            )
                        }
                    }

                    // Layer 2 (Middle): Tilted 3D Translucent Lavender/White Glass Document
                    Box(
                        modifier = Modifier
                            .size(width = 66.dp, height = 82.dp)
                            .graphicsLayer {
                                rotationZ = -7f
                                translationY = floatA * 0.6f
                            }
                    ) {
                        // 3D depth back sheet
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .offset(x = 4.dp, y = 4.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (isDarkSurface) BrandDarkPrimaryContainer.copy(alpha = 0.55f)
                                    else HeroToolkitBorder.copy(alpha = 0.80f)
                                )
                        )
                        // Main translucent glassmorphic lavender/white page
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.Transparent,
                            border = BorderStroke(
                                width = 1.4.dp,
                                brush = Brush.linearGradient(
                                    colors = if (isDarkSurface) {
                                        listOf(HeroOrbitLilac.copy(alpha = 0.75f), HeroVioletStart)
                                    } else {
                                        listOf(PureWhite, HeroOrbitLilac.copy(alpha = 0.85f), HeroVioletStart.copy(alpha = 0.75f))
                                    }
                                )
                            ),
                            shadowElevation = 5.dp,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.linearGradient(
                                            colors = if (isDarkSurface) {
                                                listOf(
                                                    BrandDarkSurface.copy(alpha = 0.94f),
                                                    BrandDarkSurfaceVariant.copy(alpha = 0.86f)
                                                )
                                            } else {
                                                listOf(
                                                    PureWhite.copy(alpha = 0.96f),
                                                    HeroToolkitBgStart.copy(alpha = 0.88f)
                                                )
                                            }
                                        )
                                    )
                                    .padding(horizontal = 8.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.5.dp)
                            ) {
                                // Vibrant Purple PDF label pill + header bar
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(
                                                Brush.horizontalGradient(listOf(HeroVioletStart, HeroVioletEnd))
                                            )
                                            .padding(horizontal = 4.5.dp, vertical = 1.5.dp)
                                    ) {
                                        Text(
                                            text = "PDF",
                                            color = PureWhite,
                                            fontSize = 7.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(3.5.dp)
                                            .clip(CircleShape)
                                            .background(HeroVioletStart.copy(alpha = 0.24f))
                                    )
                                }
                                Spacer(Modifier.height(1.dp))
                                // Faint translucent lavender document lines
                                val docLines = listOf(1f, 0.82f, 0.92f, 0.70f, 0.56f)
                                docLines.forEach { frac ->
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(frac)
                                            .height(3.5.dp)
                                            .clip(CircleShape)
                                            .background(HeroVioletStart.copy(alpha = 0.19f))
                                    )
                                }
                            }
                        }
                    }

                    // Layer 3 (Front): Foreground glowing arc of the 3D orbital torus ring wrapping over the document
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val ringW = size.width * 0.86f
                        val ringH = size.height * 0.34f
                        val topLeft = Offset((size.width - ringW) / 2f, (size.height - ringH) / 2f + 4.dp.toPx())
                        rotate(degrees = -18f, pivot = center) {
                            // Soft glowing violet halo
                            drawArc(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(
                                        HeroVioletStart.copy(alpha = 0.26f),
                                        HeroOrbitLilac.copy(alpha = 0.42f),
                                        HeroVioletEnd.copy(alpha = 0.30f)
                                    )
                                ),
                                startAngle = 0f,
                                sweepAngle = 180f,
                                useCenter = false,
                                topLeft = topLeft,
                                size = Size(ringW, ringH),
                                style = Stroke(width = 12.dp.toPx(), cap = StrokeCap.Round)
                            )
                            // Glossy 3D torus foreground rim
                            drawArc(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(HeroVioletStart, HeroOrbitLilac, HeroVioletEnd)
                                ),
                                startAngle = 0f,
                                sweepAngle = 180f,
                                useCenter = false,
                                topLeft = topLeft,
                                size = Size(ringW, ringH),
                                style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round)
                            )
                            // Thin white specular sheen along torus crest
                            drawArc(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        PureWhite.copy(alpha = 0.85f),
                                        Color.Transparent
                                    )
                                ),
                                startAngle = 24f,
                                sweepAngle = 132f,
                                useCenter = false,
                                topLeft = Offset(topLeft.x, topLeft.y - 1.dp.toPx()),
                                size = Size(ringW, ringH),
                                style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round)
                            )
                        }
                    }

                    // Layer 4 (Top): 5 Floating Mini Rounded White Chips/Tiles with Icons & Labels
                    FloatingHeroChipTile(
                        icon = Icons.AutoMirrored.Filled.CallMerge,
                        label = "Merge",
                        isDarkSurface = isDarkSurface,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .offset(x = (-2).dp, y = (1f + floatA).dp)
                    )
                    FloatingHeroChipTile(
                        icon = Icons.Filled.ContentCut,
                        label = "Split",
                        isDarkSurface = isDarkSurface,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 2.dp, y = (2f + floatB).dp)
                    )
                    FloatingHeroChipTile(
                        icon = Icons.Filled.Compress,
                        label = "Compress",
                        isDarkSurface = isDarkSurface,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .offset(x = 3.dp, y = (10f + floatA * 0.8f).dp)
                    )
                    FloatingHeroChipTile(
                        icon = Icons.Filled.Draw,
                        label = "Sign",
                        isDarkSurface = isDarkSurface,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .offset(x = (-2).dp, y = (-2f + floatB).dp)
                    )
                    FloatingHeroChipTile(
                        icon = Icons.Filled.DynamicForm,
                        label = "Fill Form",
                        isDarkSurface = isDarkSurface,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .offset(x = 2.dp, y = (-1f + floatA).dp)
                    )
                }
            }

            // 3. Bottom Action Buttons (Exact Existing Click Handlers & TestTags Preserved)
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Row 1: Full-Width Glossy Violet-Purple Gradient Pill Button ("Scan PDF" + right chevron)
                Surface(
                    onClick = onScanPdf,
                    shape = RoundedCornerShape(999.dp),
                    color = Color.Transparent,
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("home_scan_doc")
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(HeroVioletStart, HeroVioletEnd)
                                )
                            )
                            .drawBehind {
                                // Subtle glossy top sheen on primary CTA pill
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        colors = listOf(
                                            PureWhite.copy(alpha = 0.22f),
                                            Color.Transparent
                                        ),
                                        startY = 0f,
                                        endY = size.height * 0.55f
                                    )
                                )
                            }
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Row(
                            modifier = Modifier.align(Alignment.Center),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DocumentScanner,
                                contentDescription = "Scan PDF",
                                tint = PureWhite,
                                modifier = Modifier.size(19.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Scan PDF",
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = PureWhite,
                                maxLines = 1
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = PureWhite.copy(alpha = 0.92f),
                            modifier = Modifier
                                .size(20.dp)
                                .align(Alignment.CenterEnd)
                        )
                    }
                }

                // Row 2: 2 Equal-Width Secondary White Pill Buttons ("ID Card" | "QR Scan")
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
private fun HeroFeatureMicroBadge(
    icon: ImageVector,
    label: String,
    iconTint: Color,
    textColor: Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.5.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(11.dp)
        )
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = textColor,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun FloatingHeroChipTile(
    icon: ImageVector,
    label: String,
    isDarkSurface: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(9.dp),
        color = if (isDarkSurface) BrandDarkSurface.copy(alpha = 0.96f) else PureWhite.copy(alpha = 0.96f),
        border = BorderStroke(0.8.dp, if (isDarkSurface) BrandDarkBorder else HeroToolkitBorder),
        shadowElevation = 2.5.dp,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 5.5.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isDarkSurface) BrandDarkPrimary else HeroVioletStart,
                modifier = Modifier.size(10.dp)
            )
            Text(
                text = label,
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                color = if (isDarkSurface) BrandDarkTextPrimary else HeroNavyTitle,
                maxLines = 1,
                softWrap = false
            )
        }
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
    val borderColor = if (isDarkSurface) BrandDarkBorder else HeroToolkitBorder
    val iconColor = if (isDarkSurface) BrandDarkPrimary else HeroVioletStart
    val textColor = if (isDarkSurface) BrandDarkTextPrimary else HeroNavyTitle
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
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
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = iconColor,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(7.dp))
            Text(
                text = label,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = textColor,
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
