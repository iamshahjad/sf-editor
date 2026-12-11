package com.example.settings

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.theme.ActiveGreenText
import com.example.ui.theme.BrandDarkBorder
import com.example.ui.theme.BrandDarkSurface
import com.example.ui.theme.BrandDarkSurfaceVariant
import com.example.ui.theme.BrandDarkTextSecondary
import com.example.ui.theme.BrandSuccessDark
import com.example.ui.theme.EmeraldSoft
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SecurityActionPurple
import com.example.ui.theme.SlateSubtitle
import com.example.ui.theme.SoftLavenderCardBg
import com.example.ui.theme.SoftLavenderCardBorder
import com.example.ui.theme.sfHeadingColor

data class DefaultPdfHandlerInfo(
    val isSfEditorDefault: Boolean,
    val otherDefaultPackage: String? = null,
    val otherDefaultAppName: String? = null
)

fun queryDefaultPdfHandler(context: Context): DefaultPdfHandlerInfo {
    val pm = context.packageManager
    val primaryIntent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(Uri.parse("content://com.example.sfeditor/sample.pdf"), "application/pdf")
    }
    val fallbackIntent = Intent(Intent.ACTION_VIEW).apply {
        type = "application/pdf"
    }

    val resolved = resolveDefaultPdfActivity(pm, primaryIntent)
        ?: resolveDefaultPdfActivity(pm, fallbackIntent)

    val pkg = resolved?.activityInfo?.packageName
    if (pkg.isNullOrBlank()) {
        return DefaultPdfHandlerInfo(isSfEditorDefault = false)
    }
    if (pkg == context.packageName) {
        return DefaultPdfHandlerInfo(isSfEditorDefault = true)
    }

    val activityName = resolved.activityInfo?.name.orEmpty()
    val isSystemChooser = pkg == "android" ||
        pkg.contains("resolver", ignoreCase = true) ||
        pkg.contains("chooser", ignoreCase = true) ||
        activityName.contains("ResolverActivity", ignoreCase = true) ||
        activityName.contains("ChooserActivity", ignoreCase = true)

    if (isSystemChooser) {
        return DefaultPdfHandlerInfo(isSfEditorDefault = false)
    }

    val appLabel = runCatching {
        val appInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getApplicationInfo(pkg, 0)
        }
        pm.getApplicationLabel(appInfo).toString()
    }.getOrNull()?.takeIf { it.isNotBlank() } ?: "current PDF app"

    return DefaultPdfHandlerInfo(
        isSfEditorDefault = false,
        otherDefaultPackage = pkg,
        otherDefaultAppName = appLabel
    )
}

private fun resolveDefaultPdfActivity(
    pm: PackageManager,
    intent: Intent
) = runCatching {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        pm.resolveActivity(
            intent,
            PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong())
        )
    } else {
        @Suppress("DEPRECATION")
        pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
    }
}.getOrNull()

