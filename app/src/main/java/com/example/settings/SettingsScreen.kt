package com.example.settings

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.SfEditorContainer
import com.example.core.preferences.AppSettingsState
import com.example.core.preferences.LocalAppLangStrings
import com.example.core.storage.DocumentFileManager
import com.example.core.ui.SfBrandMark
import com.example.core.ui.SfPrivacyPill
import com.example.core.ui.SfStatusBanner
import com.example.security.BiometricAvailability
import com.example.security.PinUnlockDialog
import com.example.security.findFragmentActivity
import com.example.ui.theme.ActiveGreenText
import com.example.ui.theme.BrandDarkBorder
import com.example.ui.theme.BrandDarkSurfaceVariant
import com.example.ui.theme.BrandDarkTextSecondary
import com.example.ui.theme.BrandSuccessDark
import com.example.ui.theme.EmeraldSoft
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SecurityActionPurple
import com.example.ui.theme.SlateSubtitle
import com.example.ui.theme.SoftLavenderCardBg
import com.example.ui.theme.SoftLavenderCardBorder
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.sfHeadingColor
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    container: SfEditorContainer,
    onOpenAiAssistant: () -> Unit,
    onOpenPrivacyTerms: () -> Unit = {}
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    val settings by container.preferences.settingsFlow.collectAsStateWithLifecycle(initialValue = AppSettingsState())
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    val langStrings = LocalAppLangStrings.current
    var tempSizeBytes by remember { mutableLongStateOf(0L) }
    var storageBreakdown by remember { mutableStateOf(StorageBreakdown()) }
    var permissionSnapshot by remember {
        mutableStateOf(SettingsPhase3Engine.inspectPermissions(context, container))
    }
    var isBackupBusy by remember { mutableStateOf(false) }
    var showNamingDialog by remember { mutableStateOf(false) }
    var showPinSetupDialog by remember { mutableStateOf(false) }
    var showDisablePinVerifyDialog by remember { mutableStateOf(false) }
    var pendingBiometricAfterPin by remember { mutableStateOf(false) }
    var showClearCacheConfirm by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var aboutExpanded by remember { mutableStateOf(false) }
    var openSourceExpanded by remember { mutableStateOf(false) }

    suspend fun refreshStorageStats() {
        val analyzed = SettingsPhase3Engine.analyzeStorage(container)
        storageBreakdown = analyzed
        tempSizeBytes = analyzed.tempCacheBytes
        permissionSnapshot = SettingsPhase3Engine.inspectPermissions(context, container)
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) {
            isBackupBusy = true
            errorMessage = null
            scope.launch {
                runCatching {
                    SettingsPhase3Engine.createLocalBackupZip(context, container, uri)
                }.onSuccess { summary ->
                    statusMessage = "Backup saved: ${summary.documentCount} document(s), ${summary.folderCount} folder(s)"
                }.onFailure { err ->
                    errorMessage = err.localizedMessage ?: "Failed to create backup archive."
                }
                isBackupBusy = false
            }
        }
    }

    val restoreBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            isBackupBusy = true
            errorMessage = null
            scope.launch {
                runCatching {
                    SettingsPhase3Engine.restoreLocalBackupZip(context, container, uri)
                }.onSuccess { summary ->
                    refreshStorageStats()
                    statusMessage = "Restored ${summary.restoredDocuments} document(s) & ${summary.restoredFolders} folder(s)"
                }.onFailure { err ->
                    errorMessage = err.localizedMessage ?: "Failed to restore backup archive."
                }
                isBackupBusy = false
            }
        }
    }

    LaunchedEffect(Unit) {
        refreshStorageStats()
    }

    val biometricAvailable = container.pinBiometricManager.canUseBiometrics()

    fun promptBiometricVerificationToEnable() {
        val availability = container.pinBiometricManager.getBiometricAvailability()
        if (availability != BiometricAvailability.AVAILABLE) {
            errorMessage = container.pinBiometricManager.biometricUnavailableMessage()
            return
        }
        val activity = context.findFragmentActivity()
        if (activity == null) {
            errorMessage = "Unable to launch biometric prompt from this context."
            return
        }
        container.pinBiometricManager.authenticateBiometric(
            activity = activity,
            title = "Enable Biometric Unlock",
            subtitle = "Verify your fingerprint or face to activate",
            negativeButtonText = "Cancel",
            onSuccess = {
                scope.launch {
                    container.preferences.setBiometricEnabled(true)
                    errorMessage = null
                    statusMessage = "Biometric unlock enabled"
                }
            },
            onCancel = {
                statusMessage = "Biometric verification cancelled"
            },
            onError = { msg ->
                errorMessage = msg
            }
        )
    }

    val subtitleColor = if (isDark) BrandDarkTextSecondary else SlateSubtitle
    val greenBg = if (isDark) BrandSuccessDark.copy(alpha = 0.18f) else EmeraldSoft
    val greenFg = if (isDark) BrandSuccessDark else ActiveGreenText

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp, bottom = 8.dp)
        ) {
            Text(
                text = langStrings.settingsHeader,
                fontSize = 21.sp,
                lineHeight = 25.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.2).sp,
                color = sfHeadingColor()
            )
        }

        errorMessage?.let {
            SfStatusBanner(message = it, isError = true, onDismiss = { errorMessage = null })
        }
        statusMessage?.let {
            SfStatusBanner(message = it, isError = false, onDismiss = { statusMessage = null })
        }

        // Top Compact "Set as Default PDF App" Lavender Banner
        DefaultPdfAppCard()

        // CARD 1 — Appearance (Compact inline 3-segment Light | Dark | System pill selector)
        CompactSettingsCard {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SettingsRowIconBadge(
                    icon = Icons.Filled.Palette,
                    contentDescription = "Color Theme"
                )
                Text(
                    text = "Color Theme",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = sfHeadingColor(),
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
                CompactThemeSegmentedPill(
                    selectedMode = settings.themeMode,
                    isDark = isDark,
                    onSelectMode = { mode ->
                        scope.launch { container.preferences.setThemeMode(mode) }
                    }
                )
            }
        }

        // Phase 3: App Language (EN / हिंदी) & Vault Screen Lock Timeout
        SettingsLanguageAndLockTimeoutCard(
            settings = settings,
            isDark = isDark,
            subtitleColor = subtitleColor,
            onSelectLanguage = { code ->
                scope.launch {
                    container.preferences.setAppLanguage(code)
                    statusMessage = if (code == "hi") "भाषा हिंदी में बदल गई" else "Language switched to English"
                }
            },
            onSelectLockTimeout = { mins ->
                scope.launch {
                    container.preferences.setVaultLockTimeoutMinutes(mins)
                    val label = when (mins) {
                        0 -> "Now"
                        -1 -> "Never"
                        else -> "${mins}m"
                    }
                    statusMessage = "Screen lock timeout: $label"
                }
            }
        )

        // Phase 3: Workflow & Export Preferences
        SettingsWorkflowPreferencesCard(
            settings = settings,
            isDark = isDark,
            subtitleColor = subtitleColor,
            onSelectSaveLocation = { loc ->
                scope.launch {
                    container.preferences.setDefaultSaveLocation(loc)
                    statusMessage = "Default save location: ${loc.label}"
                }
            },
            onSelectExportFormat = { fmt ->
                scope.launch {
                    container.preferences.setDefaultExportFormat(fmt)
                    statusMessage = "Default export format: $fmt"
                }
            },
            onSelectCompression = { lvl ->
                scope.launch {
                    container.preferences.setDefaultCompressionLevel(lvl)
                    statusMessage = "Default compression: ${lvl.label}"
                }
            },
            onToggleAutoSave = { enabled ->
                scope.launch { container.preferences.setAutoSaveEnabled(enabled) }
            },
            onEditNamingFormat = { showNamingDialog = true }
        )

        // CARD 2 — Security & Local Storage (4 Compact Rows Inside 1 Card)
        CompactSettingsCard {
            // Row 1: App PIN Lock
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SettingsRowIconBadge(
                    icon = Icons.Filled.Lock,
                    contentDescription = "App PIN Lock"
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "App PIN Lock",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = sfHeadingColor(),
                        maxLines = 1
                    )
                    Text(
                        text = "4–8 digit PIN on launch & Private Vault",
                        style = MaterialTheme.typography.bodySmall,
                        fontSize = 11.5.sp,
                        color = subtitleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Switch(
                    checked = settings.isPinLockEnabled,
                    onCheckedChange = { enable ->
                        errorMessage = null
                        if (enable) {
                            pendingBiometricAfterPin = false
                            showPinSetupDialog = true
                        } else {
                            if (container.pinBiometricManager.hasPinConfigured()) {
                                showDisablePinVerifyDialog = true
                            } else {
                                scope.launch {
                                    container.pinBiometricManager.clearPin()
                                    container.preferences.setPinLockEnabled(false)
                                    container.preferences.setBiometricEnabled(false)
                                    statusMessage = "App PIN lock disabled"
                                }
                            }
                        }
                    },
                    modifier = Modifier.testTag("settings_pin_switch")
                )
            }

            if (settings.isPinLockEnabled) {
                CompactRowDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable {
                            pendingBiometricAfterPin = false
                            showPinSetupDialog = true
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .testTag("settings_change_pin_row"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SettingsRowIconBadge(
                        icon = Icons.Filled.Key,
                        contentDescription = "Change Security PIN"
                    )
                    Text(
                        text = "Change Security PIN",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium,
                        color = if (isDark) MaterialTheme.colorScheme.primary else SecurityActionPurple,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = subtitleColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            CompactRowDivider()

            // Row 2: Biometric Unlock
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SettingsRowIconBadge(
                    icon = Icons.Filled.Fingerprint,
                    contentDescription = "Biometric Unlock"
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Biometric Unlock",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = sfHeadingColor(),
                        maxLines = 1
                    )
                    Text(
                        text = if (biometricAvailable) {
                            "Use fingerprint or face unlock"
                        } else {
                            "No biometric hardware enrolled"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        fontSize = 11.5.sp,
                        color = subtitleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Switch(
                    checked = settings.isBiometricEnabled,
                    onCheckedChange = { enabled ->
                        errorMessage = null
                        if (enabled) {
                            val availability = container.pinBiometricManager.getBiometricAvailability()
                            if (availability != BiometricAvailability.AVAILABLE) {
                                errorMessage = container.pinBiometricManager.biometricUnavailableMessage()
                            } else if (!settings.isPinLockEnabled || !container.pinBiometricManager.hasPinConfigured()) {
                                pendingBiometricAfterPin = true
                                showPinSetupDialog = true
                            } else {
                                promptBiometricVerificationToEnable()
                            }
                        } else {
                            scope.launch {
                                container.preferences.setBiometricEnabled(false)
                                statusMessage = "Biometric unlock disabled"
                            }
                        }
                    },
                    modifier = Modifier.testTag("settings_biometric_switch")
                )
            }

            CompactRowDivider()

            // Row 3: Android Keystore Encryption
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SettingsRowIconBadge(
                    icon = Icons.Filled.Shield,
                    contentDescription = "Android Keystore Encryption"
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Android Keystore Encryption",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = sfHeadingColor(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Private Vault documents",
                        style = MaterialTheme.typography.bodySmall,
                        fontSize = 11.5.sp,
                        color = subtitleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = greenBg
                ) {
                    Text(
                        text = "AES-256-GCM",
                        color = greenFg,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            CompactRowDivider()

            // Row 4: Clear Temporary Files
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SettingsRowIconBadge(
                    icon = Icons.Filled.CleaningServices,
                    contentDescription = "Clear Temporary Files"
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Clear Temporary Files",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = sfHeadingColor(),
                        maxLines = 1
                    )
                    Text(
                        text = DocumentFileManager.formatFileSize(tempSizeBytes),
                        style = MaterialTheme.typography.bodySmall,
                        fontSize = 11.5.sp,
                        color = subtitleColor,
                        maxLines = 1
                    )
                }
                OutlinedButton(
                    onClick = { showClearCacheConfirm = true },
                    shape = RoundedCornerShape(999.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .height(34.dp)
                        .testTag("settings_clear_cache_btn")
                ) {
                    Text(
                        text = "Clear",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // Phase 3: Storage Analyzer Card
        SettingsStorageAnalyzerCard(
            breakdown = storageBreakdown,
            subtitleColor = subtitleColor,
            onCleanCache = { showClearCacheConfirm = true }
        )

        // Phase 3: Local Backup & Restore Card
        SettingsBackupRestoreCard(
            subtitleColor = subtitleColor,
            isBusy = isBackupBusy,
            onExportBackup = {
                val stamp = java.text.SimpleDateFormat("yyyyMMdd_HHmm", java.util.Locale.US).format(java.util.Date())
                exportBackupLauncher.launch("SF_PDF_Tools_Backup_$stamp.zip")
            },
            onRestoreBackup = {
                restoreBackupLauncher.launch(arrayOf("application/zip", "application/octet-stream"))
            }
        )

        // Phase 3: Permission Manager Card
        SettingsPermissionManagerCard(
            snapshot = permissionSnapshot,
            isDark = isDark,
            subtitleColor = subtitleColor,
            onOpenAppSettings = { SettingsPhase3Engine.openAppDetailsSettings(context) },
            onOpenSecuritySettings = { SettingsPhase3Engine.openSystemSecuritySettings(context) }
        )

        // CARD 3 — Optional Online AI (2 Compact Rows Inside 1 Card)
        CompactSettingsCard {
            // Row 1: Online AI Document Assistant Toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SettingsRowIconBadge(
                    icon = Icons.Filled.AutoAwesome,
                    contentDescription = "Online AI Document Assistant"
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Online AI Document Assistant",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = sfHeadingColor(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Optional Gemini text actions",
                        style = MaterialTheme.typography.bodySmall,
                        fontSize = 11.5.sp,
                        color = subtitleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Switch(
                    checked = settings.isAiFeatureEnabled,
                    onCheckedChange = { enabled ->
                        scope.launch { container.preferences.setAiEnabled(enabled, if (enabled) true else null) }
                    },
                    modifier = Modifier.testTag("settings_ai_switch")
                )
            }

            CompactRowDivider()

            // Row 2: Open AI Assistant Workspace
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable(onClick = onOpenAiAssistant)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("settings_open_ai_workspace_row"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Open AI Assistant Workspace",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isDark) MaterialTheme.colorScheme.primary else SecurityActionPurple
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Open AI Assistant Workspace",
                    tint = if (isDark) MaterialTheme.colorScheme.primary else SecurityActionPurple,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // CARD 4 — About, Legal & Open-Source (3 Compact Rows Inside 1 Card — Zero Content Removed)
        CompactSettingsCard {
            // Row 1: Privacy Policy & Terms
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clickable(onClick = onOpenPrivacyTerms)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("settings_privacy_terms_row"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SettingsRowIconBadge(
                    icon = Icons.Filled.VerifiedUser,
                    contentDescription = "Privacy Policy and Terms"
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Privacy Policy & Terms",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = sfHeadingColor(),
                        maxLines = 1
                    )
                    Text(
                        text = "Offline privacy guarantee, permissions & terms",
                        style = MaterialTheme.typography.bodySmall,
                        fontSize = 11.5.sp,
                        color = subtitleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Open Privacy Policy and Terms",
                    tint = subtitleColor,
                    modifier = Modifier.size(20.dp)
                )
            }

            CompactRowDivider()

            // Row 2: About SF PDF Tools • v1.1 (Expandable Accordion — Default Collapsed)
            val aboutArrowRotation by animateFloatAsState(
                targetValue = if (aboutExpanded) 180f else 0f,
                animationSpec = tween(220),
                label = "about_arrow_rotation"
            )
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .clickable { aboutExpanded = !aboutExpanded }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .testTag("settings_about_accordion_row"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SfBrandMark(sizeDp = 34)
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "About SF PDF Tools • v1.2",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = sfHeadingColor(),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = greenBg
                        ) {
                            Text(
                                text = "Offline-First",
                                color = greenFg,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowDown,
                        contentDescription = if (aboutExpanded) "Collapse About SF PDF Tools" else "Expand About SF PDF Tools",
                        tint = subtitleColor,
                        modifier = Modifier
                            .size(20.dp)
                            .rotate(aboutArrowRotation)
                    )
                }

                AnimatedVisibility(
                    visible = aboutExpanded,
                    enter = expandVertically(animationSpec = tween(220)) + fadeIn(animationSpec = tween(180)),
                    exit = shrinkVertically(animationSpec = tween(200)) + fadeOut(animationSpec = tween(150))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.app_tagline),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = sfHeadingColor()
                        )
                        SfPrivacyPill(text = "Free Forever • No Subscriptions • Offline-First")
                        Text(
                            text = "All scanning, PDF reading, PDF editing, PDF tools, OCR, Exam Response Sheet Analyzer, Photo/Signature Resizers, and Keystore vault encryption run 100% locally on your Android device.",
                            style = MaterialTheme.typography.bodySmall,
                            color = subtitleColor,
                            lineHeight = 18.sp
                        )
                    }
                }
            }

            CompactRowDivider()

            // Row 3: Open-Source Technology (Expandable Accordion — Default Collapsed)
            val ossArrowRotation by animateFloatAsState(
                targetValue = if (openSourceExpanded) 180f else 0f,
                animationSpec = tween(220),
                label = "oss_arrow_rotation"
            )
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .clickable { openSourceExpanded = !openSourceExpanded }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .testTag("settings_opensource_accordion_row"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SettingsRowIconBadge(
                        icon = Icons.Filled.Code,
                        contentDescription = "Open-Source Technology"
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Open-Source Technology",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = sfHeadingColor(),
                            maxLines = 1
                        )
                        Text(
                            text = "Apache PDFBox, ML Kit OCR, CameraX & AndroidX",
                            style = MaterialTheme.typography.bodySmall,
                            fontSize = 11.5.sp,
                            color = subtitleColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowDown,
                        contentDescription = if (openSourceExpanded) "Collapse Open-Source Technology" else "Expand Open-Source Technology",
                        tint = subtitleColor,
                        modifier = Modifier
                            .size(20.dp)
                            .rotate(ossArrowRotation)
                    )
                }

                AnimatedVisibility(
                    visible = openSourceExpanded,
                    enter = expandVertically(animationSpec = tween(220)) + fadeIn(animationSpec = tween(180)),
                    exit = shrinkVertically(animationSpec = tween(200)) + fadeOut(animationSpec = tween(150))
                ) {
                    Text(
                        text = "• Apache PDFBox Android (Apache 2.0) — PDF creation, editing, security & tools\n" +
                            "• Google ML Kit On-Device OCR — Bundled offline Latin & Devanagari recognition\n" +
                            "• AndroidX CameraX, Room, Biometric, Keystore & Storage Access Framework",
                        style = MaterialTheme.typography.bodySmall,
                        color = subtitleColor,
                        lineHeight = 18.sp,
                        modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
                    )
                }
            }

            CompactRowDivider()

            val linkAccentColor = if (isDark) MaterialTheme.colorScheme.primary else SecurityActionPurple

            // Row 4: Support Email
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clickable {
                        runCatching {
                            val mailIntent = Intent(Intent.ACTION_SENDTO).apply {
                                data = Uri.parse("mailto:support.sfpdftools@gmail.com")
                            }
                            context.startActivity(mailIntent)
                        }.onFailure {
                            errorMessage = "No email app found to send mail to support.sfpdftools@gmail.com"
                        }
                    }
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("settings_support_email_row"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SettingsRowIconBadge(
                    icon = Icons.Filled.Email,
                    contentDescription = "Support Email"
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Support Email",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = sfHeadingColor(),
                        maxLines = 1
                    )
                    Text(
                        text = "support.sfpdftools@gmail.com",
                        style = MaterialTheme.typography.bodySmall,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = linkAccentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = Icons.Filled.OpenInNew,
                    contentDescription = "Send support email",
                    tint = subtitleColor,
                    modifier = Modifier.size(18.dp)
                )
            }

            CompactRowDivider()

            // Row 5: Official Website
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clickable {
                        runCatching {
                            uriHandler.openUri("https://sfpdftools.blogspot.com")
                        }.onFailure {
                            errorMessage = "Unable to open browser for Official Website."
                        }
                    }
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("settings_official_website_row"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SettingsRowIconBadge(
                    icon = Icons.Filled.Language,
                    contentDescription = "Official Website"
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Official Website",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = sfHeadingColor(),
                        maxLines = 1
                    )
                    Text(
                        text = "https://sfpdftools.blogspot.com",
                        style = MaterialTheme.typography.bodySmall,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = linkAccentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = Icons.Filled.OpenInNew,
                    contentDescription = "Open official website",
                    tint = subtitleColor,
                    modifier = Modifier.size(18.dp)
                )
            }

            CompactRowDivider()

            // Row 6: Privacy Policy (Online)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clickable {
                        runCatching {
                            uriHandler.openUri("https://sfpdftools.blogspot.com/p/privacy-policy.html")
                        }.onFailure {
                            errorMessage = "Unable to open browser for Privacy Policy."
                        }
                    }
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("settings_privacy_policy_web_row"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SettingsRowIconBadge(
                    icon = Icons.Filled.Policy,
                    contentDescription = "Privacy Policy"
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Privacy Policy",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = sfHeadingColor(),
                        maxLines = 1
                    )
                    Text(
                        text = "https://sfpdftools.blogspot.com/p/privacy-policy.html",
                        style = MaterialTheme.typography.bodySmall,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = linkAccentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = Icons.Filled.OpenInNew,
                    contentDescription = "Open online Privacy Policy",
                    tint = subtitleColor,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        // Compact Single-Line Developer Footer
        Text(
            text = "${stringResource(R.string.settings_footer_version)} | ${stringResource(R.string.settings_footer_developer)}",
            color = subtitleColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp, bottom = 14.dp)
                .testTag("settings_developer_footer")
        )
    }

    if (showPinSetupDialog) {
        var pin1 by remember { mutableStateOf("") }
        var pin2 by remember { mutableStateOf("") }
        var err by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = {
                showPinSetupDialog = false
                pendingBiometricAfterPin = false
            },
            title = {
                Text(if (pendingBiometricAfterPin) "Set PIN Fallback First" else "Configure Security PIN")
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (pendingBiometricAfterPin) {
                            "Create a 4 to 8 digit PIN first as a secure fallback for Biometric Unlock."
                        } else {
                            "Choose a 4 to 8 digit numeric PIN stored securely using salted PBKDF2-HMAC-SHA256."
                        }
                    )
                    OutlinedTextField(
                        value = pin1,
                        onValueChange = { if (it.length <= 8 && it.all(Char::isDigit)) pin1 = it },
                        label = { Text("Enter PIN (4-8 digits)") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_pin_field1")
                    )
                    OutlinedTextField(
                        value = pin2,
                        onValueChange = { if (it.length <= 8 && it.all(Char::isDigit)) pin2 = it },
                        label = { Text("Confirm PIN") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        isError = err != null,
                        supportingText = { err?.let { Text(it) } },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_pin_field2")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        when {
                            pin1.length < 4 -> err = "PIN must be at least 4 digits."
                            pin1 != pin2 -> err = "PINs do not match."
                            else -> {
                                container.pinBiometricManager.savePin(pin1)
                                val shouldEnableBio = pendingBiometricAfterPin
                                pendingBiometricAfterPin = false
                                showPinSetupDialog = false
                                scope.launch { container.preferences.setPinLockEnabled(true) }
                                if (shouldEnableBio) {
                                    promptBiometricVerificationToEnable()
                                } else {
                                    statusMessage = "App PIN lock enabled"
                                }
                            }
                        }
                    },
                    modifier = Modifier.testTag("settings_pin_save_btn")
                ) { Text("Save PIN") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showPinSetupDialog = false
                        pendingBiometricAfterPin = false
                    }
                ) { Text("Cancel") }
            }
        )
    }

    if (showDisablePinVerifyDialog) {
        PinUnlockDialog(
            pinManager = container.pinBiometricManager,
            title = "Verify PIN to Disable Lock",
            biometricEnabled = settings.isBiometricEnabled,
            onDismiss = { showDisablePinVerifyDialog = false },
            onUnlocked = {
                showDisablePinVerifyDialog = false
                scope.launch {
                    container.pinBiometricManager.clearPin()
                    container.preferences.setPinLockEnabled(false)
                    container.preferences.setBiometricEnabled(false)
                    statusMessage = "App PIN lock disabled"
                }
            }
        )
    }

    if (showClearCacheConfirm) {
        AlertDialog(
            onDismissRequest = { showClearCacheConfirm = false },
            title = { Text("Clear Temporary Files?") },
            text = { Text("Deletes cached scan previews and temporary decrypted buffers. Your saved documents will NOT be affected.") },
            confirmButton = {
                Button(onClick = {
                    showClearCacheConfirm = false
                    scope.launch {
                        val removed = container.fileManager.clearTempFiles()
                        refreshStorageStats()
                        statusMessage = "Cleared $removed temporary file(s)"
                    }
                }) { Text("Clear Now") }
            },
            dismissButton = { TextButton(onClick = { showClearCacheConfirm = false }) { Text("Cancel") } }
        )
    }

    if (showNamingDialog) {
        FileNamingFormatDialog(
            initialPattern = settings.fileNamingPattern,
            defaultExt = settings.defaultExportFormat,
            onDismiss = { showNamingDialog = false },
            onSave = { pattern ->
                showNamingDialog = false
                scope.launch {
                    container.preferences.setFileNamingPattern(pattern)
                    statusMessage = "Updated file naming format"
                }
            }
        )
    }
}

@Composable
private fun CompactSettingsCard(
    content: @Composable () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            content()
        }
    }
}

