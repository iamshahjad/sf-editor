package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.content.IntentCompat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ai.AiAssistantScreen
import com.example.ai.DocumentIntelligenceTool
import com.example.core.SfEditorContainer
import com.example.core.appcheck.configureAppCheck
import com.example.core.preferences.AppSettingsState
import com.example.core.preferences.LocalAppLangStrings
import com.example.core.preferences.appLangStringsFor
import com.example.core.ui.SfBrandMark
import com.example.examanalyzer.ExamAnalyzerScreen
import com.example.examtools.ExamImageStudioScreen
import com.example.examtools.ExamImageToolType
import com.example.filemanager.FileManagerScreen
import com.example.home.HomeScreen
import com.example.ocr.OcrLanguage
import com.example.ocr.OcrScreen
import com.example.pdfeditor.EditorTool
import com.example.pdfeditor.PdfEditorScreen
import com.example.pdfreader.PdfReaderScreen
import com.example.pdftools.PdfAccessibilityScreen
import com.example.pdftools.PdfCompareScreen
import com.example.pdftools.PdfFormFillerScreen
import com.example.pdftools.PdfPageCropScreen
import com.example.pdftools.PdfRedactionScreen
import com.example.pdftools.PdfSecurityMetadataScreen
import com.example.pdftools.PdfToolId
import com.example.pdftools.PdfToolsScreen
import com.example.pdftools.SecurityMetadataTool
import com.example.pdftools.WatermarkStudioScreen
import com.example.scanner.QrBarcodeScannerScreen
import com.example.scanner.ScanMode
import com.example.scanner.ScannerScreen
import com.example.security.FullScreenAppLockOverlay
import com.example.settings.PrivacyPolicyTermsScreen
import com.example.settings.SettingsScreen
import com.example.student.OmrSheetCheckerScreen
import com.example.student.QuestionPaperGeneratorScreen
import com.example.student.SmartExamFormAssistantScreen
import com.example.student.StudyPdfOrganizerScreen
import com.example.translator.DocumentTranslatorScreen
import com.example.translator.TranslatorTextHandoff
import androidx.lifecycle.lifecycleScope
import com.example.ui.theme.SfEditorTheme
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

object SfRoutes {
    const val HOME = "home"
    const val TOOLS = "tools"
    const val TOOLS_WITH_ARG = "tools?tool={tool}"
    const val DOCUMENTS = "documents"
    const val DOCUMENTS_SEARCH = "documents?search={search}"
    const val SETTINGS = "settings"
    const val SCANNER = "scanner?mode={mode}"
    const val QR_SCANNER = "qr_scanner"
    const val READER = "reader/{docId}"
    const val EDITOR = "editor/{docId}?sign={sign}"
    const val OCR = "ocr?lang={lang}"
    const val AI = "ai?docId={docId}&tool={tool}"
    const val EXAM_ANALYZER = "exam_analyzer"
    const val EXAM_IMAGE_TOOL = "exam_image_tool/{tool}"
    const val WATERMARK_STUDIO = "watermark_studio/{docId}"
    const val SECURITY_WORKSPACE = "security_workspace/{tool}/{docId}"
    const val FORM_FILLER = "form_filler/{docId}"
    const val REDACT_PDF = "redact_pdf/{docId}"
    const val CROP_PDF = "crop_pdf/{docId}"
    const val PRIVACY_TERMS = "privacy_terms"
    const val PDF_COMPARE = "pdf_compare"
    const val PDF_ACCESSIBILITY = "pdf_accessibility"
    const val TRANSLATOR = "translator"
    const val EXAM_FORM_ASSISTANT = "exam_form_assistant"
    const val OMR_CHECKER = "omr_checker"
    const val QUESTION_PAPER_MAKER = "question_paper_maker"
    const val STUDY_ORGANIZER = "study_organizer"

