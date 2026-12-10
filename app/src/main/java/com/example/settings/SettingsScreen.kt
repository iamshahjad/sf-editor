package com.example.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.SettingsBrightness
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.SfEditorContainer
import com.example.core.preferences.AppSettingsState
import com.example.core.storage.DocumentFileManager
import com.example.core.ui.SfBrandMark
import com.example.core.ui.SfPrivacyPill
import com.example.core.ui.SfStatusBanner
import com.example.security.BiometricAvailability
import com.example.security.PinUnlockDialog
import com.example.security.findFragmentActivity
import com.example.ui.theme.FooterCreditPrimary
import com.example.ui.theme.FooterCreditSecondary
import com.example.ui.theme.SfScreenHeadingTextStyle
import com.example.ui.theme.SfWordmarkTextStyle
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.sfHeadingColor
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    container: SfEditorContainer,
    onOpenAiAssistant: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by container.preferences.settingsFlow.collectAsStateWithLifecycle(initialValue = AppSettingsState())

    var tempSizeBytes by remember { mutableLongStateOf(0L) }
    var showPinSetupDialog by remember { mutableStateOf(false) }
    var showDisablePinVerifyDialog by remember { mutableStateOf(false) }
    var pendingBiometricAfterPin by remember { mutableStateOf(false) }
    var showClearCacheConfirm by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        tempSizeBytes = container.fileManager.getTempCacheSizeBytes()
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

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                title = { Text("Settings & Privacy", style = SfScreenHeadingTextStyle, color = sfHeadingColor()) }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            errorMessage?.let {
                SfStatusBanner(message = it, isError = true, onDismiss = { errorMessage = null })
            }
            statusMessage?.let {
                SfStatusBanner(message = it, isError = false, onDismiss = { statusMessage = null })
            }

            // About & Official Brand Guarantee Card
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        SfBrandMark(sizeDp = 52)
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("About SF Editor", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            Text("SF Editor • v1.0", style = SfWordmarkTextStyle, color = sfHeadingColor())
                            Text(
                                stringResource(R.string.app_tagline),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    SfPrivacyPill(text = "Free Forever • No Subscriptions • Offline-First")
                    Text(
                        "All scanning, PDF reading, PDF editing, PDF tools, OCR, Exam Response Sheet Analyzer, Photo/Signature Resizers, and Keystore vault encryption run 100% locally on your Android device.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Appearance Theme Selector (Light / Dark / System Default)
            SettingsSectionCard(title = "Appearance") {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Color Theme", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Premium Lavender & White is the default theme. Your selection is remembered automatically.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val themeOptions = listOf(
                        Triple(ThemeMode.LIGHT, "Light", Icons.Filled.LightMode),
                        Triple(ThemeMode.DARK, "Dark", Icons.Filled.DarkMode),
                        Triple(ThemeMode.SYSTEM, "System Default", Icons.Filled.SettingsBrightness)
                    )
                    themeOptions.forEach { (mode, label, icon) ->
                        FilterChip(
                            selected = settings.themeMode == mode,
                            onClick = { scope.launch { container.preferences.setThemeMode(mode) } },
                            leadingIcon = {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text(label) },
                            modifier = Modifier.testTag("settings_theme_${mode.name.lowercase()}")
                        )
                    }
                }
            }

            // Security & Privacy Controls
            SettingsSectionCard(title = "Security & Local Storage") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column {
                            Text("App PIN Lock", style = MaterialTheme.typography.titleMedium)
                            Text("Require a 4–8 digit PIN on launch & for Private Vault", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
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
                    OutlinedButton(
                        onClick = {
                            pendingBiometricAfterPin = false
                            showPinSetupDialog = true
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Change Security PIN")
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.Fingerprint, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column {
                            Text("Biometric Unlock", style = MaterialTheme.typography.titleMedium)
                            Text(
                                if (biometricAvailable) "Use fingerprint or face unlock with PIN fallback" else "No biometric hardware enrolled on this device",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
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

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column {
                            Text("Android Keystore Encryption", style = MaterialTheme.typography.titleMedium)
                            Text("Active (AES-256-GCM) for Private Vault documents", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }

                OutlinedButton(
                    onClick = { showClearCacheConfirm = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_clear_cache_btn")
                ) {
                    Icon(Icons.Filled.CleaningServices, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Clear Temporary Files (${DocumentFileManager.formatFileSize(tempSizeBytes)})")
                }
            }

            // Optional Online AI Feature Section
            SettingsSectionCard(title = "Optional Online AI Features") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column {
                            Text("Online AI Document Assistant", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Optional. Sends only selected text to Gemini when you tap an AI action.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = settings.isAiFeatureEnabled,
                        onCheckedChange = { enabled ->
                            scope.launch { container.preferences.setAiEnabled(enabled, if (enabled) true else null) }
                        },
                        modifier = Modifier.testTag("settings_ai_switch")
                    )
                }
                OutlinedButton(
                    onClick = onOpenAiAssistant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Open AI Assistant Workspace")
                }
            }

            // Licenses & Engine Info
            SettingsSectionCard(title = "Open-Source Technology") {
                Text(
                    "• Apache PDFBox Android (Apache 2.0) — PDF creation, editing, security & tools\n" +
                        "• Google ML Kit On-Device OCR — Bundled offline Latin & Devanagari recognition\n" +
                        "• AndroidX CameraX, Room, Biometric, Keystore & Storage Access Framework",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Minimal Developer Credit Footer (20dp top margin from card, 24dp bottom padding above nav bar)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 8.dp)
                    .testTag("settings_developer_footer"),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = stringResource(R.string.settings_footer_version),
                    color = FooterCreditPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.settings_footer_developer),
                    color = FooterCreditSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center
                )
            }
        }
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
                        modifier = Modifier.fillMaxWidth().testTag("settings_pin_field1")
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
                        modifier = Modifier.fillMaxWidth().testTag("settings_pin_field2")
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
                        tempSizeBytes = container.fileManager.getTempCacheSizeBytes()
                        statusMessage = "Cleared $removed temporary file(s)"
                    }
                }) { Text("Clear Now") }
            },
            dismissButton = { TextButton(onClick = { showClearCacheConfirm = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            content()
        }
    }
}
