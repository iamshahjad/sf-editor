package com.example.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SdStorage
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.preferences.AppSettingsState
import com.example.core.preferences.CompressionLevelPref
import com.example.core.preferences.DefaultSaveLocation
import com.example.core.preferences.LocalAppLangStrings
import com.example.core.storage.DocumentFileManager
import com.example.security.BiometricAvailability
import com.example.ui.theme.ActiveGreenText
import com.example.ui.theme.AmberGold
import com.example.ui.theme.BrandDarkBorder
import com.example.ui.theme.BrandDarkSurfaceVariant
import com.example.ui.theme.BrandDeepPurple
import com.example.ui.theme.BrandPrimary
import com.example.ui.theme.BrandSuccessDark
import com.example.ui.theme.EmeraldSoft
import com.example.ui.theme.IndigoAccent
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SecurityActionPurple
import com.example.ui.theme.SoftLavenderCardBg
import com.example.ui.theme.SoftLavenderCardBorder
import com.example.ui.theme.TealCyan
import com.example.ui.theme.sfHeadingColor

@Composable
internal fun SettingsLanguageAndLockTimeoutCard(
    settings: AppSettingsState,
    isDark: Boolean,
    subtitleColor: Color,
    onSelectLanguage: (String) -> Unit,
    onSelectLockTimeout: (Int) -> Unit
) {
    val langStrings = LocalAppLangStrings.current
    var showTimeoutMenu by remember { mutableStateOf(false) }
    val timeoutOptions = listOf(0 to "Now", 1 to "1m", 5 to "5m", 15 to "15m", -1 to "Never")
    val currentTimeoutLabel = timeoutOptions.firstOrNull { it.first == settings.vaultLockTimeoutMinutes }?.second ?: "1m"

    Phase3SettingsCard {
        // Row 1: App Language (English | हिंदी)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Phase3IconBadge(Icons.Filled.Language, langStrings.settingsLanguageLabel)
            Text(
                text = langStrings.settingsLanguageLabel,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = sfHeadingColor(),
                maxLines = 1,
                modifier = Modifier.weight(1f)
            )
            MiniSegmentedPill(
                options = listOf("en" to "English", "hi" to "हिंदी"),
                selectedKey = settings.appLanguage,
                isDark = isDark,
                tagPrefix = "settings_lang",
                onSelect = onSelectLanguage
            )
        }

        Phase3RowDivider()

        // Row 2: Screen Lock Timeout (Right-aligned compact drop-down)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .clickable { showTimeoutMenu = true }
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .testTag("settings_lock_timeout_row"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Phase3IconBadge(Icons.Filled.Timer, langStrings.settingsLockTimeoutLabel)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = langStrings.settingsLockTimeoutLabel,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = sfHeadingColor(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Auto re-lock App PIN & Private Vault after inactivity",
                    style = MaterialTheme.typography.bodySmall,
                    fontSize = 11.5.sp,
                    color = subtitleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box {
                CompactSettingsDropdownPill(
                    label = currentTimeoutLabel,
                    isDark = isDark,
                    testTag = "settings_lock_timeout_dropdown",
                    onClick = { showTimeoutMenu = true }
                )
                DropdownMenu(
                    expanded = showTimeoutMenu,
                    onDismissRequest = { showTimeoutMenu = false }
                ) {
                    timeoutOptions.forEach { (mins, label) ->
                        val isSelected = settings.vaultLockTimeoutMinutes == mins
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = label,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                            },
                            trailingIcon = if (isSelected) {
                                {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            } else null,
                            onClick = {
                                showTimeoutMenu = false
                                onSelectLockTimeout(mins)
                            },
                            modifier = Modifier.testTag("settings_lock_timeout_$mins")
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun SettingsWorkflowPreferencesCard(
    settings: AppSettingsState,
    isDark: Boolean,
    subtitleColor: Color,
    onSelectSaveLocation: (DefaultSaveLocation) -> Unit,
    onSelectExportFormat: (String) -> Unit,
    onSelectCompression: (CompressionLevelPref) -> Unit,
    onToggleAutoSave: (Boolean) -> Unit,
    onEditNamingFormat: () -> Unit
) {
    var showSaveLocMenu by remember { mutableStateOf(false) }
    val saveLocOptions = listOf(
        DefaultSaveLocation.INTERNAL to "Internal",
        DefaultSaveLocation.DOWNLOADS to "Downloads",
        DefaultSaveLocation.SD_CARD to "SD Card"
    )
    val currentSaveLocLabel = saveLocOptions.firstOrNull { it.first == settings.defaultSaveLocation }?.second ?: "Downloads"

    Phase3SettingsCard {
        // Row 1: Default Save Location (Right-aligned compact drop-down)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .clickable { showSaveLocMenu = true }
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .testTag("settings_save_loc_row"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Phase3IconBadge(Icons.Filled.SdStorage, "Default Save Location")
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Default Save Location",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = sfHeadingColor(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = settings.defaultSaveLocation.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    fontSize = 11.5.sp,
                    color = subtitleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box {
                CompactSettingsDropdownPill(
                    label = currentSaveLocLabel,
                    isDark = isDark,
                    testTag = "settings_save_loc_dropdown",
                    onClick = { showSaveLocMenu = true }
                )
                DropdownMenu(
                    expanded = showSaveLocMenu,
                    onDismissRequest = { showSaveLocMenu = false }
                ) {
                    saveLocOptions.forEach { (loc, shortLabel) ->
                        val isSelected = settings.defaultSaveLocation == loc
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = shortLabel,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                            },
                            trailingIcon = if (isSelected) {
                                {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            } else null,
                            onClick = {
                                showSaveLocMenu = false
                                onSelectSaveLocation(loc)
                            },
                            modifier = Modifier.testTag("settings_save_loc_${loc.name.lowercase()}")
                        )
                    }
                }
            }
        }

        Phase3RowDivider()

        // Row 2: Default Export Format (PDF | JPG | PNG)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Phase3IconBadge(Icons.Filled.Description, "Default Export Format")
            Text(
                text = "Default Export Format",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = sfHeadingColor(),
                maxLines = 1,
                modifier = Modifier.weight(1f)
            )
            MiniSegmentedPill(
                options = listOf("PDF" to "PDF", "JPG" to "JPG", "PNG" to "PNG"),
                selectedKey = settings.defaultExportFormat,
                isDark = isDark,
                tagPrefix = "settings_export_fmt",
                onSelect = onSelectExportFormat
            )
        }

        Phase3RowDivider()

        // Row 3: Default Compression Level (Low | Medium | High)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Phase3IconBadge(Icons.Filled.Compress, "Compression Level")
            Text(
                text = "Compression Level",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = sfHeadingColor(),
                maxLines = 1,
                modifier = Modifier.weight(1f)
            )
            MiniSegmentedPill(
                options = CompressionLevelPref.entries.map { it.name to it.label },
                selectedKey = settings.defaultCompressionLevel.name,
                isDark = isDark,
                tagPrefix = "settings_comp",
                onSelect = { name ->
                    runCatching { CompressionLevelPref.valueOf(name) }.getOrNull()?.let(onSelectCompression)
                }
            )
        }

        Phase3RowDivider()

        // Row 4: Auto Save Edits Toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Phase3IconBadge(Icons.Filled.Save, "Auto Save Edits")
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Auto Save Edits",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = sfHeadingColor(),
                    maxLines = 1
                )
                Text(
                    text = "Automatically keep draft scans and PDF annotations",
                    style = MaterialTheme.typography.bodySmall,
                    fontSize = 11.5.sp,
                    color = subtitleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Switch(
                checked = settings.isAutoSaveEnabled,
                onCheckedChange = onToggleAutoSave,
                modifier = Modifier.testTag("settings_autosave_switch")
            )
        }

        Phase3RowDivider()

        // Row 5: File Naming Format (inline preview + Edit button)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onEditNamingFormat)
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .testTag("settings_file_naming_row"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Phase3IconBadge(Icons.Filled.DriveFileRenameOutline, "File Naming Format")
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "File Naming Format",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = sfHeadingColor(),
                    maxLines = 1
                )
                Text(
                    text = "Preview: ${FileNamingFormatter.formatPreview(settings.fileNamingPattern, extension = settings.defaultExportFormat)}",
                    style = MaterialTheme.typography.bodySmall,
                    fontSize = 11.5.sp,
                    color = subtitleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            OutlinedButton(
                onClick = onEditNamingFormat,
                shape = RoundedCornerShape(999.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                modifier = Modifier.height(34.dp)
            ) {
                Text("Edit", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
internal fun SettingsStorageAnalyzerCard(
    breakdown: StorageBreakdown,
    subtitleColor: Color,
    onCleanCache: () -> Unit
) {
    val langStrings = LocalAppLangStrings.current
    Phase3SettingsCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Phase3IconBadge(Icons.Filled.Storage, langStrings.settingsStorageHeader)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = langStrings.settingsStorageHeader,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = sfHeadingColor()
                    )
                    Text(
                        text = "Total used: ${DocumentFileManager.formatFileSize(breakdown.totalBytes)}",
                        style = MaterialTheme.typography.bodySmall,
                        fontSize = 11.5.sp,
                        color = subtitleColor
                    )
                }
                OutlinedButton(
                    onClick = onCleanCache,
                    shape = RoundedCornerShape(999.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier
                        .height(34.dp)
                        .testTag("settings_storage_clean_cache_btn")
                ) {
                    Text("Clean Cache", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            val total = breakdown.totalBytes.coerceAtLeast(1L).toFloat()
            val docFrac = (breakdown.documentsBytes / total).coerceAtLeast(0.02f)
            val vaultFrac = (breakdown.vaultBytes / total).coerceAtLeast(if (breakdown.vaultBytes > 0) 0.04f else 0f)
            val trashFrac = (breakdown.trashedBytes / total).coerceAtLeast(if (breakdown.trashedBytes > 0) 0.04f else 0f)
            val cacheFrac = (breakdown.tempCacheBytes / total).coerceAtLeast(if (breakdown.tempCacheBytes > 0) 0.04f else 0f)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (breakdown.totalBytes > 0L) {
                    Box(modifier = Modifier.weight(docFrac).fillMaxHeight().background(BrandPrimary))
                    if (vaultFrac > 0f) Box(modifier = Modifier.weight(vaultFrac).fillMaxHeight().background(BrandDeepPurple))
                    if (trashFrac > 0f) Box(modifier = Modifier.weight(trashFrac).fillMaxHeight().background(AmberGold))
                    if (cacheFrac > 0f) Box(modifier = Modifier.weight(cacheFrac).fillMaxHeight().background(TealCyan))
                }
            }

            StorageLegendRow("PDFs & Documents (${breakdown.documentsCount})", DocumentFileManager.formatFileSize(breakdown.documentsBytes), BrandPrimary, subtitleColor)
            StorageLegendRow("AES-256 Vault (${breakdown.vaultCount})", DocumentFileManager.formatFileSize(breakdown.vaultBytes), BrandDeepPurple, subtitleColor)
            StorageLegendRow("Recently Deleted (${breakdown.trashedCount})", DocumentFileManager.formatFileSize(breakdown.trashedBytes), AmberGold, subtitleColor)
            StorageLegendRow("Temporary Cache", DocumentFileManager.formatFileSize(breakdown.tempCacheBytes), TealCyan, subtitleColor)
        }
    }
}

@Composable
internal fun SettingsBackupRestoreCard(
    subtitleColor: Color,
    isBusy: Boolean,
    onExportBackup: () -> Unit,
    onRestoreBackup: () -> Unit
) {
    val langStrings = LocalAppLangStrings.current
    Phase3SettingsCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Phase3IconBadge(Icons.Filled.Backup, langStrings.settingsBackupHeader)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = langStrings.settingsBackupHeader,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = sfHeadingColor()
                    )
                    Text(
                        text = "Export or restore settings, folders & local PDFs as an offline .zip archive",
                        style = MaterialTheme.typography.bodySmall,
                        fontSize = 11.5.sp,
                        color = subtitleColor
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onExportBackup,
                    enabled = !isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("settings_export_backup_btn")
                ) {
                    Icon(Icons.Filled.Backup, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (isBusy) "Working…" else "Backup (.zip)", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onRestoreBackup,
                    enabled = !isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("settings_restore_backup_btn")
                ) {
                    Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Restore (.zip)", maxLines = 1)
                }
            }
        }
    }
}

@Composable
internal fun SettingsPermissionManagerCard(
    snapshot: PermissionStatusSnapshot,
    isDark: Boolean,
    subtitleColor: Color,
    onOpenAppSettings: () -> Unit,
    onOpenSecuritySettings: () -> Unit
) {
    val langStrings = LocalAppLangStrings.current
    val greenBg = if (isDark) BrandSuccessDark.copy(alpha = 0.18f) else EmeraldSoft
    val greenFg = if (isDark) BrandSuccessDark else ActiveGreenText
    val neutralBg = MaterialTheme.colorScheme.surfaceVariant
    val neutralFg = MaterialTheme.colorScheme.onSurfaceVariant

    Phase3SettingsCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Phase3IconBadge(Icons.Filled.Security, langStrings.settingsPermissionsHeader)
            Text(
                text = langStrings.settingsPermissionsHeader,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = sfHeadingColor()
            )
        }
        PermissionItemRow(
            icon = Icons.Filled.CameraAlt,
            title = "Camera Permission",
            subtitle = "Used only for Document, ID Card & QR Scanner",
            badgeText = if (snapshot.cameraGranted) "Granted" else "On Demand",
            badgeBg = if (snapshot.cameraGranted) greenBg else neutralBg,
            badgeFg = if (snapshot.cameraGranted) greenFg else neutralFg,
            subtitleColor = subtitleColor,
            testTag = "settings_perm_camera_row",
            onClick = onOpenAppSettings
        )
        Phase3RowDivider()
        PermissionItemRow(
            icon = Icons.Filled.Folder,
            title = "Storage & Files Access",
            subtitle = "Zero-permission Android SAF & Photo Picker active",
            badgeText = "Private SAF",
            badgeBg = greenBg,
            badgeFg = greenFg,
            subtitleColor = subtitleColor,
            testTag = "settings_perm_storage_row",
            onClick = onOpenAppSettings
        )
        Phase3RowDivider()
        val bioReady = snapshot.biometricAvailability == BiometricAvailability.AVAILABLE
        PermissionItemRow(
            icon = Icons.Filled.Fingerprint,
            title = "Biometric Authentication",
            subtitle = if (bioReady) "Fingerprint / Face unlock ready" else "Enroll biometrics in Android Security Settings",
            badgeText = if (bioReady) "Ready" else "Setup",
            badgeBg = if (bioReady) greenBg else IndigoAccent.copy(alpha = 0.14f),
            badgeFg = if (bioReady) greenFg else IndigoAccent,
            subtitleColor = subtitleColor,
            testTag = "settings_perm_biometric_row",
            onClick = onOpenSecuritySettings
        )
    }
}

@Composable
internal fun FileNamingFormatDialog(
    initialPattern: String,
    defaultExt: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var draft by remember(initialPattern) { mutableStateOf(initialPattern) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("File Naming Format", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Tap tokens to build your automatic filename pattern:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FileNamingFormatter.availableTokens.forEach { token ->
                        FilterChip(
                            selected = draft.contains(token, ignoreCase = true),
                            onClick = {
                                draft = if (draft.isBlank()) token else "${draft}_$token"
                            },
                            label = { Text(token, fontSize = 11.sp) }
                        )
                    }
                }
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    label = { Text("Pattern") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_naming_pattern_input")
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Preview: ${FileNamingFormatter.formatPreview(draft, extension = defaultExt)}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(draft) },
                modifier = Modifier.testTag("settings_naming_save_btn")
            ) {
                Text("Save Format")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun StorageLegendRow(label: String, sizeLabel: String, dotColor: Color, subtitleColor: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(dotColor))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = subtitleColor,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = sizeLabel,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = sfHeadingColor()
        )
    }
}