    fun scanner(mode: ScanMode? = null) = if (mode != null) "scanner?mode=${mode.name}" else "scanner?mode="
    fun ocr(lang: OcrLanguage? = null) = if (lang != null) "ocr?lang=${lang.name}" else "ocr?lang="
    fun reader(docId: Long) = "reader/$docId"
    fun editor(docId: Long, openSign: Boolean = false) = "editor/$docId?sign=$openSign"
    fun tools(tool: PdfToolId? = null) = if (tool != null) "tools?tool=${tool.name}" else "tools?tool="
    fun documents(focusSearch: Boolean = false) = "documents?search=$focusSearch"
    fun ai(docId: Long = -1L, tool: DocumentIntelligenceTool? = null) =
        "ai?docId=$docId&tool=${tool?.name.orEmpty()}"
    fun examImageTool(tool: ExamImageToolType) = "exam_image_tool/${tool.name}"
    fun watermarkStudio(docId: Long) = "watermark_studio/$docId"
    fun securityWorkspace(tool: SecurityMetadataTool, docId: Long) = "security_workspace/${tool.name}/$docId"
    fun formFiller(docId: Long) = "form_filler/$docId"
    fun redactPdf(docId: Long) = "redact_pdf/$docId"
    fun cropPdf(docId: Long) = "crop_pdf/$docId"
}

