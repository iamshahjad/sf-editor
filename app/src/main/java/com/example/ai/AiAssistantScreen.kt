package com.example.ai

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.core.SfEditorContainer
import com.example.core.preferences.AppSettingsState
import com.example.core.ui.SfStatusBanner
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiAssistantScreen(
    initialDocumentId: Long?,
    container: SfEditorContainer,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val vm: AiDocumentViewModel = viewModel(factory = AiDocumentViewModel.Factory(container))
    val uiState by vm.state.collectAsStateWithLifecycle()
    val settings by container.preferences.settingsFlow.collectAsStateWithLifecycle(initialValue = AppSettingsState())
    val docs by container.repository.allDocuments.collectAsStateWithLifecycle(initialValue = emptyList())

    var questionInput by remember { mutableStateOf("") }
    var showDocPicker by remember { mutableStateOf(false) }
    var copiedNotice by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(initialDocumentId) {
        if (initialDocumentId != null && initialDocumentId > 0L) {
            vm.loadDocumentText(initialDocumentId)
        }
    }

    BackHandler(onBack = onBack)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Optional AI Assistant") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("ai_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        if (!settings.aiConsentAccepted || !settings.isAiFeatureEnabled) {
            // Explicit Opt-In Privacy Consent Gate — Zero automatic uploads!
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Filled.PrivacyTip,
                    contentDescription = "AI Privacy Notice",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.height(56.dp).width(56.dp)
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    text = "Optional Online AI Processing",
                    style = MaterialTheme.typography.headlineSmall
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.ai_privacy_disclosure),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(22.dp))
                Button(
                    onClick = {
                        scope.launch {
                            container.preferences.setAiEnabled(enabled = true, consentAccepted = true)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_accept_consent_btn")
                ) {
                    Icon(Icons.Filled.AutoAwesome, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Enable Optional Online AI")
                }
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onBack,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Stay 100% Offline")
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Transparent Online Disclosure Banner
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                ) {
                    Text(
                        text = "Online AI Active: Only text you submit below is sent externally. Disable anytime in Settings.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                copiedNotice?.let {
                    SfStatusBanner(message = it, isError = false, onDismiss = { copiedNotice = null })
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { showDocPicker = true },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ai_select_doc_btn")
                    ) {
                        Icon(Icons.Filled.Description, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (uiState.documentTitle.isBlank()) "Select Local PDF / TXT" else uiState.documentTitle,
                            maxLines = 1
                        )
                    }
                }

                OutlinedTextField(
                    value = uiState.extractedSourceText,
                    onValueChange = vm::updateSourceText,
                    label = { Text("Selected Content to Analyze") },
                    placeholder = { Text("Select a PDF above or paste text to summarize, translate, or ask questions…") },
                    minLines = 4,
                    maxLines = 7,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_source_text_input")
                )

                Text("One-Tap AI Actions", style = MaterialTheme.typography.titleMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(AiDocumentAction.entries) { action ->
                        FilterChip(
                            selected = false,
                            onClick = { vm.runAction(action) },
                            label = { Text(action.label) },
                            modifier = Modifier.testTag("ai_action_${action.name.lowercase()}")
                        )
                    }
                }

                // Live Streaming / Success / Error Output Card
                when (val s = uiState.aiState) {
                    is AiUiState.Loading -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.height(20.dp).width(20.dp), strokeWidth = 2.5.dp)
                            Text("Analyzing selected content…", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    is AiUiState.Error -> {
                        SfStatusBanner(message = s.message, isError = true)
                    }
                    is AiUiState.Streaming -> {
                        AiOutputCard(
                            title = "Generating Response…",
                            content = s.text,
                            onCopy = null
                        )
                    }
                    is AiUiState.Success -> {
                        AiOutputCard(
                            title = "AI Result",
                            content = s.text,
                            onCopy = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("SF PDF Tools AI", s.text))
                                copiedNotice = "Copied AI output to clipboard"
                            }
                        )
                    }
                    AiUiState.Idle -> Unit
                }

                // Interactive Q&A Chat Section
                Text("Ask Questions About This Document", style = MaterialTheme.typography.titleMedium)
                uiState.chatMessages.forEach { msg ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (msg.isUser) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                if (msg.isUser) "You" else "SF AI Assistant",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(msg.text, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = questionInput,
                        onValueChange = { questionInput = it },
                        placeholder = { Text("Ask a question about the document…") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ai_question_input")
                    )
                    IconButton(
                        onClick = {
                            val q = questionInput
                            questionInput = ""
                            vm.askQuestion(q)
                        },
                        enabled = questionInput.isNotBlank() && uiState.aiState !is AiUiState.Loading,
                        modifier = Modifier.testTag("ai_question_send_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send question")
                    }
                }
            }
        }
    }

    if (showDocPicker) {
        AlertDialog(
            onDismissRequest = { showDocPicker = false },
            title = { Text("Select Document to Extract Text") },
            text = {
                val eligible = docs.filter { it.name.endsWith(".pdf", true) || it.name.endsWith(".txt", true) }
                if (eligible.isEmpty()) {
                    Text("No local PDF or TXT documents found yet.")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        eligible.take(10).forEach { doc ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        showDocPicker = false
                                        vm.loadDocumentText(doc.id)
                                    }
                            ) {
                                Text(doc.name, modifier = Modifier.padding(12.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDocPicker = false }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun AiOutputCard(
    title: String,
    content: String,
    onCopy: (() -> Unit)?
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                if (onCopy != null) {
                    IconButton(onClick = onCopy) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = "Copy AI result")
                    }
                }
            }
            Text(content, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