@Composable
private fun CompactRowDivider() {
    HorizontalDivider(
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
        modifier = Modifier.padding(horizontal = 12.dp)
    )
}

@Composable
private fun SettingsRowIconBadge(
    icon: ImageVector,
    contentDescription: String?
) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun CompactThemeSegmentedPill(
    selectedMode: ThemeMode,
    isDark: Boolean,
    onSelectMode: (ThemeMode) -> Unit
) {
    val containerBg = if (isDark) BrandDarkSurfaceVariant else SoftLavenderCardBg
    val borderCol = if (isDark) BrandDarkBorder else SoftLavenderCardBorder
    val options = listOf(
        ThemeMode.LIGHT to "Light",
        ThemeMode.DARK to "Dark",
        ThemeMode.SYSTEM to "System"
    )

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = containerBg,
        border = BorderStroke(0.8.dp, borderCol)
    ) {
        Row(
            modifier = Modifier.padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            options.forEach { (mode, label) ->
                val isSelected = selectedMode == mode
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (isSelected) SecurityActionPurple else Color.Transparent)
                        .clickable { onSelectMode(mode) }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag("settings_theme_${mode.name.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        fontSize = 11.5.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (isSelected) PureWhite else sfHeadingColor(),
                        maxLines = 1
                    )
                }
            }
        }
    }
}