@Composable
private fun PermissionItemRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    badgeText: String,
    badgeBg: Color,
    badgeFg: Color,
    subtitleColor: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Phase3IconBadge(icon, title)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = sfHeadingColor(),
                maxLines = 1
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                fontSize = 11.5.sp,
                color = subtitleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Surface(shape = RoundedCornerShape(999.dp), color = badgeBg) {
            Text(
                text = badgeText,
                color = badgeFg,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun Phase3SettingsCard(content: @Composable () -> Unit) {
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
private fun Phase3RowDivider() {
    HorizontalDivider(
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
        modifier = Modifier.padding(horizontal = 12.dp)
    )
}

@Composable
private fun Phase3IconBadge(icon: ImageVector, contentDescription: String?) {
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
private fun MiniSegmentedPill(
    options: List<Pair<String, String>>,
    selectedKey: String,
    isDark: Boolean,
    tagPrefix: String,
    onSelect: (String) -> Unit
) {
    val containerBg = if (isDark) BrandDarkSurfaceVariant else SoftLavenderCardBg
    val borderCol = if (isDark) BrandDarkBorder else SoftLavenderCardBorder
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
            options.forEach { (key, label) ->
                val isSelected = selectedKey.equals(key, ignoreCase = true)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (isSelected) SecurityActionPurple else Color.Transparent)
                        .clickable { onSelect(key) }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag("${tagPrefix}_${key.lowercase()}"),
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

@Composable
private fun CompactSettingsDropdownPill(
    label: String,
    isDark: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val bg = if (isDark) BrandDarkSurfaceVariant else SoftLavenderCardBg
    val border = if (isDark) BrandDarkBorder else SoftLavenderCardBorder
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bg,
        border = BorderStroke(0.8.dp, border),
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(start = 11.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = sfHeadingColor(),
                maxLines = 1
            )
            Icon(
                imageVector = Icons.Filled.ArrowDropDown,
                contentDescription = "Select option",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

