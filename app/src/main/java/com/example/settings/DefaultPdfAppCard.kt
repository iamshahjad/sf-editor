package com.example.settings

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
private const val PDF_DEFAULT_RESET_ALIAS_CLASS = "com.example.PdfDefaultResetAlias"

/**
 * Checks whether SF Editor is currently resolved as the system default PDF viewer
 * via PackageManager.resolveActivity (ACTION_VIEW, application/pdf, MATCH_DEFAULT_ONLY).
 */
fun isSfEditorDefaultPdfApp(context: Context): Boolean {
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

    return resolved?.activityInfo?.packageName == context.packageName
}

/**
 * Briefly toggles the disabled PdfDefaultResetAlias component enabled -> disabled with DONT_KILL_APP
 * so Android invalidates any previously cached default PDF viewer binding without forcing the user
 * to manually open App Info and clear defaults.
 */
private fun invalidateCachedDefaultPdfBinding(context: Context) {
    runCatching {
        val pm = context.packageManager
        val aliasComponent = ComponentName(context.packageName, PDF_DEFAULT_RESET_ALIAS_CLASS)
        pm.setComponentEnabledSetting(
            aliasComponent,
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            PackageManager.DONT_KILL_APP
        )
        pm.setComponentEnabledSetting(
            aliasComponent,
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.DONT_KILL_APP
        )
    }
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
            canvas.drawText("SF Editor — Default PDF Setup", 48f, 96f, titlePaint)
            canvas.drawText("Choose 'SF Editor' and tap 'Always' to open PDFs automatically.", 48f, 132f, bodyPaint)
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
 * One-tap zero-clear flow:
 * 1) Toggles PdfDefaultResetAlias on and back off so Android clears stale PDF default bindings.
 * 2) Generates/reuses sf_default_setup.pdf in cacheDir and fires a bare ACTION_VIEW intent
 *    (never wrapped in Intent.createChooser) so Android displays "Open with -> SF Editor -> Always".
 */
private fun triggerOneTapDefaultPdfSetup(context: Context): Boolean {
    invalidateCachedDefaultPdfBinding(context)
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

@Composable
fun DefaultPdfAppCard(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    var isDefault by remember { mutableStateOf(isSfEditorDefaultPdfApp(context)) }
    var awaitingDefaultConfirmation by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val nowDefault = isSfEditorDefaultPdfApp(context)
                if (awaitingDefaultConfirmation && nowDefault && !isDefault) {
                    Toast.makeText(
                        context.applicationContext,
                        "SF Editor is now set as your Default PDF App!",
                        Toast.LENGTH_LONG
                    ).show()
                }
                isDefault = nowDefault
                awaitingDefaultConfirmation = false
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
        val currentlyDefault = isSfEditorDefaultPdfApp(context)
        isDefault = currentlyDefault
        if (currentlyDefault) {
            Toast.makeText(
                context.applicationContext,
                "SF Editor is already your Default PDF App!",
                Toast.LENGTH_SHORT
            ).show()
            return
        }
        awaitingDefaultConfirmation = true
        val launched = triggerOneTapDefaultPdfSetup(context)
        if (!launched) {
            awaitingDefaultConfirmation = false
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

            if (isDefault) {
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
}
