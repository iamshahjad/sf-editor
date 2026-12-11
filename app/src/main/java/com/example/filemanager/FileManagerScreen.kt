package com.example.filemanager

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.SfEditorContainer
import com.example.core.database.DocumentEntity
import com.example.core.preferences.AppSettingsState
import com.example.core.storage.DocumentFileManager
import com.example.core.ui.SfDocumentRowCard
import com.example.core.ui.SfEmptyDocumentsCard
import com.example.core.ui.SfStatusBanner
import com.example.core.ui.takePersistableReadPermissionSafe
import com.example.security.PinUnlockDialog
import com.example.ui.theme.SfScreenHeadingTextStyle
import com.example.ui.theme.sfHeadingColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.abs
import kotlin.math.hypot

enum class DocFilterTab(val label: String) {
    ALL("All"),
    RECENT("Recent"),
    FAVORITES("Favorites"),
    VAULT("Private Vault")
}

enum class DocSortOrder(val label: String) {
    DATE_DESC("Newest First"),
    NAME_ASC("Name (A-Z)"),
    SIZE_DESC("Largest First")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileManagerScreen(
    container: SfEditorContainer,
    initialFocusSearch: Boolean = false,
    onOpenReader: (Long) -> Unit,
    onOpenEditor: (Long) -> Unit,
    onOpenScanner: () -> Unit,
    onOpenAi: (Long) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val allDocs by container.repository.allDocuments.collectAsStateWithLifecycle(initialValue = emptyList())
    val recentDocs by container.repository.recentDocuments.collectAsStateWithLifecycle(initialValue = emptyList())
    val favDocs by container.repository.favoriteDocuments.collectAsStateWithLifecycle(initialValue = emptyList())
    val vaultDocs by container.repository.vaultDocuments.collectAsStateWithLifecycle(initialValue = emptyList())
    val folders by container.repository.allFolders.collectAsStateWithLifecycle(initialValue = emptyList())
    val settings by container.preferences.settingsFlow.collectAsStateWithLifecycle(initialValue = AppSettingsState())

    var activeTab by remember { mutableStateOf(DocFilterTab.ALL) }
    var selectedFolderId by remember { mutableStateOf<Long?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var showSearchField by remember { mutableStateOf(initialFocusSearch) }
    var sortOrder by remember { mutableStateOf(DocSortOrder.DATE_DESC) }
    var showSortMenu by remember { mutableStateOf(false) }

    var multiSelectMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }

    var vaultUnlocked by remember { mutableStateOf(false) }
    var showVaultUnlockDialog by remember { mutableStateOf(false) }

    var activeActionDoc by remember { mutableStateOf<DocumentEntity?>(null) }
    var renameDocTarget by remember { mutableStateOf<DocumentEntity?>(null) }
    var moveDocTarget by remember { mutableStateOf<DocumentEntity?>(null) }
    var deleteConfirmDocs by remember { mutableStateOf<List<DocumentEntity>>(emptyList()) }
    var exportPendingDoc by remember { mutableStateOf<DocumentEntity?>(null) }
    var showCreateFolderDialog by remember { mutableStateOf(false) }

    var statusBanner by remember { mutableStateOf<String?>(null) }
    var errorBanner by remember { mutableStateOf<String?>(null) }

    // SAF Document Importer
    val importDocLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            context.takePersistableReadPermissionSafe(uri)
            scope.launch {
                try {
                    val doc = container.repository.importFromSafUri(uri, selectedFolderId)
                    statusBanner = "Imported ${doc.name} into local Documents"
                } catch (e: Exception) {
                    errorBanner = e.localizedMessage ?: "Failed to import selected file."
                }
            }
        }
    }

    // SAF Document Exporter
    val exportDocLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        val targetDoc = exportPendingDoc
        exportPendingDoc = null
        if (uri != null && targetDoc != null) {
            scope.launch {
                try {
                    val file = if (targetDoc.isEncryptedVault) {
                        container.repository.decryptVaultDocumentToTemp(targetDoc)
                    } else {
                        File(targetDoc.filePath)
                    }
                    container.fileManager.exportFileToUri(file, uri)
                    statusBanner = "Exported ${targetDoc.name} via Storage Access Framework"
                } catch (e: Exception) {
                    errorBanner = e.localizedMessage ?: "Export failed."
                }
            }
        }
    }

    val rawList = when (activeTab) {
        DocFilterTab.ALL -> allDocs
        DocFilterTab.RECENT -> recentDocs
        DocFilterTab.FAVORITES -> favDocs
        DocFilterTab.VAULT -> if (vaultUnlocked) vaultDocs else emptyList()
    }

    val filteredDocs = remember(rawList, selectedFolderId, searchQuery, sortOrder, activeTab) {
        val byFolder = if (activeTab == DocFilterTab.ALL && selectedFolderId != null) {
            rawList.filter { it.folderId == selectedFolderId }
        } else rawList
        val bySearch = if (searchQuery.isBlank()) byFolder else {
            byFolder.filter { it.name.contains(searchQuery, ignoreCase = true) }
        }
        when (sortOrder) {
            DocSortOrder.DATE_DESC -> bySearch.sortedByDescending { it.updatedAt }
            DocSortOrder.NAME_ASC -> bySearch.sortedBy { it.name.lowercase() }
            DocSortOrder.SIZE_DESC -> bySearch.sortedByDescending { it.fileSizeBytes }
        }
    }

    val listState = rememberLazyListState()
    val gridState = rememberLazyGridState()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current

    var isDragSelecting by remember { mutableStateOf(false) }
    var dragStartIndex by remember { mutableStateOf<Int?>(null) }
    var dragBaseSelectedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var activeDragPosition by remember { mutableStateOf(Offset.Zero) }
    var containerHeightPx by remember { mutableFloatStateOf(0f) }
    var lastLongPressEndedAtMs by remember { mutableLongStateOf(0L) }

    val latestFilteredDocs by rememberUpdatedState(filteredDocs)
    val latestSelectedIds by rememberUpdatedState(selectedIds)
    val latestIsGridView by rememberUpdatedState(settings.isGridView)

    fun applyContiguousRangeSelection(startIdx: Int, currentIdx: Int, baseIds: Set<Long>) {
        val docs = latestFilteredDocs
        if (docs.isEmpty()) return
        val from = minOf(startIdx, currentIdx).coerceIn(0, docs.lastIndex)
        val to = maxOf(startIdx, currentIdx).coerceIn(0, docs.lastIndex)
        val rangeIds = buildSet(to - from + 1) {
            for (i in from..to) add(docs[i].id)
        }
        selectedIds = baseIds + rangeIds
    }

    // Smooth edge auto-scroll while user holds & drags near top or bottom 60dp edge
    LaunchedEffect(isDragSelecting, settings.isGridView) {
        if (!isDragSelecting) return@LaunchedEffect
        val edgeZonePx = with(density) { 60.dp.toPx() }
        val maxScrollPerFramePx = with(density) { 18.dp.toPx() }
        while (isDragSelecting) {
            val h = containerHeightPx
            val y = activeDragPosition.y
            val delta = when {
                h <= 0f -> 0f
                y < edgeZonePx -> -maxScrollPerFramePx * ((edgeZonePx - y) / edgeZonePx).coerceIn(0.15f, 1f)
                y > h - edgeZonePx -> maxScrollPerFramePx * ((y - (h - edgeZonePx)) / edgeZonePx).coerceIn(0.15f, 1f)
                else -> 0f
            }
            if (delta != 0f) {
                val scrolled = if (latestIsGridView) {
                    gridState.scrollBy(delta)
                } else {
                    listState.scrollBy(delta)
                }
                if (scrolled != 0f) {
                    val startIdx = dragStartIndex
                    if (startIdx != null) {
                        val hitIdx = if (latestIsGridView) {
                            hitTestGridItemIndex(gridState, activeDragPosition)
                        } else {
                            hitTestListItemIndex(listState, activeDragPosition)
                        }
                        if (hitIdx != null) {
                            applyContiguousRangeSelection(startIdx, hitIdx, dragBaseSelectedIds)
                        }
                    }
                }
            }
            delay(16L)
        }
    }

    fun shareSelectedDocuments(targets: List<DocumentEntity>) {
        if (targets.isEmpty()) return
        scope.launch {
            try {
                val resolved = mutableListOf<Pair<DocumentEntity, Uri>>()
                for (doc in targets) {
                    val file = if (doc.isEncryptedVault) {
                        container.repository.decryptVaultDocumentToTemp(doc)
                    } else {
                        File(doc.filePath)
                    }
                    if (file.exists()) {
                        resolved.add(doc to container.fileManager.getFileProviderUri(file))
                    }
                }
                if (resolved.isEmpty()) {
                    errorBanner = "Selected file(s) could not be found on device."
                    return@launch
                }

                val shareIntent = if (resolved.size == 1) {
                    val (doc, uri) = resolved.first()
                    val mime = doc.mimeType.ifBlank {
                        if (doc.name.endsWith(".pdf", ignoreCase = true)) "application/pdf" else "*/*"
                    }
                    Intent(Intent.ACTION_SEND).apply {
                        type = mime
                        putExtra(Intent.EXTRA_STREAM, uri)
                        putExtra(Intent.EXTRA_SUBJECT, doc.name)
                        clipData = ClipData.newRawUri(doc.name, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                } else {
                    val uris = ArrayList<Uri>(resolved.map { it.second })
                    val allPdf = resolved.all { (doc, _) ->
                        doc.mimeType.contains("pdf", ignoreCase = true) ||
                            doc.name.endsWith(".pdf", ignoreCase = true)
                    }
                    val clip = ClipData.newRawUri(resolved.first().first.name, uris.first()).apply {
                        for (i in 1 until uris.size) {
                            addItem(ClipData.Item(uris[i]))
                        }
                    }
                    Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                        type = if (allPdf) "application/pdf" else "*/*"
                        putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                        putExtra(Intent.EXTRA_SUBJECT, "${uris.size} documents from SF PDF Tools")
                        clipData = clip
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                }
                val chooserTitle = if (resolved.size == 1) {
                    "Share ${resolved.first().first.name}"
                } else {
                    "Share ${resolved.size} Documents"
                }
                val chooser = Intent.createChooser(shareIntent, chooserTitle).apply {
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(chooser)
            } catch (e: Exception) {
                errorBanner = e.localizedMessage ?: "Failed to share selected documents."
            }
        }
    }

    BackHandler(enabled = multiSelectMode) {
        multiSelectMode = false
        selectedIds = emptySet()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    if (multiSelectMode) {
                        Text("${selectedIds.size} Selected")
                    } else {
                        Text("Documents", style = SfScreenHeadingTextStyle, color = sfHeadingColor())
                    }
                },
                actions = {
                    if (multiSelectMode) {
                        val allVisibleSelected = filteredDocs.isNotEmpty() &&
                            filteredDocs.all { it.id in selectedIds }
                        IconButton(
                            onClick = {
                                selectedIds = if (allVisibleSelected) {
                                    emptySet()
                                } else {
                                    filteredDocs.map { it.id }.toSet()
                                }
                            },
                            enabled = filteredDocs.isNotEmpty(),
                            modifier = Modifier.testTag("fm_select_all_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SelectAll,
                                contentDescription = if (allVisibleSelected) "Deselect all" else "Select all"
                            )
                        }
                        IconButton(
                            onClick = {
                                val targets = filteredDocs.filter { it.id in selectedIds }
                                shareSelectedDocuments(targets)
                            },
                            enabled = selectedIds.isNotEmpty(),
                            modifier = Modifier.testTag("fm_share_selected_btn")
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = "Share selected")
                        }
                        IconButton(
                            onClick = {
                                val targets = filteredDocs.filter { it.id in selectedIds }
                                if (targets.isNotEmpty()) deleteConfirmDocs = targets
                            },
                            enabled = selectedIds.isNotEmpty(),
                            modifier = Modifier.testTag("fm_delete_selected_btn")
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete selected")
                        }
                        IconButton(
                            onClick = { multiSelectMode = false; selectedIds = emptySet() },
                            modifier = Modifier.testTag("fm_close_multiselect_btn")
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "Exit multi-select")
                        }
                    } else {
                        IconButton(
                            onClick = { showSearchField = !showSearchField },
                            modifier = Modifier.testTag("fm_search_btn")
                        ) {
                            Icon(Icons.Filled.Search, contentDescription = "Search documents")
                        }
                        IconButton(
                            onClick = { showCreateFolderDialog = true },
                            modifier = Modifier.testTag("fm_new_folder_btn")
                        ) {
                            Icon(Icons.Filled.CreateNewFolder, contentDescription = "Create folder")
                        }
                        IconButton(
                            onClick = { multiSelectMode = true },
                            modifier = Modifier.testTag("fm_multiselect_btn")
                        ) {
                            Icon(Icons.Filled.CheckBox, contentDescription = "Multi-select")
                        }
                        IconButton(
                            onClick = { scope.launch { container.preferences.setGridView(!settings.isGridView) } },
                            modifier = Modifier.testTag("fm_view_toggle_btn")
                        ) {
                            Icon(
                                imageVector = if (settings.isGridView) Icons.Filled.ViewList else Icons.Filled.GridView,
                                contentDescription = "Toggle grid or list view"
                            )
                        }
                        IconButton(
                            onClick = { showSortMenu = true },
                            modifier = Modifier.testTag("fm_sort_btn")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = "Sort documents")
                        }
                        DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                            DocSortOrder.entries.forEach { order ->
                                DropdownMenuItem(
                                    text = { Text(order.label) },
                                    onClick = { sortOrder = order; showSortMenu = false }
                                )
                            }
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    importDocLauncher.launch(arrayOf("application/pdf", "image/*", "text/plain", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"))
                },
                modifier = Modifier.testTag("fm_import_fab")
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Import file via SAF")
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            errorBanner?.let { SfStatusBanner(message = it, isError = true, onDismiss = { errorBanner = null }) }
            statusBanner?.let { SfStatusBanner(message = it, isError = false, onDismiss = { statusBanner = null }) }

            if (showSearchField) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search local documents…") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("fm_search_input")
                )
            }

            // Filter Tabs
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(DocFilterTab.entries) { tab ->
                    FilterChip(
                        selected = activeTab == tab,
                        onClick = {
                            if (tab == DocFilterTab.VAULT) {
                                if (!vaultUnlocked && settings.isPinLockEnabled && container.pinBiometricManager.hasPinConfigured()) {
                                    showVaultUnlockDialog = true
                                } else {
                                    vaultUnlocked = true
                                    activeTab = tab
                                }
                            } else {
                                vaultUnlocked = false
                                activeTab = tab
                            }
                        },
                        label = { Text(tab.label) },
                        leadingIcon = if (tab == DocFilterTab.VAULT) {
                            { Icon(if (vaultUnlocked) Icons.Filled.LockOpen else Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null,
                        modifier = Modifier.testTag("fm_tab_${tab.name.lowercase()}")
                    )
                }
            }

            // Folders Strip (in All tab)
            if (activeTab == DocFilterTab.ALL && folders.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = selectedFolderId == null,
                            onClick = { selectedFolderId = null },
                            label = { Text("All Folders") }
                        )
                    }
                    items(folders, key = { it.id }) { folder ->
                        FilterChip(
                            selected = selectedFolderId == folder.id,
                            onClick = { selectedFolderId = if (selectedFolderId == folder.id) null else folder.id },
                            leadingIcon = { Icon(Icons.Filled.Folder, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text(folder.name) }
                        )
                    }
                }
            }

            // Documents List or Grid
            if (filteredDocs.isEmpty()) {
                SfEmptyDocumentsCard(
                    title = if (activeTab == DocFilterTab.VAULT) "Encrypted Private Vault is empty" else "No documents here",
                    subtitle = if (activeTab == DocFilterTab.VAULT) {
                        "Files moved to the Private Vault are encrypted on-device with Android Keystore AES-256-GCM."
                    } else {
                        "Tap + to import a PDF via Storage Access Framework or scan a paper document offline."
                    },
                    primaryActionLabel = "Scan Document",
                    onPrimaryAction = onOpenScanner,
                    secondaryActionLabel = "Import File",
                    onSecondaryAction = {
                        importDocLauncher.launch(arrayOf("application/pdf", "image/*", "text/plain"))
                    }
                )
            } else if (settings.isGridView) {
                LazyVerticalGrid(
                    state = gridState,
                    userScrollEnabled = !isDragSelecting,
                    columns = GridCells.Adaptive(minSize = 156.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 84.dp),
                    modifier = Modifier
                        .weight(1f)
                        .onSizeChanged { containerHeightPx = it.height.toFloat() }
                        .pointerInput(Unit) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { offset ->
                                    val startIdx = hitTestGridItemIndex(gridState, offset) ?: return@detectDragGesturesAfterLongPress
                                    if (startIdx !in latestFilteredDocs.indices) return@detectDragGesturesAfterLongPress
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    val baseIds = latestSelectedIds
                                    dragBaseSelectedIds = baseIds
                                    dragStartIndex = startIdx
                                    activeDragPosition = offset
                                    multiSelectMode = true
                                    isDragSelecting = true
                                    applyContiguousRangeSelection(startIdx, startIdx, baseIds)
                                },
                                onDrag = { change, _ ->
                                    val startIdx = dragStartIndex ?: return@detectDragGesturesAfterLongPress
                                    change.consume()
                                    activeDragPosition = change.position
                                    val currentIdx = hitTestGridItemIndex(gridState, change.position)
                                    if (currentIdx != null) {
                                        applyContiguousRangeSelection(startIdx, currentIdx, dragBaseSelectedIds)
                                    }
                                },
                                onDragEnd = {
                                    isDragSelecting = false
                                    dragStartIndex = null
                                    lastLongPressEndedAtMs = System.currentTimeMillis()
                                },
                                onDragCancel = {
                                    isDragSelecting = false
                                    dragStartIndex = null
                                    lastLongPressEndedAtMs = System.currentTimeMillis()
                                }
                            )
                        }
                ) {
                    items(filteredDocs, key = { it.id }) { doc ->
                        val isSelected = doc.id in selectedIds
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(
                                if (isSelected) 2.dp else 1.dp,
                                if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                            ),
                            colors = CardDefaults.cardColors(
                                containerColor = if (isSelected) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                } else {
                                    MaterialTheme.colorScheme.surface
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (System.currentTimeMillis() - lastLongPressEndedAtMs < 250L) return@clickable
                                    if (multiSelectMode) {
                                        selectedIds = if (isSelected) selectedIds - doc.id else selectedIds + doc.id
                                    } else {
                                        openDocHandler(doc, onOpenReader) { activeActionDoc = doc }
                                    }
                                }
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = if (doc.isEncryptedVault) Icons.Filled.Lock else Icons.Filled.FileOpen,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(30.dp)
                                )
                                Text(
                                    doc.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    "${DocumentFileManager.formatFileSize(doc.fileSizeBytes)} • ${doc.pageCount} pg",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                TextButton(
                                    onClick = { activeActionDoc = doc },
                                    contentPadding = PaddingValues(0.dp)
                                ) {
                                    Text("Options")
                                }
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    userScrollEnabled = !isDragSelecting,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 84.dp),
                    modifier = Modifier
                        .weight(1f)
                        .onSizeChanged { containerHeightPx = it.height.toFloat() }
                        .pointerInput(Unit) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { offset ->
                                    val startIdx = hitTestListItemIndex(listState, offset) ?: return@detectDragGesturesAfterLongPress
                                    if (startIdx !in latestFilteredDocs.indices) return@detectDragGesturesAfterLongPress
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    val baseIds = latestSelectedIds
                                    dragBaseSelectedIds = baseIds
                                    dragStartIndex = startIdx
                                    activeDragPosition = offset
                                    multiSelectMode = true
                                    isDragSelecting = true
                                    applyContiguousRangeSelection(startIdx, startIdx, baseIds)
                                },
                                onDrag = { change, _ ->
                                    val startIdx = dragStartIndex ?: return@detectDragGesturesAfterLongPress
                                    change.consume()
                                    activeDragPosition = change.position
                                    val currentIdx = hitTestListItemIndex(listState, change.position)
                                    if (currentIdx != null) {
                                        applyContiguousRangeSelection(startIdx, currentIdx, dragBaseSelectedIds)
                                    }
                                },
                                onDragEnd = {
                                    isDragSelecting = false
                                    dragStartIndex = null
                                    lastLongPressEndedAtMs = System.currentTimeMillis()
                                },
                                onDragCancel = {
                                    isDragSelecting = false
                                    dragStartIndex = null
                                    lastLongPressEndedAtMs = System.currentTimeMillis()
                                }
                            )
                        }
                ) {
                    items(filteredDocs, key = { it.id }) { doc ->
                        val isSelected = doc.id in selectedIds
                        SfDocumentRowCard(
                            doc = doc,
                            selected = isSelected,
                            onOpen = {
                                if (System.currentTimeMillis() - lastLongPressEndedAtMs < 250L) return@SfDocumentRowCard
                                if (multiSelectMode) {
                                    selectedIds = if (isSelected) selectedIds - doc.id else selectedIds + doc.id
                                } else {
                                    openDocHandler(doc, onOpenReader) { activeActionDoc = doc }
                                }
                            },
                            onToggleFavorite = { scope.launch { container.repository.toggleFavorite(doc) } },
                            onMoreClick = { activeActionDoc = doc }
                        )
                    }
                }
            }
        }
    }

    // Document Options Action Dialog
    activeActionDoc?.let { doc ->
        val isPdf = doc.mimeType.contains("pdf", true) || doc.name.endsWith(".pdf", true)
        AlertDialog(
            onDismissRequest = { activeActionDoc = null },
            title = { Text(doc.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (isPdf) {
                        DocActionRow("Open in PDF Reader") { activeActionDoc = null; onOpenReader(doc.id) }
                        if (!doc.isEncryptedVault) {
                            DocActionRow("Edit & Sign PDF") { activeActionDoc = null; onOpenEditor(doc.id) }
                            DocActionRow("Analyze with Optional AI") { activeActionDoc = null; onOpenAi(doc.id) }
                        }
                    }
                    DocActionRow("Rename") { activeActionDoc = null; renameDocTarget = doc }
                    if (!doc.isEncryptedVault) {
                        DocActionRow("Copy Document") {
                            activeActionDoc = null
                            scope.launch {
                                val copy = container.repository.copyDocument(doc)
                                statusBanner = "Created copy ${copy.name}"
                            }
                        }
                        DocActionRow("Move to Folder") { activeActionDoc = null; moveDocTarget = doc }
                        DocActionRow("Encrypt & Move to Private Vault") {
                            activeActionDoc = null
                            scope.launch {
                                try {
                                    container.repository.moveDocumentToEncryptedVault(doc)
                                    statusBanner = "${doc.name} encrypted with AES-256-GCM into Private Vault"
                                } catch (e: Exception) {
                                    errorBanner = e.localizedMessage
                                }
                            }
                        }
                    } else {
                        DocActionRow("Decrypt & Restore from Vault") {
                            activeActionDoc = null
                            scope.launch {
                                try {
                                    container.repository.restoreDocumentFromVault(doc)
                                    statusBanner = "Restored ${doc.name} to standard Documents"
                                } catch (e: Exception) {
                                    errorBanner = e.localizedMessage
                                }
                            }
                        }
                    }
                    DocActionRow("Share File") {
                        activeActionDoc = null
                        scope.launch {
                            val file = if (doc.isEncryptedVault) container.repository.decryptVaultDocumentToTemp(doc) else File(doc.filePath)
                            val intent = container.fileManager.createShareIntent(file, doc.mimeType)
                            context.startActivity(Intent.createChooser(intent, "Share ${doc.name}"))
                        }
                    }
                    DocActionRow("Export via Storage Access Framework") {
                        activeActionDoc = null
                        exportPendingDoc = doc
                        exportDocLauncher.launch(doc.name)
                    }
                    DocActionRow("Delete Permanently", isDestructive = true) {
                        activeActionDoc = null
                        deleteConfirmDocs = listOf(doc)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { activeActionDoc = null }) { Text("Close") }
            }
        )
    }

    // Create Folder Dialog
    if (showCreateFolderDialog) {
        var folderName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateFolderDialog = false },
            title = { Text("Create Local Folder") },
            text = {
                OutlinedTextField(
                    value = folderName,
                    onValueChange = { folderName = it },
                    label = { Text("Folder Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("fm_folder_name_input")
                )
            },
            confirmButton = {
                Button(
                    enabled = folderName.isNotBlank(),
                    onClick = {
                        scope.launch {
                            container.repository.createFolder(folderName)
                            statusBanner = "Created folder \"$folderName\""
                            showCreateFolderDialog = false
                        }
                    },
                    modifier = Modifier.testTag("fm_folder_confirm")
                ) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showCreateFolderDialog = false }) { Text("Cancel") } }
        )
    }

    // Rename Document Dialog
    renameDocTarget?.let { doc ->
        var newName by remember(doc.id) { mutableStateOf(doc.name.substringBeforeLast('.')) }
        AlertDialog(
            onDismissRequest = { renameDocTarget = null },
            title = { Text("Rename Document") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("New Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    enabled = newName.isNotBlank(),
                    onClick = {
                        scope.launch {
                            container.repository.renameDocument(doc, newName)
                            statusBanner = "Renamed document"
                            renameDocTarget = null
                        }
                    }
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { renameDocTarget = null }) { Text("Cancel") } }
        )
    }

    // Move to Folder Dialog
    moveDocTarget?.let { doc ->
        AlertDialog(
            onDismissRequest = { moveDocTarget = null },
            title = { Text("Move \"${doc.name}\"") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    DocActionRow("Root (No Folder)") {
                        scope.launch { container.repository.moveDocumentToFolder(doc.id, null) }
                        moveDocTarget = null
                        statusBanner = "Moved to Root"
                    }
                    folders.forEach { folder ->
                        DocActionRow("Folder: ${folder.name}") {
                            scope.launch { container.repository.moveDocumentToFolder(doc.id, folder.id) }
                            moveDocTarget = null
                            statusBanner = "Moved to ${folder.name}"
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { moveDocTarget = null }) { Text("Close") } }
        )
    }

    // Delete Confirmation Dialog
    if (deleteConfirmDocs.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { deleteConfirmDocs = emptyList() },
            title = { Text("Delete ${deleteConfirmDocs.size} File(s)?") },
            text = { Text("This permanently removes the selected local file(s) from SF PDF Tools storage.") },
            confirmButton = {
                Button(
                    onClick = {
                        val targets = deleteConfirmDocs
                        deleteConfirmDocs = emptyList()
                        multiSelectMode = false
                        selectedIds = emptySet()
                        scope.launch {
                            targets.forEach { container.repository.deleteDocument(it) }
                            statusBanner = "Deleted ${targets.size} file(s)"
                        }
                    }
                ) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleteConfirmDocs = emptyList() }) { Text("Cancel") } }
        )
    }

    if (showVaultUnlockDialog) {
        PinUnlockDialog(
            pinManager = container.pinBiometricManager,
            title = "Unlock Encrypted Private Vault",
            biometricEnabled = settings.isBiometricEnabled,
            onDismiss = { showVaultUnlockDialog = false },
            onUnlocked = {
                showVaultUnlockDialog = false
                vaultUnlocked = true
                activeTab = DocFilterTab.VAULT
            }
        )
    }
}

