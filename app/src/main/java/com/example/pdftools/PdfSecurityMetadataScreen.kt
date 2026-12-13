package com.example.pdftools

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.core.SfEditorContainer
import com.example.core.database.DocumentEntity
import com.example.core.storage.ExportOutputFormat
import com.example.core.storage.ExportSource
import com.example.core.storage.ExportSourceKind
import com.example.core.ui.InSectionResultExportSheet
import com.example.core.ui.SfStatusBanner
import com.example.core.ui.takePersistableReadPermissionSafe
import com.example.ui.theme.BrandBorderLight
import com.example.ui.theme.ExamLavender100
import com.example.ui.theme.ExamPurple700
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SecurityActionPurple
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfSecurityMetadataScreen(
    tool: SecurityMetadataTool,
    initialDocumentId: Long,
    container: SfEditorContainer,
    onBack: () -> Unit,
    onOpenReader: (Long) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var currentDoc by remember { mutableStateOf<DocumentEntity?>(null) }
    var inspection by remember { mutableStateOf<PdfSecurityInspectionResult?>(null) }
    var isInspecting by remember { mutableStateOf(true) }
    var isProcessing by remember { mutableStateOf(false) }
    var errorBanner by remember { mutableStateOf<String?>(null) }
    var completedSavedDoc by remember { mutableStateOf<DocumentEntity?>(null) }

    // Lock PDF state
    var lockPassword by remember { mutableStateOf("") }
    var lockConfirmPassword by remember { mutableStateOf("") }
    var showLockPassword by remember { mutableStateOf(false) }
    var showLockConfirmPassword by remember { mutableStateOf(false) }
    var useSeparateOwnerPassword by remember { mutableStateOf(false) }
    var ownerPassword by remember { mutableStateOf("") }
    var showOwnerPassword by remember { mutableStateOf(false) }
    var encryptionKeyBits by remember { mutableIntStateOf(128) }
    var allowPrint by remember { mutableStateOf(true) }
    var allowCopy by remember { mutableStateOf(false) }
    var allowModify by remember { mutableStateOf(false) }

    // Unlock PDF state
    var unlockPassword by remember { mutableStateOf("") }
    var showUnlockPassword by remember { mutableStateOf(false) }
    var unlockInlineError by remember { mutableStateOf<String?>(null) }

    // Edit Metadata state
    var metaTitle by remember { mutableStateOf("") }
    var metaAuthor by remember { mutableStateOf("") }
    var metaSubject by remember { mutableStateOf("") }
    var metaKeywords by remember { mutableStateOf("") }
    var metaCreator by remember { mutableStateOf("") }

    suspend fun loadAndInspectDocument(doc: DocumentEntity) {
        currentDoc = doc
        isInspecting = true
        errorBanner = null
        unlockInlineError = null
        val file = File(doc.filePath)
        if (!file.exists()) {
            inspection = null
            errorBanner = "Selected PDF file could not be found."
            isInspecting = false
            return
        }
        val result = PdfToolkitEngine.inspectPdfSecurityAndMetadata(file)
        inspection = result
        if (tool == SecurityMetadataTool.EDIT_METADATA) {
            metaTitle = result.metadata.title
            metaAuthor = result.metadata.author
            metaSubject = result.metadata.subject
            metaKeywords = result.metadata.keywords
            metaCreator = result.metadata.creator
        }
        isInspecting = false
    }

    LaunchedEffect(initialDocumentId) {
        isInspecting = true
        val loaded = container.repository.getDocumentById(initialDocumentId)
        if (loaded != null) {
            loadAndInspectDocument(loaded)
        } else {
            errorBanner = "Could not load selected PDF."
            isInspecting = false
        }
    }

    val changeFileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            context.takePersistableReadPermissionSafe(uri)
            scope.launch {
                isInspecting = true
                errorBanner = null
                try {
                    val freshDoc = container.repository.importFromSafUri(uri)
                    lockPassword = ""
                    lockConfirmPassword = ""
                    ownerPassword = ""
                    unlockPassword = ""
                    unlockInlineError = null
                    loadAndInspectDocument(freshDoc)
                } catch (e: Exception) {
                    errorBanner = e.localizedMessage ?: "Failed to load selected PDF."
                    isInspecting = false
                }
            }
        }
    }

    BackHandler(onBack = onBack)

    val lockPasswordMismatch = lockConfirmPassword.isNotEmpty() && lockPassword != lockConfirmPassword
    val isPrimaryActionEnabled = when (tool) {
        SecurityMetadataTool.LOCK_PDF -> {
            currentDoc != null &&
                !isInspecting &&
                !isProcessing &&
                inspection?.requiresOpenPassword != true &&
                lockPassword.isNotEmpty() &&
                lockPassword == lockConfirmPassword &&
                (!useSeparateOwnerPassword || ownerPassword.isNotEmpty())
        }
        SecurityMetadataTool.UNLOCK_PDF -> {
            currentDoc != null &&
                !isInspecting &&
                !isProcessing &&
                (unlockPassword.isNotEmpty() || inspection?.requiresOpenPassword == false)
        }
        SecurityMetadataTool.EDIT_METADATA -> {
            currentDoc != null &&
                !isInspecting &&
                !isProcessing &&
                inspection?.requiresOpenPassword != true
        }
    }

    fun executePrimaryAction() {
        val doc = currentDoc ?: return
        val srcFile = File(doc.filePath)
        val stem = doc.name.substringBeforeLast('.')
        scope.launch {
            isProcessing = true
            errorBanner = null
            unlockInlineError = null
            try {
                val fm = container.fileManager
                val repo = container.repository
                val saved: DocumentEntity = when (tool) {
                    SecurityMetadataTool.LOCK_PDF -> {
                        val out = fm.createUniqueFile(fm.documentsDir, "${stem}_Locked", "pdf")
                        val pages = PdfToolkitEngine.addPasswordProtection(
                            inputFile = srcFile,
                            userPassword = lockPassword,
                            ownerPassword = if (useSeparateOwnerPassword) ownerPassword else lockPassword,
                            allowPrint = allowPrint,
                            allowCopy = allowCopy,
                            allowModify = allowModify,
                            outputFile = out,
                            encryptionKeyLengthBits = encryptionKeyBits
                        )
                        repo.registerLocalFile(out, out.name, "application/pdf", pages)
                    }

                    SecurityMetadataTool.UNLOCK_PDF -> {
                        val out = fm.createUniqueFile(fm.documentsDir, "${stem}_Unlocked", "pdf")
                        val pages = PdfToolkitEngine.removePasswordProtection(
                            inputFile = srcFile,
                            currentPassword = unlockPassword,
                            outputFile = out
                        )
                        repo.registerLocalFile(out, out.name, "application/pdf", pages)
                    }

                    SecurityMetadataTool.EDIT_METADATA -> {
                        val out = fm.createUniqueFile(fm.documentsDir, "${stem}_Metadata", "pdf")
                        val pages = PdfToolkitEngine.updateMetadata(
                            inputFile = srcFile,
                            title = metaTitle,
                            author = metaAuthor,
                            subject = metaSubject,
                            keywords = metaKeywords,
                            outputFile = out,
                            creator = metaCreator
                        )
                        repo.registerLocalFile(out, out.name, "application/pdf", pages)
                    }
                }
                completedSavedDoc = saved
            } catch (e: IllegalArgumentException) {
                if (tool == SecurityMetadataTool.UNLOCK_PDF) {
                    unlockInlineError = e.localizedMessage ?: "Incorrect password. Please try again."
                } else {
                    errorBanner = e.localizedMessage ?: "Operation failed."
                }
            } catch (e: Exception) {
                errorBanner = e.localizedMessage ?: "Operation failed."
            } finally {
                isProcessing = false
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("sec_ws_back_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                title = {
                    Text(
                        text = tool.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                },
                actions = {
                    Surface(
                        onClick = { changeFileLauncher.launch(arrayOf("application/pdf")) },
                        shape = RoundedCornerShape(20.dp),
                        color = ExamLavender100,
                        border = BorderStroke(1.dp, SecurityActionPurple.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .padding(end = 12.dp)
                            .testTag("sec_ws_change_file_btn")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.FolderOpen,
                                contentDescription = null,
                                tint = ExamPurple700,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Change File",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = ExamPurple700
                            )
                        }
                    }
                }
            )
        },
        bottomBar = {
            Surface(
                tonalElevation = 4.dp,
                shadowElevation = 6.dp,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, BrandBorderLight),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Button(
                        onClick = ::executePrimaryAction,
                        enabled = isPrimaryActionEnabled,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SecurityActionPurple,
                            contentColor = PureWhite
                        ),
                        contentPadding = PaddingValues(vertical = 14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("sec_ws_primary_action_btn")
                    ) {
                        if (isProcessing) {
                            CircularProgressIndicator(
                                color = PureWhite,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Text("Processing PDF…", fontWeight = FontWeight.SemiBold)
                        } else {
                            val btnIcon = when (tool) {
                                SecurityMetadataTool.LOCK_PDF -> Icons.Filled.Lock
                                SecurityMetadataTool.UNLOCK_PDF -> Icons.Filled.LockOpen
                                SecurityMetadataTool.EDIT_METADATA -> Icons.Filled.Save
                            }
                            Icon(btnIcon, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(tool.primaryActionLabel, fontWeight = FontWeight.SemiBold)
                        }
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
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            errorBanner?.let { err ->
                SfStatusBanner(message = err, isError = true, onDismiss = { errorBanner = null })
            }

            currentDoc?.let { doc ->
                SecurityFileInfoCard(
                    doc = doc,
                    inspection = inspection,
                    isInspecting = isInspecting
                )
            }

            when (tool) {
                SecurityMetadataTool.LOCK_PDF -> {
                    if (inspection?.requiresOpenPassword == true) {
                        SfStatusBanner(
                            message = "This PDF already requires a password to open. Unlock it first using Unlock PDF or choose another file.",
                            isError = true,
                            onDismiss = {}
                        )
                    }

                    // Password Card
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Lock,
                                    contentDescription = null,
                                    tint = SecurityActionPurple,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "Password Protection",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            OutlinedTextField(
                                value = lockPassword,
                                onValueChange = { lockPassword = it },
                                label = { Text("Enter Password") },
                                placeholder = { Text("Required to open PDF") },
                                singleLine = true,
                                visualTransformation = if (showLockPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                trailingIcon = {
                                    IconButton(onClick = { showLockPassword = !showLockPassword }) {
                                        Icon(
                                            imageVector = if (showLockPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                            contentDescription = if (showLockPassword) "Hide password" else "Show password"
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("lock_password_input")
                            )

                            PasswordStrengthIndicator(password = lockPassword)

                            OutlinedTextField(
                                value = lockConfirmPassword,
                                onValueChange = { lockConfirmPassword = it },
                                label = { Text("Confirm Password") },
                                placeholder = { Text("Re-enter password") },
                                singleLine = true,
                                isError = lockPasswordMismatch,
                                supportingText = if (lockPasswordMismatch) {
                                    { Text("Passwords do not match") }
                                } else null,
                                visualTransformation = if (showLockConfirmPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                trailingIcon = {
                                    IconButton(onClick = { showLockConfirmPassword = !showLockConfirmPassword }) {
                                        Icon(
                                            imageVector = if (showLockConfirmPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                            contentDescription = if (showLockConfirmPassword) "Hide confirm password" else "Show confirm password"
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("lock_confirm_password_input")
                            )

                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Separate Permissions Owner Password",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = "Off uses the same password for both opening and permissions.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = useSeparateOwnerPassword,
                                    onCheckedChange = { useSeparateOwnerPassword = it },
                                    modifier = Modifier.testTag("lock_separate_owner_switch")
                                )
                            }

                            if (useSeparateOwnerPassword) {
                                OutlinedTextField(
                                    value = ownerPassword,
                                    onValueChange = { ownerPassword = it },
                                    label = { Text("Owner Password (Permissions)") },
                                    placeholder = { Text("Controls print, copy & edit permissions") },
                                    singleLine = true,
                                    visualTransformation = if (showOwnerPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                    trailingIcon = {
                                        IconButton(onClick = { showOwnerPassword = !showOwnerPassword }) {
                                            Icon(
                                                imageVector = if (showOwnerPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                                contentDescription = if (showOwnerPassword) "Hide owner password" else "Show owner password"
                                            )
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("lock_owner_password_input")
                                )
                            }
                        }
                    }

                    // Encryption & Permissions Card
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Shield,
                                    contentDescription = null,
                                    tint = SecurityActionPurple,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "Encryption & Permissions",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            Text(
                                text = "Encryption Strength",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                listOf(128 to "AES-128", 256 to "AES-256").forEach { (bits, label) ->
                                    FilterChip(
                                        selected = encryptionKeyBits == bits,
                                        onClick = { encryptionKeyBits = bits },
                                        label = {
                                            Text(
                                                text = if (bits == 128) "$label (Default)" else label,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = ExamLavender100,
                                            selectedLabelColor = ExamPurple700
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("lock_aes_$bits")
                                    )
                                }
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))

                            PermissionSwitchRow(
                                icon = Icons.Filled.Print,
                                title = "Allow Printing",
                                subtitle = "Readers can print this document",
                                checked = allowPrint,
                                onCheckedChange = { allowPrint = it },
                                testTagName = "lock_perm_print"
                            )

                            PermissionSwitchRow(
                                icon = Icons.Filled.ContentCopy,
                                title = "Allow Text & Image Copying",
                                subtitle = "Readers can copy text or extract graphics",
                                checked = allowCopy,
                                onCheckedChange = { allowCopy = it },
                                testTagName = "lock_perm_copy"
                            )

                            PermissionSwitchRow(
                                icon = Icons.Filled.Edit,
                                title = "Allow Editing / Annotations",
                                subtitle = "Readers can modify pages, forms, or comments",
                                checked = allowModify,
                                onCheckedChange = { allowModify = it },
                                testTagName = "lock_perm_edit"
                            )
                        }
                    }
                }

                SecurityMetadataTool.UNLOCK_PDF -> {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.LockOpen,
                                    contentDescription = null,
                                    tint = SecurityActionPurple,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "Remove PDF Password",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            if (inspection != null && !inspection!!.isEncrypted) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = ExamLavender100
                                ) {
                                    Text(
                                        text = "This PDF appears unencrypted. You can still save a clean unrestricted copy or tap Change File to pick a locked PDF.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ExamPurple700,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = unlockPassword,
                                onValueChange = {
                                    unlockPassword = it
                                    if (unlockInlineError != null) unlockInlineError = null
                                },
                                label = { Text("Enter Current PDF Password") },
                                placeholder = { Text("Document open or owner password") },
                                singleLine = true,
                                isError = unlockInlineError != null,
                                supportingText = unlockInlineError?.let { errMsg ->
                                    { Text(errMsg) }
                                },
                                visualTransformation = if (showUnlockPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                trailingIcon = {
                                    IconButton(onClick = { showUnlockPassword = !showUnlockPassword }) {
                                        Icon(
                                            imageVector = if (showUnlockPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                            contentDescription = if (showUnlockPassword) "Hide password" else "Show password"
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("unlock_password_input")
                            )

                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Info,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "All password requirements and print/copy/edit restrictions will be permanently removed in the newly saved unlocked PDF copy.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                SecurityMetadataTool.EDIT_METADATA -> {
                    if (inspection?.requiresOpenPassword == true) {
                        SfStatusBanner(
                            message = "This PDF is password-protected. Unlock it first via Unlock PDF or choose an unencrypted PDF.",
                            isError = true,
                            onDismiss = {}
                        )
                    }

                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Info,
                                        contentDescription = null,
                                        tint = SecurityActionPurple,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = "PDF Properties",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                TextButton(
                                    onClick = {
                                        metaTitle = ""
                                        metaAuthor = ""
                                        metaSubject = ""
                                        metaKeywords = ""
                                        metaCreator = ""
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    modifier = Modifier.testTag("meta_clear_all_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.DeleteSweep,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("Clear All Metadata", style = MaterialTheme.typography.labelMedium)
                                }
                            }

                            OutlinedTextField(
                                value = metaTitle,
                                onValueChange = { metaTitle = it },
                                label = { Text("Title") },
                                placeholder = { Text("Document title") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("meta_title_input")
                            )

                            OutlinedTextField(
                                value = metaAuthor,
                                onValueChange = { metaAuthor = it },
                                label = { Text("Author") },
                                placeholder = { Text("Author or organization") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("meta_author_input")
                            )

                            OutlinedTextField(
                                value = metaSubject,
                                onValueChange = { metaSubject = it },
                                label = { Text("Subject") },
                                placeholder = { Text("Brief document summary") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("meta_subject_input")
                            )

                            OutlinedTextField(
                                value = metaKeywords,
                                onValueChange = { metaKeywords = it },
                                label = { Text("Keywords") },
                                placeholder = { Text("e.g., report, invoice, 2026") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("meta_keywords_input")
                            )

                            OutlinedTextField(
                                value = metaCreator,
                                onValueChange = { metaCreator = it },
                                label = { Text("Creator") },
                                placeholder = { Text("e.g., SF PDF Tools") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("meta_creator_input")
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
        }
    }

    completedSavedDoc?.let { savedDoc ->
        val outFile = File(savedDoc.filePath)
        val successTitle = when (tool) {
            SecurityMetadataTool.LOCK_PDF -> "PDF Password Protected"
            SecurityMetadataTool.UNLOCK_PDF -> "PDF Unlocked Successfully"
            SecurityMetadataTool.EDIT_METADATA -> "PDF Metadata Updated"
        }
        InSectionResultExportSheet(
            source = ExportSource(
                title = successTitle,
                summary = "${savedDoc.name} • ${savedDoc.pageCount} page(s)",
                baseName = outFile.nameWithoutExtension,
                files = listOf(outFile),
                sourceKind = ExportSourceKind.PDF,
                defaultFormat = ExportOutputFormat.PDF,
                savedDocumentId = savedDoc.id,
                pageCount = savedDoc.pageCount,
                pdfPassword = if (tool == SecurityMetadataTool.LOCK_PDF) lockPassword else null
            ),
            container = container,
            onDismiss = { completedSavedDoc = null },
            onOpenInViewer = { id ->
                completedSavedDoc = null
                onOpenReader(id)
            }
        )
    }
}