private data class TopLevelTab(
    val baseRoute: String,
    val navRoute: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

class MainActivity : FragmentActivity() {

    private val pendingExternalPdfDocId = MutableStateFlow<Long?>(null)
    private var lastBackgroundedAtMs: Long = 0L
    private val relockEpochFlow = MutableStateFlow(0L)

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            lastBackgroundedAtMs = System.currentTimeMillis()
        }
    }

    override fun onStart() {
        super.onStart()
        if (lastBackgroundedAtMs > 0L) {
            relockEpochFlow.value = System.currentTimeMillis()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1 (MANDATORY): Configure Firebase App Check with launch intent before any UI or ViewModels
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        val container = SfEditorContainer.getInstance(applicationContext)

        val launchedWithExternalPdf = savedInstanceState == null && extractIncomingPdfUri(intent) != null
        if (savedInstanceState == null) {
            handleIncomingPdfIntent(intent, container)
        }

        setContent {
            val loadedSettings by container.preferences.settingsFlow
                .collectAsStateWithLifecycle(initialValue = null)
            val settings = loadedSettings ?: AppSettingsState()
            val externalPdfId by pendingExternalPdfDocId.collectAsStateWithLifecycle()
            val relockEpoch by relockEpochFlow.collectAsStateWithLifecycle()

            var hasInitializedLock by remember { mutableStateOf(false) }
            var isUnlocked by remember { mutableStateOf(false) }
            var showBrandSplash by remember { mutableStateOf(!launchedWithExternalPdf) }

            LaunchedEffect(Unit) {
                if (showBrandSplash) {
                    delay(550L)
                    showBrandSplash = false
                }
            }

            LaunchedEffect(loadedSettings) {
                val resolved = loadedSettings ?: return@LaunchedEffect
                val pinLockActive = resolved.isPinLockEnabled && container.pinBiometricManager.hasPinConfigured()
                if (!hasInitializedLock) {
                    hasInitializedLock = true
                    isUnlocked = !pinLockActive
                } else if (!pinLockActive) {
                    isUnlocked = true
                }
            }

            // Enforce configurable Screen Lock Timeout after returning from background
            LaunchedEffect(relockEpoch) {
                if (relockEpoch > 0L && lastBackgroundedAtMs > 0L) {
                    val timeoutMin = settings.vaultLockTimeoutMinutes
                    val pinLockActive = settings.isPinLockEnabled && container.pinBiometricManager.hasPinConfigured()
                    if (pinLockActive && timeoutMin >= 0) {
                        val elapsedMs = System.currentTimeMillis() - lastBackgroundedAtMs
                        if (elapsedMs >= timeoutMin * 60_000L) {
                            isUnlocked = false
                        }
                    }
                    lastBackgroundedAtMs = 0L
                }
            }

            val isDarkActive = when (settings.themeMode) {
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }

            val view = LocalView.current
            SideEffect {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !isDarkActive
                controller.isAppearanceLightNavigationBars = !isDarkActive
            }

            CompositionLocalProvider(LocalAppLangStrings provides appLangStringsFor(settings.appLanguage)) {
            SfEditorTheme(themeMode = settings.themeMode) {
                Box(modifier = Modifier.fillMaxSize()) {
                    val mustShowLock = hasInitializedLock &&
                        settings.isPinLockEnabled &&
                        container.pinBiometricManager.hasPinConfigured() &&
                        !isUnlocked
                    if (mustShowLock) {
                        FullScreenAppLockOverlay(
                            pinManager = container.pinBiometricManager,
                            biometricEnabled = settings.isBiometricEnabled,
                            autoPromptBiometric = !showBrandSplash,
                            onUnlocked = { isUnlocked = true }
                        )
                    } else if (hasInitializedLock) {
                        SfEditorRootShell(
                            container = container,
                            pendingExternalPdfDocId = externalPdfId,
                            onConsumedExternalPdf = { pendingExternalPdfDocId.value = null }
                        )
                    }

                    AnimatedVisibility(
                        visible = showBrandSplash,
                        exit = fadeOut(animationSpec = tween(durationMillis = 280))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.background),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                SfBrandMark(sizeDp = 96)
                                Spacer(Modifier.height(18.dp))
                                Text(
                                    text = stringResource(R.string.app_name),
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = stringResource(R.string.app_tagline),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val container = SfEditorContainer.getInstance(applicationContext)
        handleIncomingPdfIntent(intent, container)
    }

    private fun handleIncomingPdfIntent(intent: Intent?, container: SfEditorContainer) {
        val uri = extractIncomingPdfUri(intent) ?: return
        // When our Settings default-PDF setup PDF returns to SF PDF Tools, verify via PackageManager
        // before showing the success toast so tapping "Just once" never triggers a false success.
        if (uri.authority == "${packageName}.fileprovider" &&
            uri.lastPathSegment == com.example.settings.DEFAULT_PDF_SETUP_FILENAME
        ) {
            val isNowDefault = com.example.settings.isSfEditorDefaultPdfApp(applicationContext)
            if (isNowDefault) {
                Toast.makeText(
                    applicationContext,
                    "SF PDF Tools is now set as your Default PDF App!",
                    Toast.LENGTH_LONG
                ).show()
            }
            return
        }
        lifecycleScope.launch {
            runCatching {
                // Immediately copy stream into local Documents & register in Recent Documents
                // so temporary external provider permissions cannot expire or cause SecurityException.
                val importedDoc = container.repository.importFromSafUri(uri)
                pendingExternalPdfDocId.value = importedDoc.id
            }
        }
    }

    private fun extractIncomingPdfUri(intent: Intent?): Uri? {
        if (intent == null) return null
        return when (intent.action) {
            Intent.ACTION_VIEW, Intent.ACTION_EDIT -> {
                intent.data ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
            }
            Intent.ACTION_SEND -> {
                IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                    ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
            }
            else -> null
        }
    }
}

@Composable
private fun SfEditorRootShell(
    container: SfEditorContainer,
    pendingExternalPdfDocId: Long? = null,
    onConsumedExternalPdf: () -> Unit = {}
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route.orEmpty()

    LaunchedEffect(pendingExternalPdfDocId) {
        val docId = pendingExternalPdfDocId ?: return@LaunchedEffect
        onConsumedExternalPdf()
        navController.navigate(SfRoutes.reader(docId)) {
            launchSingleTop = true
        }
    }

    val langStrings = LocalAppLangStrings.current
    val tabs = remember(langStrings) {
        listOf(
            TopLevelTab(SfRoutes.HOME, SfRoutes.HOME, langStrings.navHome, Icons.Filled.Home, Icons.Outlined.Home, "nav_home"),
            TopLevelTab(SfRoutes.TOOLS, SfRoutes.tools(null), langStrings.navTools, Icons.Filled.Build, Icons.Outlined.Build, "nav_tools"),
            TopLevelTab(SfRoutes.DOCUMENTS, SfRoutes.documents(false), langStrings.navDocuments, Icons.Filled.Folder, Icons.Outlined.Folder, "nav_documents"),
            TopLevelTab(SfRoutes.SETTINGS, SfRoutes.SETTINGS, langStrings.navSettings, Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings")
        )
    }

    val showChrome = currentRoute.startsWith(SfRoutes.HOME) ||
        currentRoute.startsWith(SfRoutes.TOOLS) ||
        currentRoute.startsWith(SfRoutes.DOCUMENTS) ||
        currentRoute.startsWith(SfRoutes.SETTINGS)

    fun navigateTopTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 680.dp

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                if (showChrome && !useNavRail) {
                    Column {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline, thickness = 1.dp)
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 0.dp
                        ) {
                            tabs.forEach { tab ->
                                val selected = currentRoute.startsWith(tab.baseRoute)
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateTopTab(tab.navRoute) },
                                    icon = {
                                        Icon(
                                            imageVector = tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = { Text(tab.label) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.tertiary,
                                        selectedTextColor = MaterialTheme.colorScheme.tertiary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    modifier = Modifier.testTag(tab.testTag)
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (showChrome && useNavRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        tabs.forEach { tab ->
                            val selected = currentRoute.startsWith(tab.baseRoute)
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopTab(tab.navRoute) },
                                icon = {
                                    Icon(
                                        imageVector = tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.tertiary,
                                    selectedTextColor = MaterialTheme.colorScheme.tertiary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                val openQrScanner: () -> Unit = {
                    navController.navigate(SfRoutes.QR_SCANNER) {
                        launchSingleTop = true
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    NavHost(
                        navController = navController,
                        startDestination = SfRoutes.HOME
                    ) {
                        composable(SfRoutes.HOME) {
                            HomeScreen(
                                container = container,
                                onOpenScanner = { navController.navigate(SfRoutes.scanner()) },
                                onOpenIdCardScanner = { navController.navigate(SfRoutes.scanner(ScanMode.ID_CARD)) },
                                onOpenQrScanner = openQrScanner,
                                onOpenReader = { id -> navController.navigate(SfRoutes.reader(id)) },
                                onOpenEditor = { id, sign -> navController.navigate(SfRoutes.editor(id, sign)) },
                                onOpenTool = { tool -> navController.navigate(SfRoutes.tools(tool)) },
                                onOpenAllTools = { navigateTopTab(SfRoutes.tools(null)) },
                                onOpenOcr = { navController.navigate(SfRoutes.ocr()) },
                                onOpenAi = { navController.navigate(SfRoutes.ai()) },
                                onOpenAiTool = { tool -> navController.navigate(SfRoutes.ai(tool = tool)) },
                                onOpenExamAnalyzer = { navController.navigate(SfRoutes.EXAM_ANALYZER) },
                                onOpenExamImageTool = { tool -> navController.navigate(SfRoutes.examImageTool(tool)) },
                                onOpenSearch = { navController.navigate(SfRoutes.documents(focusSearch = true)) },
                                onOpenSettings = { navigateTopTab(SfRoutes.SETTINGS) },
                                onOpenAllDocuments = { navigateTopTab(SfRoutes.documents(false)) },
                                onOpenNotesScanner = { navController.navigate(SfRoutes.scanner(ScanMode.NOTES)) },
                                onOpenCertificateScanner = { navController.navigate(SfRoutes.scanner(ScanMode.CERTIFICATE)) },
                                onOpenHandwritingOcr = { navController.navigate(SfRoutes.ocr(OcrLanguage.HANDWRITING_NOTES)) },
                                onOpenTranslator = { navController.navigate(SfRoutes.TRANSLATOR) },
                                onOpenExamFormAssistant = { navController.navigate(SfRoutes.EXAM_FORM_ASSISTANT) },
                                onOpenOmrChecker = { navController.navigate(SfRoutes.OMR_CHECKER) },
                                onOpenQuestionPaperMaker = { navController.navigate(SfRoutes.QUESTION_PAPER_MAKER) },
                                onOpenStudyOrganizer = { navController.navigate(SfRoutes.STUDY_ORGANIZER) },
                                onOpenComparePdf = { navController.navigate(SfRoutes.PDF_COMPARE) },
                                onOpenAccessibilityChecker = { navController.navigate(SfRoutes.PDF_ACCESSIBILITY) }
                            )
                        }

                        composable(
                            route = SfRoutes.TOOLS_WITH_ARG,
                            arguments = listOf(navArgument("tool") { type = NavType.StringType; defaultValue = "" })
                        ) { entry ->
                            val toolName = entry.arguments?.getString("tool").orEmpty()
                            val preselected = runCatching { PdfToolId.valueOf(toolName) }.getOrNull()
                            PdfToolsScreen(
                                container = container,
                                initialTool = preselected,
                                onOpenDocument = { id -> navController.navigate(SfRoutes.reader(id)) },
                                onOpenOcr = { navController.navigate(SfRoutes.ocr()) },
                                onOpenAi = { navController.navigate(SfRoutes.ai()) },
                                onOpenScanner = { navController.navigate(SfRoutes.scanner()) },
                                onOpenEditorForDoc = { id, sign -> navController.navigate(SfRoutes.editor(id, sign)) },
                                onOpenWatermarkStudio = { id -> navController.navigate(SfRoutes.watermarkStudio(id)) },
                                onOpenSecurityWorkspace = { secTool, id ->
                                    navController.navigate(SfRoutes.securityWorkspace(secTool, id))
                                },
                                onOpenFormFiller = { id -> navController.navigate(SfRoutes.formFiller(id)) },
                                onOpenRedaction = { id -> navController.navigate(SfRoutes.redactPdf(id)) },
                                onOpenPageCrop = { id -> navController.navigate(SfRoutes.cropPdf(id)) },
                                onOpenQrScanner = openQrScanner,
                                onOpenIdCardScanner = { navController.navigate(SfRoutes.scanner(ScanMode.ID_CARD)) },
                                onOpenComparePdf = { navController.navigate(SfRoutes.PDF_COMPARE) },
                                onOpenAccessibilityChecker = { navController.navigate(SfRoutes.PDF_ACCESSIBILITY) },
                                onOpenTranslator = { navController.navigate(SfRoutes.TRANSLATOR) },
                                onOpenHandwritingOcr = { navController.navigate(SfRoutes.ocr(OcrLanguage.HANDWRITING_NOTES)) }
                            )
                        }

                        composable(
                            route = SfRoutes.DOCUMENTS_SEARCH,
                            arguments = listOf(navArgument("search") { type = NavType.BoolType; defaultValue = false })
                        ) { entry ->
                            val focusSearch = entry.arguments?.getBoolean("search") ?: false
                            FileManagerScreen(
                                container = container,
                                initialFocusSearch = focusSearch,
                                onOpenReader = { id -> navController.navigate(SfRoutes.reader(id)) },
                                onOpenEditor = { id -> navController.navigate(SfRoutes.editor(id, false)) },
                                onOpenScanner = { navController.navigate(SfRoutes.scanner()) },
                                onOpenAi = { id -> navController.navigate(SfRoutes.ai(id)) }
                            )
                        }

                        composable(SfRoutes.SETTINGS) {
                            SettingsScreen(
                                container = container,
                                onOpenAiAssistant = { navController.navigate(SfRoutes.ai()) },
                                onOpenPrivacyTerms = { navController.navigate(SfRoutes.PRIVACY_TERMS) }
                            )
                        }

                        composable(SfRoutes.PRIVACY_TERMS) {
                            PrivacyPolicyTermsScreen(
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(
                            route = SfRoutes.SCANNER,
                            arguments = listOf(navArgument("mode") { type = NavType.StringType; defaultValue = "" })
                        ) { entry ->
                            val rawMode = entry.arguments?.getString("mode").orEmpty()
                            val parsedMode = runCatching { ScanMode.valueOf(rawMode) }.getOrNull()
                            ScannerScreen(
                                container = container,
                                initialMode = parsedMode,
                                onNavigateBack = { navController.popBackStack() },
                                onOpenDocument = { id ->
                                    navController.navigate(SfRoutes.reader(id)) {
                                        popUpTo(SfRoutes.SCANNER) { inclusive = true }
                                    }
                                }
                            )
                        }

                        composable(SfRoutes.QR_SCANNER) {
                            QrBarcodeScannerScreen(
                                container = container,
                                onBack = { navController.popBackStack() },
                                onOpenDocument = { id -> navController.navigate(SfRoutes.reader(id)) }
                            )
                        }

                        composable(
                            route = SfRoutes.READER,
                            arguments = listOf(navArgument("docId") { type = NavType.LongType })
                        ) { entry ->
                            val docId = entry.arguments?.getLong("docId") ?: -1L
                            PdfReaderScreen(
                                documentId = docId,
                                container = container,
                                onBack = { navController.popBackStack() },
                                onOpenEditor = { id -> navController.navigate(SfRoutes.editor(id, false)) },
                                onOpenAiAssistant = { id -> navController.navigate(SfRoutes.ai(id)) }
                            )
                        }

                        composable(
                            route = SfRoutes.EDITOR,
                            arguments = listOf(
                                navArgument("docId") { type = NavType.LongType },
                                navArgument("sign") { type = NavType.BoolType; defaultValue = false }
                            )
                        ) { entry ->
                            val docId = entry.arguments?.getLong("docId") ?: -1L
                            val openSign = entry.arguments?.getBoolean("sign") ?: false
                            PdfEditorScreen(
                                documentId = docId,
                                initialTool = if (openSign) EditorTool.SIGNATURE else EditorTool.SELECT,
                                container = container,
                                onBack = { navController.popBackStack() },
                                onSavedOpenReader = { savedId ->
                                    navController.navigate(SfRoutes.reader(savedId)) {
                                        popUpTo(SfRoutes.EDITOR) { inclusive = true }
                                    }
                                },
                                onOpenOcr = { navController.navigate(SfRoutes.ocr()) }
                            )
                        }

                        composable(
                            route = SfRoutes.OCR,
                            arguments = listOf(navArgument("lang") { type = NavType.StringType; defaultValue = "" })
                        ) { entry ->
                            val rawLang = entry.arguments?.getString("lang").orEmpty()
                            val parsedLang = runCatching { OcrLanguage.valueOf(rawLang) }
                                .getOrDefault(OcrLanguage.ENGLISH_LATIN)
                            OcrScreen(
                                container = container,
                                initialLanguage = parsedLang,
                                onBack = { navController.popBackStack() },
                                onOpenDocument = { id -> navController.navigate(SfRoutes.reader(id)) },
                                onOpenTranslator = { text ->
                                    TranslatorTextHandoff.pendingText = text
                                    navController.navigate(SfRoutes.TRANSLATOR)
                                }
                            )
                        }

                        composable(
                            route = SfRoutes.AI,
                            arguments = listOf(
                                navArgument("docId") { type = NavType.LongType; defaultValue = -1L },
                                navArgument("tool") { type = NavType.StringType; defaultValue = "" }
                            )
                        ) { entry ->
                            val docId = entry.arguments?.getLong("docId") ?: -1L
                            val rawTool = entry.arguments?.getString("tool").orEmpty()
                            val parsedTool = runCatching { DocumentIntelligenceTool.valueOf(rawTool) }.getOrNull()
                            AiAssistantScreen(
                                initialDocumentId = docId.takeIf { it > 0L },
                                initialTool = parsedTool,
                                container = container,
                                onBack = { navController.popBackStack() },
                                onOpenReader = { id -> navController.navigate(SfRoutes.reader(id)) }
                            )
                        }

                        composable(SfRoutes.EXAM_ANALYZER) {
                            ExamAnalyzerScreen(
                                container = container,
                                onBack = { navController.popBackStack() },
                                onOpenPdfReader = { docId -> navController.navigate(SfRoutes.reader(docId)) }
                            )
                        }

                        composable(
                            route = SfRoutes.EXAM_IMAGE_TOOL,
                            arguments = listOf(navArgument("tool") { type = NavType.StringType })
                        ) { entry ->
                            val rawTool = entry.arguments?.getString("tool").orEmpty()
                            val toolType = runCatching { ExamImageToolType.valueOf(rawTool) }
                                .getOrDefault(ExamImageToolType.PHOTO_RESIZER)
                            ExamImageStudioScreen(
                                toolType = toolType,
                                container = container,
                                onBack = { navController.popBackStack() },
                                onOpenPdfReader = { docId -> navController.navigate(SfRoutes.reader(docId)) }
                            )
                        }

                        composable(
                            route = SfRoutes.WATERMARK_STUDIO,
                            arguments = listOf(navArgument("docId") { type = NavType.LongType })
                        ) { entry ->
                            val docId = entry.arguments?.getLong("docId") ?: -1L
                            WatermarkStudioScreen(
                                documentId = docId,
                                container = container,
                                onBack = { navController.popBackStack() },
                                onSavedOpenReader = { savedId ->
                                    navController.navigate(SfRoutes.reader(savedId)) {
                                        popUpTo(SfRoutes.WATERMARK_STUDIO) { inclusive = true }
                                    }
                                }
                            )
                        }

                        composable(
                            route = SfRoutes.SECURITY_WORKSPACE,
                            arguments = listOf(
                                navArgument("tool") { type = NavType.StringType },
                                navArgument("docId") { type = NavType.LongType }
                            )
                        ) { entry ->
                            val rawTool = entry.arguments?.getString("tool").orEmpty()
                            val docId = entry.arguments?.getLong("docId") ?: -1L
                            PdfSecurityMetadataScreen(
                                tool = SecurityMetadataTool.fromRouteName(rawTool),
                                initialDocumentId = docId,
                                container = container,
                                onBack = { navController.popBackStack() },
                                onOpenReader = { savedId ->
                                    navController.navigate(SfRoutes.reader(savedId)) {
                                        popUpTo(SfRoutes.SECURITY_WORKSPACE) { inclusive = true }
                                    }
                                }
                            )
                        }

                        composable(
                            route = SfRoutes.FORM_FILLER,
                            arguments = listOf(navArgument("docId") { type = NavType.LongType })
                        ) { entry ->
                            val docId = entry.arguments?.getLong("docId") ?: -1L
                            PdfFormFillerScreen(
                                initialDocumentId = docId,
                                container = container,
                                onBack = { navController.popBackStack() },
                                onOpenReader = { savedId ->
                                    navController.navigate(SfRoutes.reader(savedId)) {
                                        popUpTo(SfRoutes.FORM_FILLER) { inclusive = true }
                                    }
                                },
                                onOpenSignEditor = { targetId ->
                                    navController.navigate(SfRoutes.editor(targetId, openSign = true))
                                }
                            )
                        }

                        composable(
                            route = SfRoutes.REDACT_PDF,
                            arguments = listOf(navArgument("docId") { type = NavType.LongType })
                        ) { entry ->
                            val docId = entry.arguments?.getLong("docId") ?: -1L
                            PdfRedactionScreen(
                                initialDocumentId = docId,
                                container = container,
                                onBack = { navController.popBackStack() },
                                onOpenReader = { savedId ->
                                    navController.navigate(SfRoutes.reader(savedId)) {
                                        popUpTo(SfRoutes.REDACT_PDF) { inclusive = true }
                                    }
                                }
                            )
                        }

                        composable(
                            route = SfRoutes.CROP_PDF,
                            arguments = listOf(navArgument("docId") { type = NavType.LongType })
                        ) { entry ->
                            val docId = entry.arguments?.getLong("docId") ?: -1L
                            PdfPageCropScreen(
                                initialDocumentId = docId,
                                container = container,
                                onBack = { navController.popBackStack() },
                                onOpenReader = { savedId ->
                                    navController.navigate(SfRoutes.reader(savedId)) {
                                        popUpTo(SfRoutes.CROP_PDF) { inclusive = true }
                                    }
                                }
                            )
                        }

                        composable(SfRoutes.PDF_COMPARE) {
                            PdfCompareScreen(
                                container = container,
                                onBack = { navController.popBackStack() },
                                onOpenReader = { id -> navController.navigate(SfRoutes.reader(id)) }
                            )
                        }

                        composable(SfRoutes.PDF_ACCESSIBILITY) {
                            PdfAccessibilityScreen(
                                container = container,
                                onBack = { navController.popBackStack() },
                                onOpenOcr = { navController.navigate(SfRoutes.ocr()) },
                                onOpenReader = { id -> navController.navigate(SfRoutes.reader(id)) }
                            )
                        }

                        composable(SfRoutes.TRANSLATOR) {
                            DocumentTranslatorScreen(
                                container = container,
                                onBack = { navController.popBackStack() },
                                onOpenReader = { id -> navController.navigate(SfRoutes.reader(id)) }
                            )
                        }

                        composable(SfRoutes.EXAM_FORM_ASSISTANT) {
                            SmartExamFormAssistantScreen(
                                container = container,
                                onBack = { navController.popBackStack() },
                                onOpenReader = { id -> navController.navigate(SfRoutes.reader(id)) }
                            )
                        }

                        composable(SfRoutes.OMR_CHECKER) {
                            OmrSheetCheckerScreen(
                                container = container,
                                onBack = { navController.popBackStack() },
                                onOpenReader = { id -> navController.navigate(SfRoutes.reader(id)) }
                            )
                        }

                        composable(SfRoutes.QUESTION_PAPER_MAKER) {
                            QuestionPaperGeneratorScreen(
                                container = container,
                                onBack = { navController.popBackStack() },
                                onOpenReader = { id -> navController.navigate(SfRoutes.reader(id)) }
                            )
                        }

                        composable(SfRoutes.STUDY_ORGANIZER) {
                            StudyPdfOrganizerScreen(
                                container = container,
                                onBack = { navController.popBackStack() },
                                onOpenReader = { id -> navController.navigate(SfRoutes.reader(id)) },
                                onOpenAiAssistant = { id -> navController.navigate(SfRoutes.ai(id)) }
                            )
                        }
                    }
                }
            }
        }
    }
}
