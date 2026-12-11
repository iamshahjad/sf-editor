package com.example.settings

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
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
import java.io.File
import java.io.FileOutputStream

const val DEFAULT_PDF_SETUP_FILENAME = "sf_default_setup.pdf"

data class DefaultPdfHandlerInfo(
    val isSfEditorDefault: Boolean,
    val otherDefaultPackage: String? = null,
    val otherDefaultAppName: String? = null
)

fun isSfEditorDefaultPdfApp(context: Context): Boolean {
    return queryDefaultPdfHandler(context).isSfEditorDefault
}

/**
 * Inspects PackageManager.resolveActivity for ACTION_VIEW (application/pdf, MATCH_DEFAULT_ONLY)
 * to accurately distinguish:
 * - SF PDF Tools is active default
 * - Another app (e.g., Google Drive / Browser) is currently locked as default
 * - No default PDF app is currently locked (resolver/chooser or null)
 */
fun queryDefaultPdfHandler(context: Context): DefaultPdfHandlerInfo {
    val pm = context.packageManager
    val checkIntent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(Uri.parse("content://sf_check/doc.pdf"), "application/pdf")
    }
    val resolved = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.resolveActivity(
                checkIntent,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong())
            )
        } else {
            @Suppress("DEPRECATION")
            pm.resolveActivity(checkIntent, PackageManager.MATCH_DEFAULT_ONLY)
        }
    }.getOrNull()

    val pkg = resolved?.activityInfo?.packageName
    if (pkg.isNullOrBlank()) {
        return DefaultPdfHandlerInfo(isSfEditorDefault = false)
    }
    if (pkg == context.packageName) {
        return DefaultPdfHandlerInfo(isSfEditorDefault = true)
    }

    val activityName = resolved.activityInfo?.name.orEmpty()
    val isSystemChooser = pkg == "android" ||
        pkg == "com.android.intentresolver" ||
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
    }.getOrNull()?.takeIf { it.isNotBlank() } ?: "Current PDF App"

    return DefaultPdfHandlerInfo(
        isSfEditorDefault = false,
        otherDefaultPackage = pkg,
        otherDefaultAppName = appLabel
    )
}

private fun ensureDefaultPdfSetupUri(context: Context): Uri? = runCatching {
    val setupFile = File(context.cacheDir, DEFAULT_PDF_SETUP_FILENAME)
    if (!setupFile.exists() || setupFile.length() == 0L) {
        val document = PdfDocument()
        try {
            val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
            val page = document.startPage(pageInfo)
            val canvas = page.canvas
            canvas.drawColor(AndroidColor.WHITE)
            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AndroidColor.rgb(17, 14, 46)
                textSize = 22f
                isFakeBoldText = true
            }
            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AndroidColor.rgb(100, 116, 139)
                textSize = 14f
            }
            canvas.drawText("SF PDF Tools — Default PDF Setup", 48f, 96f, titlePaint)
            canvas.drawText("Select 'SF PDF Tools' and tap 'Always' to open PDFs automatically.", 48f, 132f, bodyPaint)
            document.finishPage(page)
            FileOutputStream(setupFile).use { out ->
                document.writeTo(out)
            }
        } finally {
            document.close()
        }
    }
    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", setupFile)
}.getOrNull()

/**
 * Launches Android's native "Open with" dialog directly (never wrapped in Intent.createChooser,
 * which hides the "Always" button) using a tiny temporary 1-page sample PDF in cacheDir.
 */
private fun launchNativePdfOpenWithDialog(context: Context): Boolean {
    val pdfUri = ensureDefaultPdfSetupUri(context) ?: return false
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(pdfUri, "application/pdf")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    return runCatching {
        context.startActivity(intent)
        true
    }.getOrDefault(false)
}

