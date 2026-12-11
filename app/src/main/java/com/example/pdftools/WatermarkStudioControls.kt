package com.example.pdftools

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.ExamLavender100
import com.example.ui.theme.ExamPurple600
import com.example.ui.theme.ExamPurple700
import com.example.ui.theme.PureWhite
import kotlin.math.roundToInt

@Composable
fun AddWatermarkControlPanel(
    config: WatermarkAddConfig,
    onConfigChange: (WatermarkAddConfig) -> Unit,
    onPickLogoImage: () -> Unit,
    modifier: Modifier = Modifier
) {
    val swatches = listOf(
        0xFF6D28D9.toInt(),
        0xFF1D4ED8.toInt(),
        0xFF0F172A.toInt(),
        0xFFDC2626.toInt(),
        0xFF059669.toInt(),
        0xFF64748B.toInt()
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Content Type: Text vs Image/Logo
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            WatermarkContentType.entries.forEach { type ->
                val selected = config.contentType == type
                FilterChip(
                    selected = selected,
                    onClick = { onConfigChange(config.copy(contentType = type)) },
                    leadingIcon = {
                        Icon(
                            imageVector = if (type == WatermarkContentType.TEXT) Icons.Filled.TextFields else Icons.Filled.Image,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text(type.label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ExamLavender100,
                        selectedLabelColor = ExamPurple700
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("wm_content_${type.name.lowercase()}")
                )
            }
        }

        // Text or Image Content Input
        if (config.contentType == WatermarkContentType.TEXT) {
            OutlinedTextField(
                value = config.text,
                onValueChange = { onConfigChange(config.copy(text = it)) },
                label = { Text("Watermark Text") },
                placeholder = { Text("e.g., CONFIDENTIAL or Your Name") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("wm_text_input")
            )

            // Color swatches + Font Size
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Color", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    swatches.forEach { argb ->
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(Color(argb))
                                .border(
                                    width = if (config.colorArgb == argb) 2.5.dp else 1.dp,
                                    color = if (config.colorArgb == argb) ExamPurple600 else Color.LightGray,
                                    shape = CircleShape
                                )
                                .clickable { onConfigChange(config.copy(colorArgb = argb)) }
                        )
                    }
                }
            }

            CompactLabeledSlider(
                label = "Font Size",
                valueText = "${config.fontSizePt.roundToInt()} pt",
                value = config.fontSizePt,
                valueRange = 12f..84f,
                onValueChange = { onConfigChange(config.copy(fontSizePt = it)) }
            )
        } else {
            OutlinedButton(
                onClick = onPickLogoImage,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("wm_pick_logo_btn")
            ) {
                Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (config.imagePath == null) "Pick Logo / Image (PNG, JPG)" else "Change Watermark Image")
            }

            CompactLabeledSlider(
                label = "Logo Size",
                valueText = "${(config.imageSizeNorm * 100).roundToInt()}%",
                value = config.imageSizeNorm,
                valueRange = 0.10f..0.65f,
                onValueChange = { onConfigChange(config.copy(imageSizeNorm = it)) }
            )
        }

        // Opacity Slider (10% - 100%)
        CompactLabeledSlider(
            label = "Opacity",
            valueText = "${(config.opacity * 100).roundToInt()}%",
            value = config.opacity,
            valueRange = 0.10f..1.00f,
            onValueChange = { onConfigChange(config.copy(opacity = it)) }
        )

        // Angle Presets + Custom Slider
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Angle", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(-45f to "Diagonal -45°", 0f to "0°", 90f to "90°").forEach { (deg, lbl) ->
                        FilterChip(
                            selected = kotlin.math.abs(config.angleDeg - deg) < 1f,
                            onClick = { onConfigChange(config.copy(angleDeg = deg)) },
                            label = { Text(lbl, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ExamLavender100,
                                selectedLabelColor = ExamPurple700
                            )
                        )
                    }
                }
            }
            Slider(
                value = config.angleDeg,
                onValueChange = { onConfigChange(config.copy(angleDeg = it)) },
                valueRange = -90f..90f
            )
        }

        // WHERE TO PLACE (Position chips + tap/drag hint)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "Where to Place (or tap/drag directly on PDF page)",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold
            )
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(vertical = 2.dp)
            ) {
                items(WatermarkPositionPreset.entries) { preset ->
                    FilterChip(
                        selected = config.positionPreset == preset && config.patternMode == WatermarkPatternMode.SINGLE,
                        onClick = {
                            val nextAngle = if (preset == WatermarkPositionPreset.DIAGONAL_ACROSS) -45f else config.angleDeg
                            onConfigChange(
                                config.copy(
                                    positionPreset = preset,
                                    patternMode = WatermarkPatternMode.SINGLE,
                                    angleDeg = nextAngle
                                )
                            )
                        },
                        label = { Text(preset.label, style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ExamLavender100,
                            selectedLabelColor = ExamPurple700
                        )
                    )
                }
            }
        }

        // HOW MANY (Count / Pattern Selector)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "How Many (Count & Pattern)",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                WatermarkPatternMode.entries.forEach { pattern ->
                    FilterChip(
                        selected = config.patternMode == pattern,
                        onClick = { onConfigChange(config.copy(patternMode = pattern)) },
                        label = {
                            Text(
                                pattern.label,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ExamLavender100,
                            selectedLabelColor = ExamPurple700
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("wm_pattern_${pattern.name.lowercase()}")
                    )
                }
            }

            if (config.patternMode == WatermarkPatternMode.GRID_CUSTOM) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LazyRow(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(listOf(2, 3, 4, 6, 9)) { n ->
                            FilterChip(
                                selected = config.customCount == n,
                                onClick = { onConfigChange(config.copy(customCount = n)) },
                                label = { Text("$n") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ExamLavender100,
                                    selectedLabelColor = ExamPurple700
                                )
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    onConfigChange(config.copy(customCount = (config.customCount - 1).coerceAtLeast(1)))
                                },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(Icons.Filled.Remove, contentDescription = "Decrease count", modifier = Modifier.size(16.dp))
                            }
                            Text(
                                text = "${config.customCount}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                            IconButton(
                                onClick = {
                                    onConfigChange(config.copy(customCount = (config.customCount + 1).coerceAtMost(25)))
                                },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = "Increase count", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }

            if (config.patternMode == WatermarkPatternMode.FULL_TILED) {
                CompactLabeledSlider(
                    label = "Tile Spacing",
                    valueText = "${(config.tileSpacingNorm * 100).roundToInt()}%",
                    value = config.tileSpacingNorm,
                    valueRange = 0.16f..0.46f,
                    onValueChange = { onConfigChange(config.copy(tileSpacingNorm = it)) }
                )
            }
        }

        // WHICH PAGES (Page Range Selector)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Which Pages",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(WatermarkPageScope.entries) { scope ->
                    FilterChip(
                        selected = config.pageScope == scope,
                        onClick = { onConfigChange(config.copy(pageScope = scope)) },
                        label = { Text(scope.label, style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ExamLavender100,
                            selectedLabelColor = ExamPurple700
                        )
                    )
                }
            }
            if (config.pageScope == WatermarkPageScope.CUSTOM_PAGES) {
                OutlinedTextField(
                    value = config.customPagesSpec,
                    onValueChange = { onConfigChange(config.copy(customPagesSpec = it)) },
                    label = { Text("Custom Pages (e.g. 1-3, 5)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
fun RemoveWatermarkControlPanel(
    removeScope: WatermarkRemoveScope,
    detectedElements: List<DetectedWatermarkElement>,
    canUndo: Boolean,
    isBusy: Boolean,
    onScopeChange: (WatermarkRemoveScope) -> Unit,
    onTapDetectedGroup: (DetectedWatermarkElement) -> Unit,
    onScanAndRemoveAll: () -> Unit,
    onUndo: () -> Unit,
    modifier: Modifier = Modifier
) {
    val likelyGroups = detectedElements
        .filter { it.isLikelyWatermark }
        .distinctBy { it.normalizedPatternKey }
        .sortedByDescending { it.occurrenceCountInDoc }
        .take(8)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "Tap any watermark directly on the PDF page to remove all matching instances.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // Scope Toggle: All Pages vs Current Page Only
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Scope:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            WatermarkRemoveScope.entries.forEach { scope ->
                FilterChip(
                    selected = removeScope == scope,
                    onClick = { onScopeChange(scope) },
                    label = { Text(scope.label, style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ExamLavender100,
                        selectedLabelColor = ExamPurple700
                    ),
                    modifier = Modifier.testTag("wm_remove_scope_${scope.name.lowercase()}")
                )
            }
        }

        // Detected Watermark Quick-Remove Chips (if any detected on current page)
        if (likelyGroups.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Detected Watermarks (Tap to Remove All Matching):",
                    style = MaterialTheme.typography.labelSmall,
                    color = ExamPurple700,
                    fontWeight = FontWeight.SemiBold
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(likelyGroups, key = { it.id }) { item ->
                        Surface(
                            onClick = { if (!isBusy) onTapDetectedGroup(item) },
                            shape = RoundedCornerShape(10.dp),
                            color = ExamLavender100,
                            border = BorderStroke(1.dp, ExamPurple600.copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = "${item.text.take(20)} (×${item.occurrenceCountInDoc})",
                                style = MaterialTheme.typography.labelSmall,
                                color = ExamPurple700,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }
        }

        // Quick Action Bar: Scan & Remove All Watermarks + Undo
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onScanAndRemoveAll,
                enabled = !isBusy,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ExamPurple600,
                    contentColor = PureWhite
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("wm_scan_remove_all_btn")
            ) {
                Icon(Icons.Filled.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Scan & Remove All Watermarks", fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }

            if (canUndo) {
                OutlinedButton(
                    onClick = onUndo,
                    enabled = !isBusy,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("wm_remove_undo_btn")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo removal", modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Undo")
                }
            }
        }
    }
}

@Composable
private fun CompactLabeledSlider(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            Text(
                valueText,
                style = MaterialTheme.typography.labelMedium,
                color = ExamPurple600,
                fontWeight = FontWeight.Bold
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange
        )
    }
}
