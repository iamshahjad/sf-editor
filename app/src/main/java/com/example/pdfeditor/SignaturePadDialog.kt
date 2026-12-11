package com.example.pdfeditor

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.SfEditorContainer
import com.example.core.database.SignatureEntity
import com.example.core.ui.rememberSingleImagePicker
import com.example.core.ui.takePersistableReadPermissionSafe
import com.example.ui.theme.ExamLavender100
import com.example.ui.theme.ExamPurple600
import com.example.ui.theme.ExamPurple700
import com.example.ui.theme.PureWhite
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min

private enum class SignSheetTab(val label: String) {
    DRAW("Draw Signature"),
    UPLOAD("Upload Signature")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SignatureStudioDialog(
    container: SfEditorContainer,
    onDismiss: () -> Unit,
    onSignatureSelected: (File) -> Unit
) {
    SignatureStudioSheet(
        container = container,
        onDismiss = onDismiss,
        onSignatureSelected = onSignatureSelected
    )
}

/**
 * Upgraded Sign bottom sheet with Draw Signature (Black, Navy Blue, Royal Blue + stroke slider),
 * Upload Signature (Photo Picker / File Manager + automatic Clean White Background transparent ink toggle),
 * and reusable Saved Signatures strip.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SignatureStudioSheet(
    container: SfEditorContainer,
    onDismiss: () -> Unit,
    onSignatureSelected: (File) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val savedSignatures by container.repository.allSignatures
        .collectAsStateWithLifecycle(initialValue = emptyList())

    var activeTab by remember { mutableStateOf(SignSheetTab.DRAW) }

    // Draw tab state
    val strokes = remember { mutableStateListOf<List<Offset>>() }
    var currentStroke by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var canvasSize by remember { mutableStateOf(IntSize(600, 260)) }
    var inkColor by remember { mutableIntStateOf(0xFF0B1F3A.toInt()) }
    var strokeThickness by remember { mutableFloatStateOf(5.5f) }

    // Upload tab state
    var rawUploadedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var processedUploadedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var cleanWhiteBackground by remember { mutableStateOf(true) }
    var isProcessingUpload by remember { mutableStateOf(false) }

    val inkPalette = listOf(
        0xFF000000.toInt() to "Black",
        0xFF0B1F3A.toInt() to "Navy Blue",
        0xFF1D4ED8.toInt() to "Royal Blue"
    )

    fun loadUploadedUri(uri: android.net.Uri) {
        scope.launch {
            isProcessingUpload = true
            val decoded = container.fileManager.decodeSampledBitmapFromUri(uri, 1200)
            if (decoded != null) {
                rawUploadedBitmap?.takeIf { !it.isRecycled && it !== decoded }?.recycle()
                rawUploadedBitmap = decoded
                activeTab = SignSheetTab.UPLOAD
            }
            isProcessingUpload = false
        }
    }

    val launchPhotoPicker = rememberSingleImagePicker { uri ->
        loadUploadedUri(uri)
    }

    val fileManagerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            context.takePersistableReadPermissionSafe(uri)
            loadUploadedUri(uri)
        }
    }

    // Re-process uploaded signature whenever source bitmap or transparency toggle changes
    LaunchedEffect(rawUploadedBitmap, cleanWhiteBackground) {
        val raw = rawUploadedBitmap
        if (raw == null || raw.isRecycled) {
            processedUploadedBitmap = null
            return@LaunchedEffect
        }
        isProcessingUpload = true
        val processed = withContext(Dispatchers.Default) {
            processSignatureTransparency(raw, removeWhiteBackground = cleanWhiteBackground)
        }
        val old = processedUploadedBitmap
        processedUploadedBitmap = processed
        if (old != null && !old.isRecycled && old !== raw && old !== processed) {
            old.recycle()
        }
        isProcessingUpload = false
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Sheet Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Add Signature",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Draw a new signature or upload a photo/scan",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = onDismiss) { Text("Close") }
            }

            // Saved Reusable Signatures Strip
            if (savedSignatures.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Saved Signatures",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(savedSignatures, key = { it.id }) { sig ->
                            SavedSignatureCard(
                                sig = sig,
                                onSelect = {
                                    val f = File(sig.imagePath)
                                    if (f.exists()) onSignatureSelected(f)
                                },
                                onDelete = { scope.launch { container.repository.deleteSignature(sig) } }
                            )
                        }
                    }
                }
            }

            // Two Clear Mode Tabs: Draw Signature | Upload Signature
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SignSheetTab.entries.forEach { tab ->
                        val selected = activeTab == tab
                        Surface(
                            onClick = { activeTab = tab },
                            shape = RoundedCornerShape(11.dp),
                            color = if (selected) ExamPurple600 else Color.Transparent,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 44.dp)
                                .testTag("sign_tab_${tab.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (tab == SignSheetTab.DRAW) Icons.Filled.Draw else Icons.Filled.UploadFile,
                                    contentDescription = null,
                                    tint = if (selected) PureWhite else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (selected) PureWhite else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            when (activeTab) {
                SignSheetTab.DRAW -> {
                    // Ink Color Selector + Clear button
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        inkPalette.forEach { (argb, label) ->
                            val selected = inkColor == argb
                            Surface(
                                onClick = { inkColor = argb },
                                shape = RoundedCornerShape(20.dp),
                                color = if (selected) ExamLavender100 else Color.Transparent,
                                border = BorderStroke(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) ExamPurple600 else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(14.dp)
                                            .clip(CircleShape)
                                            .background(Color(argb))
                                    )
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) ExamPurple700 else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        TextButton(
                            onClick = { strokes.clear(); currentStroke = emptyList() },
                            modifier = Modifier.testTag("signature_clear_btn")
                        ) {
                            Text("Clear")
                        }
                    }

                    // Smooth Finger-Drawing Pad
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(190.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.White)
                            .border(1.5.dp, ExamPurple600.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                            .onSizeChanged { canvasSize = it }
                            .testTag("signature_draw_pad")
                            .pointerInput(Unit) {
                                detectDragGestures(
                                    onDragStart = { pos -> currentStroke = listOf(pos) },
                                    onDragEnd = {
                                        if (currentStroke.size > 1) strokes.add(currentStroke)
                                        currentStroke = emptyList()
                                    },
                                    onDragCancel = { currentStroke = emptyList() },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        currentStroke = currentStroke + change.position
                                    }
                                )
                            }
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            // Subtle baseline guide
                            drawLine(
                                color = Color(0xFFE2E8F0),
                                start = Offset(28f, size.height * 0.78f),
                                end = Offset(size.width - 28f, size.height * 0.78f),
                                strokeWidth = 2f
                            )
                            val strokeStyle = Stroke(
                                width = strokeThickness,
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                            val color = Color(inkColor)
                            (strokes + listOf(currentStroke)).forEach { pts ->
                                if (pts.size > 1) {
                                    val p = buildSmoothComposePath(pts)
                                    drawPath(p, color, style = strokeStyle)
                                }
                            }
                        }
                        if (strokes.isEmpty() && currentStroke.isEmpty()) {
                            Text(
                                text = "Sign here with finger or stylus",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF94A3B8),
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 14.dp)
                            )
                        }
                    }

                    // Stroke Thickness Slider
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Stroke Thickness", style = MaterialTheme.typography.labelMedium)
                            Text(
                                "${strokeThickness.toInt()} px",
                                style = MaterialTheme.typography.labelMedium,
                                color = ExamPurple600,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Slider(
                            value = strokeThickness,
                            onValueChange = { strokeThickness = it },
                            valueRange = 2f..12f,
                            modifier = Modifier.testTag("signature_thickness_slider")
                        )
                    }

                    Button(
                        enabled = strokes.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ExamPurple600,
                            contentColor = PureWhite
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .testTag("signature_save_use_btn"),
                        onClick = {
                            scope.launch {
                                val file = saveDrawnSignaturePng(
                                    container = container,
                                    strokes = strokes.toList(),
                                    canvasSize = canvasSize,
                                    inkColorArgb = inkColor,
                                    strokeThicknessPx = strokeThickness,
                                    name = "Signature_${System.currentTimeMillis() % 10000}"
                                )
                                onSignatureSelected(file)
                            }
                        }
                    ) {
                        Text("Use Signature", fontWeight = FontWeight.SemiBold)
                    }
                }

                SignSheetTab.UPLOAD -> {
                    // Photo Picker & File Manager Launchers
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = launchPhotoPicker,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ExamPurple600,
                                contentColor = PureWhite
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("signature_pick_photo_btn")
                        ) {
                            Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Photos", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = {
                                fileManagerLauncher.launch(arrayOf("image/png", "image/jpeg", "image/webp"))
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("signature_pick_file_btn")
                        ) {
                            Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("File Manager", maxLines = 1)
                        }
                    }

                    // Clean White Background (Transparent Ink) Toggle — ON by default
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoFixHigh,
                                contentDescription = null,
                                tint = ExamPurple600,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Clean White Background (Transparent Ink)",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Removes paper background & sharpens dark ink so it blends onto any PDF",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = cleanWhiteBackground,
                                onCheckedChange = { cleanWhiteBackground = it },
                                modifier = Modifier.testTag("signature_clean_bg_switch")
                            )
                        }
                    }

                    // Checkerboard Transparency Preview Box
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(170.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .border(1.5.dp, ExamPurple600.copy(alpha = 0.4f), RoundedCornerShape(16.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        // Subtle transparency checkerboard
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val tile = 16.dp.toPx()
                            val cols = (size.width / tile).toInt() + 1
                            val rows = (size.height / tile).toInt() + 1
                            for (r in 0 until rows) {
                                for (c in 0 until cols) {
                                    val isEven = (r + c) % 2 == 0
                                    drawRect(
                                        color = if (isEven) Color(0xFFF8FAFC) else Color(0xFFE2E8F0),
                                        topLeft = Offset(c * tile, r * tile),
                                        size = Size(tile, tile)
                                    )
                                }
                            }
                        }

                        when {
                            isProcessingUpload -> CircularProgressIndicator(color = ExamPurple600)
                            processedUploadedBitmap != null -> {
                                Image(
                                    bitmap = processedUploadedBitmap!!.asImageBitmap(),
                                    contentDescription = "Uploaded signature preview",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(14.dp)
                                )
                            }
                            else -> {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.padding(16.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.UploadFile,
                                        contentDescription = null,
                                        tint = ExamPurple600.copy(alpha = 0.65f),
                                        modifier = Modifier.size(32.dp)
                                    )
                                    Text(
                                        text = "Select a PNG, JPG, or WEBP photo of your signature",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFF475569)
                                    )
                                }
                            }
                        }
                    }

                    Button(
                        enabled = processedUploadedBitmap != null && !isProcessingUpload,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ExamPurple600,
                            contentColor = PureWhite
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .testTag("signature_use_uploaded_btn"),
                        onClick = {
                            val bmpToSave = processedUploadedBitmap ?: return@Button
                            scope.launch {
                                val file = saveUploadedSignaturePng(
                                    container = container,
                                    bitmap = bmpToSave,
                                    name = "UploadSig_${System.currentTimeMillis() % 10000}"
                                )
                                onSignatureSelected(file)
                            }
                        }
                    ) {
                        Text("Use Signature", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

private fun buildSmoothComposePath(pts: List<Offset>): Path {
    val path = Path()
    if (pts.isEmpty()) return path
    path.moveTo(pts.first().x, pts.first().y)
    if (pts.size == 2) {
        path.lineTo(pts[1].x, pts[1].y)
        return path
    }
    for (i in 1 until pts.size - 1) {
        val midX = (pts[i].x + pts[i + 1].x) / 2f
        val midY = (pts[i].y + pts[i + 1].y) / 2f
        path.quadraticTo(pts[i].x, pts[i].y, midX, midY)
    }
    path.lineTo(pts.last().x, pts.last().y)
    return path
}

/**
 * Removes light/white paper background into clean transparency while sharpening dark ink strokes,
 * then auto-crops empty transparent margins so the signature blends seamlessly onto any PDF page.
 */
internal fun processSignatureTransparency(
    source: Bitmap,
    removeWhiteBackground: Boolean
): Bitmap {
    val w = source.width.coerceAtLeast(1)
    val h = source.height.coerceAtLeast(1)
    val pixels = IntArray(w * h)
    source.getPixels(pixels, 0, w, 0, 0, w, h)

    if (!removeWhiteBackground) {
        return source.copy(Bitmap.Config.ARGB_8888, false)
    }

    // Estimate paper background luminance from border pixels (handles warm/shaded phone photos too)
    val borderLumas = ArrayList<Int>(200)
    val stepX = max(1, w / 40)
    val stepY = max(1, h / 40)
    var x = 0
    while (x < w) {
        val topP = pixels[x]
        val botP = pixels[(h - 1) * w + x]
        if (AndroidColor.alpha(topP) > 200) borderLumas.add(pixelLuma(topP))
        if (AndroidColor.alpha(botP) > 200) borderLumas.add(pixelLuma(botP))
        x += stepX
    }
    var y = 0
    while (y < h) {
        val leftP = pixels[y * w]
        val rightP = pixels[y * w + (w - 1)]
        if (AndroidColor.alpha(leftP) > 200) borderLumas.add(pixelLuma(leftP))
        if (AndroidColor.alpha(rightP) > 200) borderLumas.add(pixelLuma(rightP))
        y += stepY
    }

    val paperLuma = if (borderLumas.size >= 10) {
        borderLumas.sort()
        borderLumas[(borderLumas.size * 0.65f).toInt().coerceIn(0, borderLumas.lastIndex)]
            .coerceIn(145, 250)
    } else {
        235
    }

    // Pixels above whiteCutoff become fully transparent; pixels below inkCutoff stay solid & sharpened
    val whiteCutoff = (paperLuma - 18).coerceIn(130, 232)
    val inkCutoff = (whiteCutoff - 65).coerceIn(55, 175)
    val rampSpan = (whiteCutoff - inkCutoff).coerceAtLeast(1).toFloat()

    var minX = w
    var minY = h
    var maxX = -1
    var maxY = -1

    for (row in 0 until h) {
        val rowOffset = row * w
        for (col in 0 until w) {
            val c = pixels[rowOffset + col]
            val srcAlpha = AndroidColor.alpha(c)
            if (srcAlpha < 20) {
                pixels[rowOffset + col] = AndroidColor.TRANSPARENT
                continue
            }
            val r = AndroidColor.red(c)
            val g = AndroidColor.green(c)
            val b = AndroidColor.blue(c)
            val luma = (r * 299 + g * 587 + b * 114) / 1000
            val maxCh = max(r, max(g, b))
            val minCh = min(r, min(g, b))
            val saturation = maxCh - minCh

            // Keep colorful blue/indigo ink even if medium-light, while removing neutral white/gray paper
            val effectiveLuma = if (saturation > 38) luma - saturation / 2 else luma

            if (effectiveLuma >= whiteCutoff) {
                pixels[rowOffset + col] = AndroidColor.TRANSPARENT
            } else {
                val outAlpha = if (effectiveLuma <= inkCutoff) {
                    srcAlpha
                } else {
                    val t = ((whiteCutoff - effectiveLuma) / rampSpan).coerceIn(0f, 1f)
                    // Smooth S-curve for crisp anti-aliased edges
                    val smooth = t * t * (3f - 2f * t)
                    (srcAlpha * smooth).toInt().coerceIn(0, 255)
                }

                if (outAlpha < 18) {
                    pixels[rowOffset + col] = AndroidColor.TRANSPARENT
                } else {
                    // Gently deepen & sharpen dark ink pixels for crisp contrast on PDF pages
                    val darken = 0.84f
                    val nr = (r * darken).toInt().coerceIn(0, 255)
                    val ng = (g * darken).toInt().coerceIn(0, 255)
                    val nb = (b * darken).toInt().coerceIn(0, 255)
                    pixels[rowOffset + col] = AndroidColor.argb(outAlpha, nr, ng, nb)

                    if (outAlpha > 40) {
                        if (col < minX) minX = col
                        if (col > maxX) maxX = col
                        if (row < minY) minY = row
                        if (row > maxY) maxY = row
                    }
                }
            }
        }
    }

    val outFull = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    outFull.setPixels(pixels, 0, w, 0, 0, w, h)

    // Auto-crop tightly around the signature with a small padding
    if (maxX > minX && maxY > minY) {
        val pad = max(8, min(w, h) / 40)
        val cropX = (minX - pad).coerceAtLeast(0)
        val cropY = (minY - pad).coerceAtLeast(0)
        val cropW = (maxX - minX + 1 + pad * 2).coerceAtMost(w - cropX).coerceAtLeast(1)
        val cropH = (maxY - minY + 1 + pad * 2).coerceAtMost(h - cropY).coerceAtLeast(1)
        val cropped = Bitmap.createBitmap(outFull, cropX, cropY, cropW, cropH)
        if (cropped !== outFull) outFull.recycle()
        return cropped
    }
    return outFull
}

private fun pixelLuma(c: Int): Int {
    return (AndroidColor.red(c) * 299 + AndroidColor.green(c) * 587 + AndroidColor.blue(c) * 114) / 1000
}

@Composable
private fun SavedSignatureCard(
    sig: SignatureEntity,
    onSelect: () -> Unit,
    onDelete: () -> Unit
) {
    val bmp = remember(sig.imagePath) {
        BitmapFactory.decodeFile(sig.imagePath)
    }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color.White,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
        modifier = Modifier
            .width(126.dp)
            .clickable(onClick = onSelect)
    ) {
        Column(modifier = Modifier.padding(6.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp),
                contentAlignment = Alignment.Center
            ) {
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = sig.name,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    sig.name,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = Color(0xFF0F172A),
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDelete, modifier = Modifier.size(24.dp)) {
                    Icon(
                        Icons.Filled.Delete,
                        contentDescription = "Delete signature",
                        tint = Color(0xFF64748B),
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

private suspend fun saveDrawnSignaturePng(
    container: SfEditorContainer,
    strokes: List<List<Offset>>,
    canvasSize: IntSize,
    inkColorArgb: Int,
    strokeThicknessPx: Float,
    name: String
): File = withContext(Dispatchers.IO) {
    val outW = 900
    val outH = 380
    val scaleX = outW.toFloat() / canvasSize.width.coerceAtLeast(1)
    val scaleY = outH.toFloat() / canvasSize.height.coerceAtLeast(1)
    val avgScale = (scaleX + scaleY) / 2f

    val bitmap = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bitmap)
    canvas.drawColor(AndroidColor.TRANSPARENT)

    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = inkColorArgb
        style = Paint.Style.STROKE
        strokeWidth = (strokeThicknessPx * avgScale).coerceIn(3f, 26f)
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    var minX = outW.toFloat()
    var minY = outH.toFloat()
    var maxX = 0f
    var maxY = 0f

    strokes.forEach { pts ->
        if (pts.size > 1) {
            val path = AndroidPath().apply {
                val x0 = pts.first().x * scaleX
                val y0 = pts.first().y * scaleY
                moveTo(x0, y0)
                minX = min(minX, x0); maxX = max(maxX, x0)
                minY = min(minY, y0); maxY = max(maxY, y0)
                for (i in 1 until pts.size - 1) {
                    val cx = pts[i].x * scaleX
                    val cy = pts[i].y * scaleY
                    val nx = (pts[i].x + pts[i + 1].x) * 0.5f * scaleX
                    val ny = (pts[i].y + pts[i + 1].y) * 0.5f * scaleY
                    quadTo(cx, cy, nx, ny)
                    minX = min(minX, cx); maxX = max(maxX, cx)
                    minY = min(minY, cy); maxY = max(maxY, cy)
                }
                val xl = pts.last().x * scaleX
                val yl = pts.last().y * scaleY
                lineTo(xl, yl)
                minX = min(minX, xl); maxX = max(maxX, xl)
                minY = min(minY, yl); maxY = max(maxY, yl)
            }
            canvas.drawPath(path, paint)
        }
    }

    val pad = (paint.strokeWidth * 2f).toInt().coerceAtLeast(16)
    val finalBitmap = if (maxX > minX && maxY > minY) {
        val cx = (minX.toInt() - pad).coerceAtLeast(0)
        val cy = (minY.toInt() - pad).coerceAtLeast(0)
        val cw = (maxX.toInt() - minX.toInt() + pad * 2).coerceAtMost(outW - cx).coerceAtLeast(20)
        val ch = (maxY.toInt() - minY.toInt() + pad * 2).coerceAtMost(outH - cy).coerceAtLeast(20)
        Bitmap.createBitmap(bitmap, cx, cy, cw, ch).also {
            if (it !== bitmap) bitmap.recycle()
        }
    } else {
        bitmap
    }

    val file = container.fileManager.createUniqueFile(container.fileManager.signaturesDir, name, "png")
    FileOutputStream(file).use { out ->
        finalBitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
    }
    finalBitmap.recycle()
    container.repository.saveSignature(name, file)
    file
}

private suspend fun saveUploadedSignaturePng(
    container: SfEditorContainer,
    bitmap: Bitmap,
    name: String
): File = withContext(Dispatchers.IO) {
    val file = container.fileManager.createUniqueFile(container.fileManager.signaturesDir, name, "png")
    FileOutputStream(file).use { out ->
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
    }
    container.repository.saveSignature(name, file)
    file
}