private fun openDocHandler(
    doc: DocumentEntity,
    onOpenReader: (Long) -> Unit,
    onFallbackOptions: () -> Unit
) {
    if (doc.mimeType.contains("pdf", true) || doc.name.endsWith(".pdf", true)) {
        onOpenReader(doc.id)
    } else {
        onFallbackOptions()
    }
}

private fun hitTestListItemIndex(
    listState: LazyListState,
    pointerOffset: Offset
): Int? {
    val visible = listState.layoutInfo.visibleItemsInfo
    if (visible.isEmpty()) return null
    val padTop = listState.layoutInfo.beforeContentPadding
    val y = pointerOffset.y
    val direct = visible.firstOrNull { item ->
        val top = (item.offset + padTop).toFloat()
        val bottom = top + item.size.toFloat()
        y in top..bottom
    }
    if (direct != null) return direct.index

    // Smoothly bridge spacing gaps or edge overscroll to the closest visible row
    return visible.minByOrNull { item ->
        val center = (item.offset + padTop) + item.size / 2f
        abs(y - center)
    }?.index
}

private fun hitTestGridItemIndex(
    gridState: LazyGridState,
    pointerOffset: Offset
): Int? {
    val visible = gridState.layoutInfo.visibleItemsInfo
    if (visible.isEmpty()) return null
    val padTop = gridState.layoutInfo.beforeContentPadding
    val x = pointerOffset.x
    val y = pointerOffset.y
    val direct = visible.firstOrNull { item ->
        val left = item.offset.x.toFloat()
        val top = (item.offset.y + padTop).toFloat()
        val right = left + item.size.width.toFloat()
        val bottom = top + item.size.height.toFloat()
        x in left..right && y in top..bottom
    }
    if (direct != null) return direct.index

    // Smoothly bridge grid spacing gaps or edge overscroll to the closest visible card
    return visible.minByOrNull { item ->
        val cx = item.offset.x + item.size.width / 2f
        val cy = (item.offset.y + padTop) + item.size.height / 2f
        hypot((x - cx).toDouble(), (y - cy).toDouble())
    }?.index
}

@Composable
private fun DocActionRow(
    label: String,
    isDestructive: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (isDestructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
        )
    }
}
