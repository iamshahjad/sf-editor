package com.example.pdfeditor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.ExamLavender100
import com.example.ui.theme.ExamPurple600
import com.example.ui.theme.ExamPurple700
import com.example.ui.theme.PureWhite

/**
 * Floating/modal text editor for true in-place PDF text editing AND adding/editing styled text boxes.
 * Automatically pre-fills detected font family, weight, italic style, size, and text color.
 */
@Composable
fun PdfTextStyleEditorDialog(
    title: String,
    subtitle: String?,
    initialText: String,
    initialFontSizePt: Float,
    initialColorArgb: Int,
    initialFontFamily: PdfFontStyleFamily,
    initialBold: Boolean,
    initialItalic: Boolean,
    backgroundPatchColorArgb: Int?,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (
        text: String,
        fontSizePt: Float,
        colorArgb: Int,
        fontFamily: PdfFontStyleFamily,
        isBold: Boolean,
        isItalic: Boolean
    ) -> Unit
) {
    var textInput by remember(initialText) { mutableStateOf(initialText) }
    var sizeInput by remember(initialFontSizePt) { mutableFloatStateOf(initialFontSizePt.coerceIn(6f, 54f)) }
    var colorArgb by remember(initialColorArgb) { mutableIntStateOf(initialColorArgb) }
    var fontFamily by remember(initialFontFamily) { mutableStateOf(initialFontFamily) }
    var isBold by remember(initialBold) { mutableStateOf(initialBold) }
    var isItalic by remember(initialItalic) { mutableStateOf(initialItalic) }

    val colorChoices = remember(initialColorArgb) {
        buildList {
            add(initialColorArgb)
            val defaults = listOf(
                0xFF111827.toInt(),
                0xFF0B1F3A.toInt(),
                0xFF1D4ED8.toInt(),
                0xFFDC2626.toInt(),
                0xFF059669.toInt(),
                0xFF6D28D9.toInt()
            )
            defaults.forEach { if (it !in this) add(it) }
        }.take(7)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Live Styled Preview matching the PDF patch & font
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(backgroundPatchColorArgb ?: 0xFFFFFFFF.toInt()),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = textInput.ifBlank { "Preview text" },
                        color = Color(colorArgb),
                        fontFamily = fontFamily.toComposeFontFamily(),
                        fontWeight = if (isBold) FontWeight.Bold else FontWeight.Normal,
                        fontStyle = if (isItalic) FontStyle.Italic else FontStyle.Normal,
                        fontSize = sizeInput.coerceIn(9f, 26f).sp,
                        maxLines = 3,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }

                OutlinedTextField(
                    value = textInput,
                    onValueChange = { textInput = it },
                    label = { Text("Text content") },
                    minLines = 1,
                    maxLines = 5,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("editor_text_input")
                )

                // Font Family selector (Sans-Serif / Serif / Monospace)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Font & Style", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PdfFontStyleFamily.entries.forEach { fam ->
                            FilterChip(
                                selected = fontFamily == fam,
                                onClick = { fontFamily = fam },
                                label = { Text(fam.label, style = MaterialTheme.typography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ExamLavender100,
                                    selectedLabelColor = ExamPurple700
                                )
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = isBold,
                            onClick = { isBold = !isBold },
                            label = { Text("Bold", fontWeight = FontWeight.Bold) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ExamLavender100,
                                selectedLabelColor = ExamPurple700
                            )
                        )
                        FilterChip(
                            selected = isItalic,
                            onClick = { isItalic = !isItalic },
                            label = { Text("Italic", fontStyle = FontStyle.Italic) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ExamLavender100,
                                selectedLabelColor = ExamPurple700
                            )
                        )
                    }
                }

                // Font Size Slider
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Font Size", style = MaterialTheme.typography.labelMedium)
                        Text(
                            "${String.format(java.util.Locale.US, "%.1f", sizeInput)} pt",
                            style = MaterialTheme.typography.labelMedium,
                            color = ExamPurple600,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Slider(
                        value = sizeInput,
                        onValueChange = { sizeInput = it },
                        valueRange = 6f..48f
                    )
                }

                // Text Color Swatches
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Text Color", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        colorChoices.forEach { argb ->
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(Color(argb))
                                    .border(
                                        width = if (colorArgb == argb) 3.dp else 1.dp,
                                        color = if (colorArgb == argb) ExamPurple600 else Color.LightGray,
                                        shape = CircleShape
                                    )
                                    .clickable { colorArgb = argb }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = textInput.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = ExamPurple600, contentColor = PureWhite),
                onClick = {
                    onConfirm(textInput, sizeInput, colorArgb, fontFamily, isBold, isItalic)
                },
                modifier = Modifier.testTag("editor_text_confirm")
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

fun PdfFontStyleFamily.toComposeFontFamily(): FontFamily = when (this) {
    PdfFontStyleFamily.SANS_SERIF -> FontFamily.SansSerif
    PdfFontStyleFamily.SERIF -> FontFamily.Serif
    PdfFontStyleFamily.MONOSPACE -> FontFamily.Monospace
}