private fun launchSystemDefaultSettings(
    context: Context,
    targetPackage: String?
) {
    val intents = buildList {
        if (!targetPackage.isNullOrBlank()) {
            add(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", targetPackage, null)
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } else {
            add(
                Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
        add(
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", context.packageName, null)
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        add(
            Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    for (intent in intents) {
        val launched = runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
        if (launched) break
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DefaultPdfAppCard(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    var handlerInfo by remember { mutableStateOf(queryDefaultPdfHandler(context)) }
    var showSetupSheet by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                handlerInfo = queryDefaultPdfHandler(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val cardBg = if (isDark) BrandDarkSurfaceVariant else SoftLavenderCardBg
    val cardBorder = if (isDark) BrandDarkBorder else SoftLavenderCardBorder
    val subtitleColor = if (isDark) BrandDarkTextSecondary else SlateSubtitle

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("settings_default_pdf_card")
            .clickable {
                handlerInfo = queryDefaultPdfHandler(context)
                showSetupSheet = true
            },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = cardBg),
        border = BorderStroke(1.dp, cardBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(SecurityActionPurple),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.PictureAsPdf,
                    contentDescription = "Default PDF App",
                    tint = PureWhite,
                    modifier = Modifier.size(22.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Text(
                    text = "Set as Default PDF App",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = sfHeadingColor(),
                    maxLines = 1
                )
                Text(
                    text = "Open PDFs from File Manager & WhatsApp",
                    style = MaterialTheme.typography.bodySmall,
                    fontSize = 11.5.sp,
                    color = subtitleColor,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
            }

            if (handlerInfo.isSfEditorDefault) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (isDark) BrandSuccessDark.copy(alpha = 0.2f) else EmeraldSoft,
                    modifier = Modifier.testTag("settings_default_pdf_active_badge")
                ) {
                    Text(
                        text = "Active ✓",
                        color = if (isDark) BrandSuccessDark else ActiveGreenText,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = SecurityActionPurple,
                    modifier = Modifier
                        .heightIn(min = 34.dp)
                        .testTag("settings_default_pdf_set_now_btn")
                        .clickable {
                            handlerInfo = queryDefaultPdfHandler(context)
                            showSetupSheet = true
                        }
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "Set Now",
                            color = PureWhite,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }

    if (showSetupSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showSetupSheet = false },
            sheetState = sheetState,
            containerColor = if (isDark) BrandDarkSurface else PureWhite,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            DefaultPdfSetupSheetContent(
                handlerInfo = handlerInfo,
                isDark = isDark,
                onOpenSystemSettings = {
                    val pkgToOpen = if (handlerInfo.isSfEditorDefault) {
                        context.packageName
                    } else {
                        handlerInfo.otherDefaultPackage
                    }
                    showSetupSheet = false
                    launchSystemDefaultSettings(context, pkgToOpen)
                },
                onDismiss = { showSetupSheet = false }
            )
        }
    }
}

@Composable
private fun DefaultPdfSetupSheetContent(
    handlerInfo: DefaultPdfHandlerInfo,
    isDark: Boolean,
    onOpenSystemSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    val cardBg = if (isDark) BrandDarkSurfaceVariant else SoftLavenderCardBg
    val cardBorder = if (isDark) BrandDarkBorder else SoftLavenderCardBorder
    val subtitleColor = if (isDark) BrandDarkTextSecondary else SlateSubtitle

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(SecurityActionPurple),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.PictureAsPdf,
                    contentDescription = null,
                    tint = PureWhite,
                    modifier = Modifier.size(24.dp)
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Set as Default PDF App",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = sfHeadingColor()
                )
                Text(
                    text = when {
                        handlerInfo.isSfEditorDefault -> "SF Editor is currently your default PDF app"
                        !handlerInfo.otherDefaultAppName.isNullOrBlank() ->
                            "Currently handled by ${handlerInfo.otherDefaultAppName}"
                        else -> "Make SF Editor open PDFs automatically"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = subtitleColor
                )
            }
        }

        if (handlerInfo.isSfEditorDefault) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (isDark) BrandSuccessDark.copy(alpha = 0.14f) else EmeraldSoft,
                border = BorderStroke(1.dp, if (isDark) BrandSuccessDark.copy(alpha = 0.35f) else ActiveGreenText.copy(alpha = 0.2f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = if (isDark) BrandSuccessDark else ActiveGreenText,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = "Active ✓ — PDFs tapped in File Manager, Downloads, WhatsApp, Chrome, and Gmail open directly in SF Editor.",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isDark) BrandSuccessDark else ActiveGreenText,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            OutlinedButton(
                onClick = onOpenSystemSettings,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("default_pdf_sheet_manage_btn"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Open System Settings")
            }
        } else {
            val step1Text = if (!handlerInfo.otherDefaultAppName.isNullOrBlank()) {
                "Tap 'Open System Settings' below, then tap 'Open by default' -> 'Clear defaults' for ${handlerInfo.otherDefaultAppName}."
            } else {
                "Open any PDF file from your File Manager, Downloads, or WhatsApp."
            }
            val step2Text = if (!handlerInfo.otherDefaultAppName.isNullOrBlank()) {
                "Open any PDF from your File Manager or WhatsApp and choose 'SF Editor' -> 'Always'."
            } else {
                "In the 'Open with' popup, select 'SF Editor' and tap 'Always'."
            }

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = cardBg,
                border = BorderStroke(1.dp, cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    SetupStepRow(
                        stepNumber = "1",
                        text = step1Text,
                        isDark = isDark
                    )
                    SetupStepRow(
                        stepNumber = "2",
                        text = step2Text,
                        isDark = isDark
                    )
                }
            }

            Button(
                onClick = onOpenSystemSettings,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("default_pdf_sheet_open_settings_btn"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = SecurityActionPurple,
                    contentColor = PureWhite
                )
            ) {
                Icon(Icons.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Open System Settings", fontWeight = FontWeight.SemiBold)
            }
        }

        TextButton(
            onClick = onDismiss,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("default_pdf_sheet_close_btn")
        ) {
            Text(if (handlerInfo.isSfEditorDefault) "Done" else "Maybe Later")
        }
    }
}

@Composable
private fun SetupStepRow(
    stepNumber: String,
    text: String,
    isDark: Boolean
) {
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(SecurityActionPurple),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = stepNumber,
                color = PureWhite,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = if (isDark) MaterialTheme.colorScheme.onSurface else sfHeadingColor(),
            lineHeight = 20.sp,
            modifier = Modifier.weight(1f)
        )
    }
}
