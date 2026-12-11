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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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

const val DEFAULT_PDF_PROMPT_FILENAME = "sf_default_prompt.pdf"

data class DefaultPdfHandlerInfo(
    val isSfEditorDefault: Boolean,
    val otherDefaultPackage: String? = null,
    val otherDefaultAppName: String? = null
)

fun queryDefaultPdfHandler(context: Context): DefaultPdfHandlerInfo {
    val pm = context.packageManager
    val promptUri = Uri.parse("content://${context.packageName}.fileprovider/sf_cache/$DEFAULT_PDF_PROMPT_FILENAME")
    val primaryIntent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(promptUri, "application/pdf")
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
    }.getOrNull()?.takeIf { it.isNotBlank() } ?: "existing PDF app"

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

private fun ensureDefaultPdfPromptUri(context: Context): Uri? = runCatching {
    val promptFile = File(context.cacheDir, DEFAULT_PDF_PROMPT_FILENAME)
    if (!promptFile.exists() || promptFile.length() == 0L) {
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
            canvas.drawText("SF Editor — Default PDF Setup", 48f, 96f, titlePaint)
            canvas.drawText("Choose 'SF Editor' and tap 'Always' in the Open with dialog.", 48f, 132f, bodyPaint)
            document.finishPage(page)
            FileOutputStream(promptFile).use { out ->
                document.writeTo(out)
            }
        } finally {
            document.close()
        }
    }
    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", promptFile)
}.getOrNull()

/**
 * Immediately triggers Android's bare ACTION_VIEW PDF intent with FileProvider URI and
 * FLAG_GRANT_READ_URI_PERMISSION so Android pops up the native "Open with -> SF Editor -> Always"
 * sheet directly over SF Editor (never wrapped in Intent.createChooser).
 */
private fun launchDirectPdfOpenWithPrompt(context: Context): Boolean {
    val pdfUri = ensureDefaultPdfPromptUri(context) ?: return false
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
    val appDetailsIntent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", targetPackage, null)
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    return runCatching {
        context.startActivity(appDetailsIntent)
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
    var showTroubleshootSheet by remember { mutableStateOf(false) }
    var awaitingChooserResult by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val updated = queryDefaultPdfHandler(context)
                handlerInfo = updated
                if (awaitingChooserResult) {
                    awaitingChooserResult = false
                    // If another app hijacked the PDF automatically without letting the user choose SF Editor,
                    // surface the optional troubleshooting sheet so they can clear defaults in one tap.
                    if (!updated.isSfEditorDefault && !updated.otherDefaultPackage.isNullOrBlank()) {
                        showTroubleshootSheet = true
                    }
                }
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

    fun triggerDirectOpenWithNow() {
        awaitingChooserResult = true
        val launched = launchDirectPdfOpenWithPrompt(context)
        if (!launched) {
            awaitingChooserResult = false
            showTroubleshootSheet = true
        }
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("settings_default_pdf_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = cardBg),
        border = BorderStroke(1.dp, cardBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        if (handlerInfo.isSfEditorDefault) {
                            showTroubleshootSheet = true
                        } else {
                            triggerDirectOpenWithNow()
                        }
                    }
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
                            .clickable { triggerDirectOpenWithNow() }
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

            if (!handlerInfo.isSfEditorDefault) {
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = cardBorder.copy(alpha = 0.7f),
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            handlerInfo = queryDefaultPdfHandler(context)
                            showTroubleshootSheet = true
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("settings_default_pdf_troubleshoot_btn"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.HelpOutline,
                        contentDescription = null,
                        tint = if (isDark) MaterialTheme.colorScheme.primary else SecurityActionPurple,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Having trouble? Clear existing default app",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (isDark) MaterialTheme.colorScheme.primary else SecurityActionPurple,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }

    if (showTroubleshootSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showTroubleshootSheet = false },
            sheetState = sheetState,
            containerColor = if (isDark) BrandDarkSurface else PureWhite,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            DefaultPdfTroubleshootSheetContent(
                handlerInfo = handlerInfo,
                isDark = isDark,
                onOpenAppInfo = {
                    val latest = queryDefaultPdfHandler(context)
                    handlerInfo = latest
                    val targetPkg = if (latest.isSfEditorDefault) {
                        context.packageName
                    } else {
                        latest.otherDefaultPackage ?: context.packageName
                    }
                    showTroubleshootSheet = false
                    launchAppInfoSettings(context, targetPkg)
                },
                onDismiss = { showTroubleshootSheet = false }
            )
        }
    }
}

@Composable
private fun DefaultPdfTroubleshootSheetContent(
    handlerInfo: DefaultPdfHandlerInfo,
    isDark: Boolean,
    onOpenAppInfo: () -> Unit,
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
                    text = if (handlerInfo.isSfEditorDefault) {
                        "Default PDF App Active"
                    } else {
                        "Clear Existing Default App"
                    },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = sfHeadingColor()
                )
                Text(
                    text = when {
                        handlerInfo.isSfEditorDefault -> "SF Editor is set as your Default PDF App"
                        !handlerInfo.otherDefaultAppName.isNullOrBlank() ->
                            "Currently opening with ${handlerInfo.otherDefaultAppName}"
                        else -> "Clear your previous PDF viewer's default setting"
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
                        text = "Active ✓ — PDFs tapped in File Manager, Downloads, WhatsApp, Chrome, and Gmail open directly in SF Editor.",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isDark) BrandSuccessDark else ActiveGreenText,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            OutlinedButton(
                onClick = onOpenAppInfo,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("default_pdf_sheet_open_app_info_btn"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Open App Info")
            }
        } else {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = cardBg,
                border = BorderStroke(1.dp, cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Scroll to the bottom of App Info -> tap 'Open by default' -> tap 'Clear defaults', then come back and tap 'Set Now'.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isDark) MaterialTheme.colorScheme.onSurface else sfHeadingColor(),
                    lineHeight = 21.sp,
                    modifier = Modifier.padding(16.dp)
                )
            }

            Button(
                onClick = onOpenAppInfo,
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
                Text("Open App Info", fontWeight = FontWeight.SemiBold)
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