private fun launchAppInfoSettings(context: Context, targetPackage: String): Boolean {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", targetPackage, null)
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    return runCatching {
        context.startActivity(intent)
        true
    }.getOrDefault(false)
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
    var showHelperSheet by remember { mutableStateOf(false) }
    var awaitingDefaultSelection by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val updated = queryDefaultPdfHandler(context)
                if (awaitingDefaultSelection && updated.isSfEditorDefault && !handlerInfo.isSfEditorDefault) {
                    Toast.makeText(
                        context.applicationContext,
                        "SF PDF Tools is now set as your Default PDF App!",
                        Toast.LENGTH_LONG
                    ).show()
                }
                handlerInfo = updated
                awaitingDefaultSelection = false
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

    fun onSetNowClick() {
        val latest = queryDefaultPdfHandler(context)
        handlerInfo = latest
        when {
            latest.isSfEditorDefault -> {
                showHelperSheet = true
            }
            !latest.otherDefaultPackage.isNullOrBlank() -> {
                // Another app (e.g., Google Drive or Browser) is locked as default:
                // Do NOT launch a sample PDF into that app; show our clean lavender bottom sheet instead.
                showHelperSheet = true
            }
            else -> {
                // No default PDF app locked: launch Android's native "Open with -> SF PDF Tools -> Always" dialog directly.
                awaitingDefaultSelection = true
                val launched = launchNativePdfOpenWithDialog(context)
                if (!launched) {
                    awaitingDefaultSelection = false
                    showHelperSheet = true
                }
            }
        }
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("settings_default_pdf_card")
            .clickable { onSetNowClick() },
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
                    overflow = TextOverflow.Ellipsis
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
                        .clickable { onSetNowClick() }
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

    if (showHelperSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showHelperSheet = false },
            sheetState = sheetState,
            containerColor = if (isDark) BrandDarkSurface else PureWhite,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            DefaultPdfHelperSheetContent(
                handlerInfo = handlerInfo,
                isDark = isDark,
                onPrimaryAction = {
                    val latest = queryDefaultPdfHandler(context)
                    handlerInfo = latest
                    showHelperSheet = false
                    when {
                        latest.isSfEditorDefault -> {
                            launchAppInfoSettings(context, context.packageName)
                        }
                        !latest.otherDefaultPackage.isNullOrBlank() -> {
                            launchAppInfoSettings(context, latest.otherDefaultPackage)
                        }
                        else -> {
                            awaitingDefaultSelection = true
                            launchNativePdfOpenWithDialog(context)
                        }
                    }
                },
                onDismiss = { showHelperSheet = false }
            )
        }
    }
}

@Composable
private fun DefaultPdfHelperSheetContent(
    handlerInfo: DefaultPdfHandlerInfo,
    isDark: Boolean,
    onPrimaryAction: () -> Unit,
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
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(SecurityActionPurple),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.PictureAsPdf,
                    contentDescription = null,
                    tint = PureWhite,
                    modifier = Modifier.size(22.dp)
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
                        handlerInfo.isSfEditorDefault -> "SF PDF Tools is your active Default PDF App"
                        !handlerInfo.otherDefaultAppName.isNullOrBlank() ->
                            "Currently locked to ${handlerInfo.otherDefaultAppName}"
                        else -> "Open PDFs directly in SF PDF Tools"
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
                border = BorderStroke(
                    1.dp,
                    if (isDark) BrandSuccessDark.copy(alpha = 0.35f) else ActiveGreenText.copy(alpha = 0.2f)
                ),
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
                        text = "Active ✓ — PDFs from File Manager, Downloads, WhatsApp, Chrome, and Gmail open directly in SF PDF Tools.",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isDark) BrandSuccessDark else ActiveGreenText,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            OutlinedButton(
                onClick = onPrimaryAction,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("default_pdf_sheet_open_app_info_btn"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Open SF PDF Tools App Info")
            }
        } else {
            val conflictName = handlerInfo.otherDefaultAppName ?: "your current PDF app"
            val hasConflict = !handlerInfo.otherDefaultPackage.isNullOrBlank()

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
                    DefaultPdfStepRow(
                        stepNumber = "1",
                        text = if (hasConflict) {
                            "Tap 'Open $conflictName App Info' below, then tap 'Open by default' -> 'Clear defaults'."
                        } else {
                            "Tap 'Choose SF PDF Tools Now' below to open Android's 'Open with' dialog."
                        },
                        isDark = isDark
                    )
                    DefaultPdfStepRow(
                        stepNumber = "2",
                        text = if (hasConflict) {
                            "Return to SF PDF Tools, tap 'Set Now', and choose 'SF PDF Tools' -> 'Always'."
                        } else {
                            "Select 'SF PDF Tools' and tap 'Always' to open PDFs automatically."
                        },
                        isDark = isDark
                    )
                }
            }

            Button(
                onClick = onPrimaryAction,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("default_pdf_sheet_open_app_info_btn"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = SecurityActionPurple,
                    contentColor = PureWhite
                )
            ) {
                Icon(Icons.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (hasConflict) "Open $conflictName App Info" else "Choose SF PDF Tools Now",
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        TextButton(
            onClick = onDismiss,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("default_pdf_sheet_close_btn")
        ) {
            Text(if (handlerInfo.isSfEditorDefault) "Done" else "Close")
        }
    }
}

@Composable
private fun DefaultPdfStepRow(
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
