package com.example.pdfreader

import android.content.Intent
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FitScreen
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.SfEditorContainer
import com.example.core.database.DocumentEntity
import com.example.core.storage.DocumentFileManager
import com.example.core.ui.SfPasswordPromptDialog
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfReaderScreen(
    documentId: Long,
    container: SfEditorContainer,
    onBack: () -> Unit,
    onOpenEditor: (Long) -> Unit,
    onOpenAiAssistant: (Long) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val engine = remember { PdfRendererEngine(container.fileManager.tempDir) }

    var docEntity by remember { mutableStateOf<DocumentEntity?>(null) }
    var activeFile by remember { mutableStateOf<File?>(null) }
    var pageCount by remember { mutableIntStateOf(0) }
    var metadata by remember { mutableStateOf<PdfMetadataInfo?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var needsPassword by remember { mutableStateOf(false) }

    var zoomScale by remember { mutableFloatStateOf(1f) }
    var fitWidth by remember { mutableStateOf(true) }
    var darkReadingMode by remember { mutableStateOf(false) }
    var fullScreen by remember { mutableStateOf(false) }
    var pageRotation by remember { mutableIntStateOf(0) }
    var showThumbnails by remember { mutableStateOf(false) }
    var showSearchBar by remember { mutableStateOf(false) }
    var showInfoDialog by remember { mutableStateOf(false) }
    var showBookmarksDialog by remember { mutableStateOf(false) }

    var searchQuery by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<PdfSearchMatch>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()
    val currentPageIndex by remember { derivedStateOf { listState.firstVisibleItemIndex } }
    val bookmarks by container.repository.getBookmarks(documentId)
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val isCurrentBookmarked = bookmarks.any { it.pageIndex == currentPageIndex }

    fun loadWithPassword(file: File, password: String) {
        scope.launch {
            isLoading = true
            errorMessage = null
            when (val res = engine.openPdf(file, password)) {
                is PdfRendererEngine.OpenResult.Opened -> {
                    pageCount = res.pageCount
                    metadata = res.metadata
                    needsPassword = false
                    isLoading = false
                }
                is PdfRendererEngine.OpenResult.PasswordRequired -> {
                    needsPassword = true
                    isLoading = false
                }
                is PdfRendererEngine.OpenResult.Error -> {
                    errorMessage = res.message
                    isLoading = false
                }
            }
        }
    }

    LaunchedEffect(documentId) {
        val entity = container.repository.getDocumentById(documentId)
        docEntity = entity
        if (entity == null) {
            errorMessage = "Document not found."
            isLoading = false
            return@LaunchedEffect
        }
        val file = if (entity.isEncryptedVault) {
            runCatching { container.repository.decryptVaultDocumentToTemp(entity) }.getOrNull()
        } else {
            File(entity.filePath)
        }
        activeFile = file
        if (file == null || !file.exists()) {
            errorMessage = "Document file is missing."
            isLoading = false
        } else {
            container.repository.recordDocumentOpened(entity.id, entity.lastPageRead)
            loadWithPassword(file, "")
            if (entity.lastPageRead > 0) {
                listState.scrollToItem(entity.lastPageRead)
            }
        }
    }

    LaunchedEffect(currentPageIndex) {
        docEntity?.let {
            container.repository.recordDocumentOpened(it.id, currentPageIndex)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            scope.launch { engine.close() }
        }
    }

    BackHandler {
        if (fullScreen) fullScreen = false else onBack()
    }

    // Color inversion matrix for comfortable Dark Reading Mode
    val darkInvertFilter = remember {
        ColorFilter.colorMatrix(
            ColorMatrix(
                floatArrayOf(
                    -1f, 0f, 0f, 0f, 245f,
                    0f, -1f, 0f, 0f, 245f,
                    0f, 0f, -1f, 0f, 245f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
    }

    Scaffold(
        topBar = {
            AnimatedVisibility(visible = !fullScreen) {
                Column {
                    TopAppBar(
                        title = {
                            Column {
                                Text(
                                    text = docEntity?.name ?: "PDF Reader",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.titleMedium
                                )
                                if (pageCount > 0) {
                                    Text(
                                        text = "Page ${currentPageIndex + 1} of $pageCount",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        },
                        navigationIcon = {
                            IconButton(onClick = onBack, modifier = Modifier.testTag("reader_back_btn")) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                            }
                        },
                        actions = {
                            IconButton(
                                onClick = { showSearchBar = !showSearchBar },
                                modifier = Modifier.testTag("reader_search_btn")
                            ) {
                                Icon(Icons.Filled.Search, contentDescription = "Search PDF text")
                            }
                            IconButton(
                                onClick = {
                                    scope.launch {
                                        container.repository.toggleBookmark(documentId, currentPageIndex, isCurrentBookmarked)
                                    }
                                },
                                modifier = Modifier.testTag("reader_bookmark_btn")
                            ) {
                                Icon(
                                    imageVector = if (isCurrentBookmarked) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                                    contentDescription = "Toggle bookmark",
                                    tint = if (isCurrentBookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                            }
                            IconButton(
                                onClick = { onOpenEditor(documentId) },
                                modifier = Modifier.testTag("reader_edit_btn")
                            ) {
                                Icon(Icons.Filled.Edit, contentDescription = "Edit PDF")
                            }
                            IconButton(
                                onClick = { onOpenAiAssistant(documentId) },
                                modifier = Modifier.testTag("reader_ai_btn")
                            ) {
                                Icon(Icons.Filled.AutoAwesome, contentDescription = "Optional AI Assistant")
                            }
                        }
                    )

                    if (showSearchBar) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text("Search text in PDF…") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("reader_search_input")
                            )
                            TextButton(
                                onClick = {
                                    scope.launch {
                                        isSearching = true
                                        searchResults = engine.searchText(searchQuery)
                                        isSearching = false
                                    }
                                },
                                modifier = Modifier.testTag("reader_search_go")
                            ) {
                                Text("Find")
                            }
                            IconButton(onClick = { showSearchBar = false; searchResults = emptyList() }) {
                                Icon(Icons.Filled.Close, contentDescription = "Close search")
                            }
                        }
                        if (isSearching) {
                            Text(
                                "Searching pages…",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                            )
                        } else if (searchResults.isNotEmpty()) {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(searchResults.size) { i ->
                                    val m = searchResults[i]
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        modifier = Modifier.clickable {
                                            scope.launch { listState.animateScrollToItem(m.pageIndex) }
                                        }
                                    ) {
                                        Text(
                                            text = "P.${m.pageIndex + 1} (${m.matchCountOnPage}): ${m.snippet.take(28)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        bottomBar = {
            AnimatedVisibility(visible = !fullScreen && pageCount > 0) {
                Surface(tonalElevation = 4.dp) {
                    Column(modifier = Modifier.navigationBarsPadding()) {
                        if (showThumbnails) {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(pageCount) { pIdx ->
                                    ThumbnailChip(
                                        engine = engine,
                                        pageIndex = pIdx,
                                        selected = pIdx == currentPageIndex,
                                        onClick = { scope.launch { listState.animateScrollToItem(pIdx) } }
                                    )
                                }
                            }
                        }
                        LazyRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            item {
                                IconButton(onClick = { showThumbnails = !showThumbnails }) {
                                    Icon(Icons.Filled.GridView, contentDescription = "Thumbnails")
                                }
                            }
                            item {
                                IconButton(onClick = { zoomScale = (zoomScale - 0.25f).coerceAtLeast(0.75f) }) {
                                    Icon(Icons.Filled.ZoomOut, contentDescription = "Zoom out")
                                }
                            }
                            item {
                                IconButton(onClick = { zoomScale = (zoomScale + 0.25f).coerceAtMost(3.0f) }) {
                                    Icon(Icons.Filled.ZoomIn, contentDescription = "Zoom in")
                                }
                            }
                            item {
                                IconButton(onClick = { fitWidth = !fitWidth; zoomScale = 1f }) {
                                    Icon(Icons.Filled.FitScreen, contentDescription = "Fit page / width")
                                }
                            }
                            item {
                                IconButton(onClick = { pageRotation = (pageRotation + 90) % 360 }) {
                                    Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = "Rotate view")
                                }
                            }
                            item {
                                IconButton(
                                    onClick = { darkReadingMode = !darkReadingMode },
                                    modifier = Modifier.testTag("reader_dark_mode_btn")
                                ) {
                                    Icon(
                                        imageVector = if (darkReadingMode) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                                        contentDescription = "Toggle dark reading mode"
                                    )
                                }
                            }
                            item {
                                IconButton(onClick = { fullScreen = true }) {
                                    Icon(Icons.Filled.Fullscreen, contentDescription = "Full-screen reading")
                                }
                            }
                            item {
                                IconButton(onClick = { showBookmarksDialog = true }) {
                                    Icon(Icons.Filled.Bookmark, contentDescription = "View bookmarks")
                                }
                            }
                            item {
                                IconButton(onClick = { showInfoDialog = true }) {
                                    Icon(Icons.Filled.Info, contentDescription = "Document information")
                                }
                            }
                            item {
                                IconButton(onClick = {
                                    activeFile?.let { container.fileManager.printPdfDocument(it) }
                                }) {
                                    Icon(Icons.Filled.Print, contentDescription = "Print PDF")
                                }
                            }
                            item {
                                IconButton(onClick = {
                                    activeFile?.let {
                                        val intent = container.fileManager.createShareIntent(it)
                                        context.startActivity(Intent.createChooser(intent, "Share PDF"))
                                    }
                                }) {
                                    Icon(Icons.Filled.Share, contentDescription = "Share PDF")
                                }
                            }
                            item {
                                IconButton(onClick = { onOpenEditor(documentId) }) {
                                    Icon(Icons.Filled.Draw, contentDescription = "Annotate & Sign")
                                }
                            }
                        }
                    }
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(if (darkReadingMode) Color(0xFF0B111E) else MaterialTheme.colorScheme.background)
                .pointerInput(Unit) {
                    detectTransformGestures { _, _, zoom, _ ->
                        zoomScale = (zoomScale * zoom).coerceIn(0.75f, 3.5f)
                    }
                }
                .clickable { if (fullScreen) fullScreen = false }
        ) {
            when {
                isLoading -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                }
                errorMessage != null -> {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(errorMessage!!, color = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.height(12.dp))
                        TextButton(onClick = onBack) { Text("Return") }
                    }
                }
                pageCount > 0 -> {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(vertical = 12.dp, horizontal = if (fitWidth) 8.dp else 28.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(scaleX = zoomScale, scaleY = zoomScale)
                    ) {
                        items(pageCount) { index ->
                            PdfPageItem(
                                engine = engine,
                                pageIndex = index,
                                pageCount = pageCount,
                                rotationDeg = pageRotation,
                                colorFilter = if (darkReadingMode) darkInvertFilter else null
                            )
                        }
                    }
                }
            }
        }
    }

    if (needsPassword) {
        SfPasswordPromptDialog(
            title = "Password Protected PDF",
            subtitle = "Enter the password to decrypt and read this PDF locally.",
            onDismiss = {
                needsPassword = false
                onBack()
            },
            onConfirm = { pwd ->
                activeFile?.let { loadWithPassword(it, pwd) }
            }
        )
    }

    if (showInfoDialog && metadata != null) {
        val m = metadata!!
        AlertDialog(
            onDismissRequest = { showInfoDialog = false },
            title = { Text("Document Information") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("File: ${m.fileName}")
                    Text("Size: ${DocumentFileManager.formatFileSize(m.fileSizeBytes)}")
                    Text("Pages: ${m.pageCount}")
                    Text("Encrypted: ${if (m.isEncrypted) "Yes" else "No"}")
                    if (m.title.isNotBlank()) Text("Title: ${m.title}")
                    if (m.author.isNotBlank()) Text("Author: ${m.author}")
                    if (m.subject.isNotBlank()) Text("Subject: ${m.subject}")
                    if (m.creator.isNotBlank()) Text("Creator: ${m.creator}")
                }
            },
            confirmButton = {
                TextButton(onClick = { showInfoDialog = false }) { Text("Close") }
            }
        )
    }

    if (showBookmarksDialog) {
        AlertDialog(
            onDismissRequest = { showBookmarksDialog = false },
            title = { Text("Bookmarks (${bookmarks.size})") },
            text = {
                if (bookmarks.isEmpty()) {
                    Text("No bookmarks yet. Tap the bookmark icon on any page to save it.")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        bookmarks.forEach { bm ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        showBookmarksDialog = false
                                        scope.launch { listState.animateScrollToItem(bm.pageIndex) }
                                    }
                            ) {
                                Text(
                                    text = "${bm.label} (Page ${bm.pageIndex + 1})",
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showBookmarksDialog = false }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun PdfPageItem(
    engine: PdfRendererEngine,
    pageIndex: Int,
    pageCount: Int,
    rotationDeg: Int,
    colorFilter: ColorFilter?
) {
    var bitmap by remember(pageIndex) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(pageIndex) {
        bitmap = engine.renderPage(pageIndex, targetWidthPx = 1150)
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        tonalElevation = 2.dp,
        shadowElevation = 2.dp,
        color = Color.White
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (bitmap == null) 420.dp else (bitmap!!.height.toFloat() / bitmap!!.width.coerceAtLeast(1) * 360).dp.coerceIn(240.dp, 680.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap!!.asImageBitmap(),
                    contentDescription = "PDF Page ${pageIndex + 1} of $pageCount",
                    modifier = Modifier
                        .fillMaxSize()
                        .rotate(rotationDeg.toFloat()),
                    contentScale = ContentScale.Fit,
                    colorFilter = colorFilter
                )
            } else {
                CircularProgressIndicator(modifier = Modifier.size(28.dp))
            }
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp),
                shape = RoundedCornerShape(8.dp),
                color = Color.Black.copy(alpha = 0.55f)
            ) {
                Text(
                    text = "${pageIndex + 1} / $pageCount",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
    }
}

@Composable
private fun ThumbnailChip(
    engine: PdfRendererEngine,
    pageIndex: Int,
    selected: Boolean,
    onClick: () -> Unit
) {
    var thumb by remember(pageIndex) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(pageIndex) {
        thumb = engine.renderPage(pageIndex, targetWidthPx = 180)
    }
    Surface(
        modifier = Modifier
            .size(width = 56.dp, height = 74.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
        ),
        color = Color.White
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (thumb != null) {
                Image(
                    bitmap = thumb!!.asImageBitmap(),
                    contentDescription = "Thumbnail page ${pageIndex + 1}",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                Text("${pageIndex + 1}", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}
