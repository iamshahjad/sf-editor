package com.example.scanner

import android.graphics.Bitmap
import android.graphics.PointF
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.core.storage.DocumentFileManager
import com.example.ui.theme.DeepNavy950
import com.example.ui.theme.PureWhite
import java.io.File
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

private val CropPurple = Color(0xFF7C3AED)
private val CropLavenderTint = Color(0x287C3AED)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ScannerCropStage(
    state: ScannerUiState,
    fileManager: DocumentFileManager,
    onCornerDrag: (Int, PointF) -> Unit,
    onAutoDetect: () -> Unit,
    onApplyCrop: () -> Unit,
    onBack: () -> Unit
) {
    val page = state.pages.getOrNull(state.selectedPageIndex) ?: return

    // Decode preview asynchronously on IO with EXIF orientation & safe max dimension (prevents black/blank preview)
    val loadedBitmap by produceState<Bitmap?>(initialValue = null, key1 = page.id, key2 = page.rawFilePath) {
        value = fileManager.decodeSampledBitmapFromFile(File(page.rawFilePath), 1600)
    }

    var activeCorner by remember(page.id) { mutableIntStateOf(-1) }
    val latestQuad by rememberUpdatedState(page.quad)

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                title = {
                    Column {
                        Text(
                            text = "Adjust Document Edges",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        if (state.pages.size > 1) {
                            Text(
                                text = "Page ${state.selectedPageIndex + 1} of ${state.pages.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = CropPurple
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("crop_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    TextButton(
                        onClick = onAutoDetect,
                        enabled = !state.isProcessing,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("crop_auto_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoFixHigh,
                            contentDescription = "Auto Detect",
                            tint = CropPurple,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Auto Detect",
                            color = CropPurple,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                    Button(
                        onClick = onApplyCrop,
                        enabled = !state.isProcessing && loadedBitmap != null,
                        colors = ButtonDefaults.buttonColors(containerColor = CropPurple),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .testTag("crop_apply_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Apply Crop",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }
                }
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = if (activeCorner in 0..3) {
                            "Fine-tune corner using the magnifier loupe"
                        } else {
                            "Drag any purple corner handle to align document edges"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    ) { padding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(DeepNavy950)
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            val bmp = loadedBitmap
            val density = LocalDensity.current

            if (bmp == null || bmp.isRecycled) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(color = Color(0xFFC4B5FD))
                    Text(
                        text = "Loading captured document...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = PureWhite.copy(alpha = 0.85f)
                    )
                }
            } else {
                val containerWpx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
                val containerHpx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
                val imgAspect = bmp.width.toFloat() / bmp.height.coerceAtLeast(1).toFloat()
                val containerAspect = containerWpx / containerHpx

                // Exact aspect-ratio-fitted display box (zero stretching, 1:1 normalized coordinate mapping)
                val fittedWpx: Float
                val fittedHpx: Float
                if (imgAspect > containerAspect) {
                    fittedWpx = containerWpx
                    fittedHpx = containerWpx / imgAspect
                } else {
                    fittedHpx = containerHpx
                    fittedWpx = containerHpx * imgAspect
                }

                val fittedWdp = with(density) { fittedWpx.toDp() }
                val fittedHdp = with(density) { fittedHpx.toDp() }
                val imageBitmap = remember(bmp) { bmp.asImageBitmap() }
                val touchHitRadiusPx = with(density) { 56.dp.toPx() }

                Box(
                    modifier = Modifier
                        .size(width = fittedWdp, height = fittedHdp)
                        .pointerInput(page.id, fittedWpx, fittedHpx) {
                            detectDragGestures(
                                onDragStart = { start ->
                                    val corners = latestQuad.asList().map {
                                        Offset(it.x * fittedWpx, it.y * fittedHpx)
                                    }
                                    val nearest = corners.indices.minByOrNull { idx ->
                                        hypot(
                                            (corners[idx].x - start.x).toDouble(),
                                            (corners[idx].y - start.y).toDouble()
                                        )
                                    } ?: -1
                                    val dist = if (nearest in 0..3) {
                                        hypot(
                                            (corners[nearest].x - start.x).toDouble(),
                                            (corners[nearest].y - start.y).toDouble()
                                        ).toFloat()
                                    } else {
                                        Float.MAX_VALUE
                                    }
                                    activeCorner = if (dist <= touchHitRadiusPx * 1.6f) nearest else nearest
                                },
                                onDragEnd = { activeCorner = -1 },
                                onDragCancel = { activeCorner = -1 },
                                onDrag = { change, _ ->
                                    change.consume()
                                    if (activeCorner in 0..3 && fittedWpx > 0f && fittedHpx > 0f) {
                                        val nx = (change.position.x / fittedWpx).coerceIn(0.01f, 0.99f)
                                        val ny = (change.position.y / fittedHpx).coerceIn(0.01f, 0.99f)
                                        onCornerDrag(activeCorner, PointF(nx, ny))
                                    }
                                }
                            )
                        }
                ) {
                    // Fitted document image (exact aspect ratio preserved)
                    Image(
                        bitmap = imageBitmap,
                        contentDescription = "Captured document for edge crop",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.FillBounds
                    )

                    // Dimmed mask outside selected quad + crisp purple quadrilateral + corner handles
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val pts = page.quad.asList().map { Offset(it.x * size.width, it.y * size.height) }

                        // Outer dim mask using EvenOdd fill
                        val maskPath = Path().apply {
                            fillType = PathFillType.EvenOdd
                            moveTo(0f, 0f)
                            lineTo(size.width, 0f)
                            lineTo(size.width, size.height)
                            lineTo(0f, size.height)
                            close()

                            moveTo(pts[0].x, pts[0].y)
                            lineTo(pts[1].x, pts[1].y)
                            lineTo(pts[2].x, pts[2].y)
                            lineTo(pts[3].x, pts[3].y)
                            close()
                        }
                        drawPath(maskPath, Color.Black.copy(alpha = 0.45f))

                        val quadPath = Path().apply {
                            moveTo(pts[0].x, pts[0].y)
                            lineTo(pts[1].x, pts[1].y)
                            lineTo(pts[2].x, pts[2].y)
                            lineTo(pts[3].x, pts[3].y)
                            close()
                        }
                        drawPath(quadPath, CropLavenderTint)
                        drawPath(
                            path = quadPath,
                            color = CropPurple,
                            style = Stroke(
                                width = 3.dp.toPx(),
                                join = StrokeJoin.Round,
                                cap = StrokeCap.Round
                            )
                        )

                        pts.forEachIndexed { idx, p ->
                            val isActive = idx == activeCorner
                            val outerRadius = if (isActive) 15.dp.toPx() else 12.dp.toPx()
                            val innerRadius = if (isActive) 9.dp.toPx() else 7.5.dp.toPx()
                            drawCircle(
                                color = CropPurple.copy(alpha = if (isActive) 0.35f else 0.22f),
                                radius = outerRadius + 5.dp.toPx(),
                                center = p
                            )
                            drawCircle(PureWhite, radius = outerRadius, center = p)
                            drawCircle(CropPurple, radius = innerRadius, center = p)
                        }
                    }

                    // 2.5x Circular Corner Magnifier Loupe (visible only while dragging a corner handle)
                    if (activeCorner in 0..3) {
                        val activePtNorm = page.quad.asList()[activeCorner]
                        val cornerX = activePtNorm.x * fittedWpx
                        val cornerY = activePtNorm.y * fittedHpx

                        val loupeDiameterDp = 112.dp
                        val loupeSizePx = with(density) { loupeDiameterDp.toPx() }
                        val verticalOffsetPx = with(density) { 94.dp.toPx() }

                        // Position cleanly above the finger so touch never obstructs the corner;
                        // if near the very top edge, flip below or clamp inside the canvas
                        val preferredTop = cornerY - verticalOffsetPx - loupeSizePx / 2f
                        val loupeTop = if (preferredTop < 4f) {
                            (cornerY + verticalOffsetPx - loupeSizePx / 2f)
                                .coerceIn(4f, (fittedHpx - loupeSizePx - 4f).coerceAtLeast(4f))
                        } else {
                            preferredTop.coerceIn(4f, (fittedHpx - loupeSizePx - 4f).coerceAtLeast(4f))
                        }
                        val loupeLeft = (cornerX - loupeSizePx / 2f)
                            .coerceIn(4f, (fittedWpx - loupeSizePx - 4f).coerceAtLeast(4f))

                        Surface(
                            modifier = Modifier
                                .offset { IntOffset(loupeLeft.roundToInt(), loupeTop.roundToInt()) }
                                .size(loupeDiameterDp)
                                .shadow(12.dp, CircleShape)
                                .clip(CircleShape)
                                .testTag("crop_magnifier_loupe"),
                            shape = CircleShape,
                            color = DeepNavy950,
                            border = BorderStroke(3.dp, PureWhite)
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val zoomFactor = 2.5f
                                val bitmapCenterX = activePtNorm.x * bmp.width
                                val bitmapCenterY = activePtNorm.y * bmp.height

                                // Compute source region in bitmap pixels for 2.5x magnification relative to display scale
                                val displayToBitmapScale = bmp.width.toFloat() / fittedWpx.coerceAtLeast(1f)
                                val srcSpan = (size.width * displayToBitmapScale / zoomFactor)
                                    .roundToInt()
                                    .coerceIn(24, min(bmp.width, bmp.height))

                                val halfSpan = srcSpan / 2
                                val srcLeft = (bitmapCenterX - halfSpan).roundToInt()
                                val srcTop = (bitmapCenterY - halfSpan).roundToInt()

                                // Clamp source rect within bitmap bounds and compute corresponding crosshair offset
                                val clampedLeft = srcLeft.coerceIn(0, (bmp.width - srcSpan).coerceAtLeast(0))
                                val clampedTop = srcTop.coerceIn(0, (bmp.height - srcSpan).coerceAtLeast(0))
                                val clampedW = srcSpan.coerceAtMost(bmp.width - clampedLeft).coerceAtLeast(1)
                                val clampedH = srcSpan.coerceAtMost(bmp.height - clampedTop).coerceAtLeast(1)

                                drawImage(
                                    image = imageBitmap,
                                    srcOffset = IntOffset(clampedLeft, clampedTop),
                                    srcSize = IntSize(clampedW, clampedH),
                                    dstOffset = IntOffset.Zero,
                                    dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt())
                                )

                                // Draw precise corner crosshair at the exact corner pixel location inside the loupe
                                val crossX = ((bitmapCenterX - clampedLeft) / clampedW.toFloat()) * size.width
                                val crossY = ((bitmapCenterY - clampedTop) / clampedH.toFloat()) * size.height
                                val armLen = 14.dp.toPx()
                                val strokePx = 1.6.dp.toPx()

                                // Subtle white backing stroke for contrast on dark ink
                                drawLine(
                                    color = PureWhite.copy(alpha = 0.85f),
                                    start = Offset(crossX - armLen, crossY),
                                    end = Offset(crossX + armLen, crossY),
                                    strokeWidth = strokePx + 1.5.dp.toPx(),
                                    cap = StrokeCap.Round
                                )
                                drawLine(
                                    color = PureWhite.copy(alpha = 0.85f),
                                    start = Offset(crossX, crossY - armLen),
                                    end = Offset(crossX, crossY + armLen),
                                    strokeWidth = strokePx + 1.5.dp.toPx(),
                                    cap = StrokeCap.Round
                                )
                                // Crisp purple crosshair
                                drawLine(
                                    color = CropPurple,
                                    start = Offset(crossX - armLen, crossY),
                                    end = Offset(crossX + armLen, crossY),
                                    strokeWidth = strokePx,
                                    cap = StrokeCap.Round
                                )
                                drawLine(
                                    color = CropPurple,
                                    start = Offset(crossX, crossY - armLen),
                                    end = Offset(crossX, crossY + armLen),
                                    strokeWidth = strokePx,
                                    cap = StrokeCap.Round
                                )
                                drawCircle(
                                    color = CropPurple,
                                    radius = 3.dp.toPx(),
                                    center = Offset(crossX, crossY)
                                )
                            }
                        }
                    }
                }
            }

            if (state.isProcessing) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.Black.copy(alpha = 0.72f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(
                            color = Color(0xFFC4B5FD),
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.5.dp
                        )
                        Text("Applying perspective crop...", color = PureWhite, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}
