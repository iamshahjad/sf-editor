package com.example.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.BrandDarkSurface
import com.example.ui.theme.BrandDeepPurple
import com.example.ui.theme.BrandPrimary
import com.example.ui.theme.BrandSecondary
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SecurityActionPurple
import com.example.ui.theme.sfHeadingColor
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

private val HERO_TAGLINES = listOf(
    "Scan • Edit • Convert • Sign • Compress\nAll-in-one offline document workspace.",
    "Smart Auto-Crop • OCR • Exam Scorecard\n100% private & offline on your device.",
    "Edit Text, Add Watermark & Lock PDFs\nProfessional toolkit right in your pocket.",
    "Merge, Split, Rotate & Resize Seamlessly\nFast, clean, and built for productivity."
)

@Composable
fun HomeAnimatedHeroBanner(
    isDarkSurface: Boolean,
    isWideScreen: Boolean,
    onOpenScanner: () -> Unit,
    onOpenPdf: () -> Unit,
    modifier: Modifier = Modifier
) {
    var activeTaglineIndex by remember { mutableIntStateOf(0) }
    var dragAccumX by remember { mutableFloatStateOf(0f) }

    // Auto-cycle every 3 seconds; restarts cleanly on manual swipe or dot tap
    LaunchedEffect(activeTaglineIndex) {
        delay(3000L)
        activeTaglineIndex = (activeTaglineIndex + 1) % HERO_TAGLINES.size
    }

    val heroContainerColor = if (isDarkSurface) Color(0xFF211A3A) else Color(0xFFF5F0FF)
    val heroBorderColor = if (isDarkSurface) Color(0xFF3A2E66) else BrandSecondary.copy(alpha = 0.7f)
    val heroGradient = if (isDarkSurface) {
        Brush.horizontalGradient(listOf(Color(0xFF231B3E), Color(0xFF1C1633)))
    } else {
        Brush.horizontalGradient(listOf(Color(0xFFF5F0FF), Color(0xFFEDE9FE)))
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = heroContainerColor,
        border = BorderStroke(1.dp, heroBorderColor),
        shadowElevation = 3.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_hero_banner")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(heroGradient)
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Upper Two-Column Animated Showcase
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Left Column: Bold Heading + Animated Taglines + Dots & Live Toolkit Pill
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .pointerInput(Unit) {
                            detectHorizontalDragGestures(
                                onDragStart = { dragAccumX = 0f },
                                onHorizontalDrag = { _, dragAmount ->
                                    dragAccumX += dragAmount
                                },
                                onDragEnd = {
                                    if (dragAccumX <= -36f) {
                                        activeTaglineIndex = (activeTaglineIndex + 1) % HERO_TAGLINES.size
                                    } else if (dragAccumX >= 36f) {
                                        activeTaglineIndex = (activeTaglineIndex - 1 + HERO_TAGLINES.size) % HERO_TAGLINES.size
                                    }
                                    dragAccumX = 0f
                                }
                            )
                        },
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Your Complete Document Studio",
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontSize = if (isWideScreen) 21.sp else 18.5.sp,
                            lineHeight = if (isWideScreen) 26.sp else 23.sp
                        ),
                        fontWeight = FontWeight.Bold,
                        color = sfHeadingColor()
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        AnimatedContent(
                            targetState = activeTaglineIndex,
                            transitionSpec = {
                                (fadeIn(animationSpec = tween(360)) +
                                    slideInVertically(animationSpec = tween(360)) { it / 3 }) togetherWith
                                    (fadeOut(animationSpec = tween(240)) +
                                        slideOutVertically(animationSpec = tween(240)) { -it / 3 })
                            },
                            label = "hero_tagline_carousel"
                        ) { idx ->
                            Text(
                                text = HERO_TAGLINES[idx],
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 11.5.sp,
                                    lineHeight = 16.sp
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("hero_tagline_text")
                            )
                        }
                    }

                    // 4 Indicator Dots + "⚡ Live Toolkit" Pill Badge
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            HERO_TAGLINES.indices.forEach { idx ->
                                val isActive = idx == activeTaglineIndex
                                val dotWidth by animateDpAsState(
                                    targetValue = if (isActive) 14.dp else 6.dp,
                                    animationSpec = tween(260),
                                    label = "hero_dot_w"
                                )
                                Box(
                                    modifier = Modifier
                                        .height(6.dp)
                                        .width(dotWidth)
                                        .clip(CircleShape)
                                        .background(
                                            if (isActive) SecurityActionPurple else BrandSecondary
                                        )
                                        .clickable { activeTaglineIndex = idx }
                                        .testTag("hero_dot_$idx")
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = if (isDarkSurface) Color(0xFF2D224E) else PureWhite.copy(alpha = 0.92f),
                            border = BorderStroke(
                                0.8.dp,
                                if (isDarkSurface) BrandSecondary.copy(alpha = 0.45f) else BrandSecondary
                            )
                        ) {
                            Text(
                                text = "⚡ Live Toolkit",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = if (isDarkSurface) BrandSecondary else BrandDeepPurple,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }

                // Right Column: Theme-Matched Animated Document Studio Illustration
                AnimatedDocumentStudioIllustration(
                    isDarkSurface = isDarkSurface,
                    modifier = Modifier.size(
                        width = if (isWideScreen) 156.dp else 128.dp,
                        height = if (isWideScreen) 146.dp else 126.dp
                    )
                )
            }

            // Bottom Two Action Buttons (Preserved in Exact Positions)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onOpenScanner,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BrandPrimary,
                        contentColor = PureWhite
                    ),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("hero_scan_cta")
                ) {
                    Text(
                        text = "Scan Document",
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1
                    )
                }
                OutlinedButton(
                    onClick = onOpenPdf,
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (isDarkSurface) BrandDarkSurface else PureWhite,
                        contentColor = if (isDarkSurface) BrandSecondary else BrandDeepPurple
                    ),
                    border = BorderStroke(
                        1.dp,
                        if (isDarkSurface) BrandSecondary.copy(alpha = 0.5f) else BrandSecondary
                    ),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("hero_import_pdf_cta")
                ) {
                    Text(
                        text = "Open PDF",
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun AnimatedDocumentStudioIllustration(
    isDarkSurface: Boolean,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "studio_hero_anim")

    // Smooth vertical laser scan sweep (0f..1f..0f)
    val scanProgress by transition.animateFloat(
        initialValue = 0.08f,
        targetValue = 0.92f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scan_beam"
    )

    // Continuous phase (0..2π) for smooth staggered floating bobs & sparkles
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "float_phase"
    )

    val penBob = sin(phase.toDouble()).toFloat()
    val sparklePulseA = 0.45f + 0.55f * ((sin(phase.toDouble() * 2.0) + 1.0) / 2.0).toFloat()
    val sparklePulseB = 0.45f + 0.55f * ((sin(phase.toDouble() * 2.0 + 1.8) + 1.0) / 2.0).toFloat()

    val royalPurple = SecurityActionPurple // #7C3AED
    val brightPurple = Color(0xFF9333EA)
    val softLavender = Color(0xFFDDD6FE)
    val phoneShell = if (isDarkSurface) Color(0xFF3B1F78) else Color(0xFF4C1D95)
    val phoneScreenBg = if (isDarkSurface) Color(0xFF281C4D) else Color(0xFFF3EEFF)

    Box(modifier = modifier) {
        // Core Vector Illustration Canvas (Tilted Smartphone + PDF Page + Scan Laser + Floating Stylus + Sparkles)
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val cx = w * 0.50f
            val cy = h * 0.52f

            // Ambient soft lavender circular glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        softLavender.copy(alpha = if (isDarkSurface) 0.25f else 0.85f),
                        Color.Transparent
                    ),
                    center = Offset(cx, cy),
                    radius = w * 0.52f
                ),
                radius = w * 0.52f,
                center = Offset(cx, cy)
            )

            // Tilted Smartphone + Crisp White PDF Page + Sweeping Laser Beam
            val phoneW = w * 0.50f
            val phoneH = h * 0.74f
            val phoneLeft = cx - phoneW * 0.52f
            val phoneTop = cy - phoneH * 0.50f

            rotate(degrees = -7f, pivot = Offset(cx, cy)) {
                // Soft drop shadow beneath phone
                drawRoundRect(
                    color = royalPurple.copy(alpha = 0.18f),
                    topLeft = Offset(phoneLeft + 3.dp.toPx(), phoneTop + 5.dp.toPx()),
                    size = Size(phoneW, phoneH),
                    cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx())
                )

                // Smartphone outer body
                drawRoundRect(
                    brush = Brush.linearGradient(
                        colors = listOf(phoneShell, royalPurple),
                        start = Offset(phoneLeft, phoneTop),
                        end = Offset(phoneLeft + phoneW, phoneTop + phoneH)
                    ),
                    topLeft = Offset(phoneLeft, phoneTop),
                    size = Size(phoneW, phoneH),
                    cornerRadius = CornerRadius(11.dp.toPx(), 11.dp.toPx())
                )

                // Inner screen bezel
                val pad = 3.2.dp.toPx()
                val scrLeft = phoneLeft + pad
                val scrTop = phoneTop + pad
                val scrW = phoneW - pad * 2f
                val scrH = phoneH - pad * 2f
                drawRoundRect(
                    color = phoneScreenBg,
                    topLeft = Offset(scrLeft, scrTop),
                    size = Size(scrW, scrH),
                    cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                )

                // Tiny speaker pill at top center of phone
                drawRoundRect(
                    color = phoneShell.copy(alpha = 0.75f),
                    topLeft = Offset(scrLeft + scrW * 0.34f, scrTop + 2.2.dp.toPx()),
                    size = Size(scrW * 0.32f, 2.2.dp.toPx()),
                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                )

                // Crisp White Document Sheet inside phone
                val docLeft = scrLeft + scrW * 0.10f
                val docTop = scrTop + scrH * 0.11f
                val docW = scrW * 0.80f
                val docH = scrH * 0.78f
                drawRoundRect(
                    color = PureWhite,
                    topLeft = Offset(docLeft, docTop),
                    size = Size(docW, docH),
                    cornerRadius = CornerRadius(4.5.dp.toPx(), 4.5.dp.toPx())
                )
                drawRoundRect(
                    color = softLavender,
                    topLeft = Offset(docLeft, docTop),
                    size = Size(docW, docH),
                    cornerRadius = CornerRadius(4.5.dp.toPx(), 4.5.dp.toPx()),
                    style = Stroke(width = 0.8.dp.toPx())
                )

                // "PDF" Header Accent Badge inside document top-left
                val badgeW = docW * 0.44f
                val badgeH = docH * 0.14f
                drawRoundRect(
                    brush = Brush.horizontalGradient(listOf(royalPurple, brightPurple)),
                    topLeft = Offset(docLeft + docW * 0.10f, docTop + docH * 0.09f),
                    size = Size(badgeW, badgeH),
                    cornerRadius = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx())
                )
                // Tiny white PDF bars inside badge
                drawLine(
                    color = PureWhite,
                    start = Offset(docLeft + docW * 0.16f, docTop + docH * 0.16f),
                    end = Offset(docLeft + docW * 0.46f, docTop + docH * 0.16f),
                    strokeWidth = 1.6.dp.toPx(),
                    cap = StrokeCap.Round
                )

                // Crisp document content lines
                val lineXs = listOf(0.80f, 0.68f, 0.76f, 0.58f)
                lineXs.forEachIndexed { idx, widthFrac ->
                    val ly = docTop + docH * (0.33f + idx * 0.105f)
                    drawLine(
                        color = if (idx == 0) softLavender else Color(0xFFE9E4F5),
                        start = Offset(docLeft + docW * 0.10f, ly),
                        end = Offset(docLeft + docW * (0.10f + widthFrac), ly),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }

                // Signature baseline + smooth cursive signature stroke
                val sigY = docTop + docH * 0.82f
                drawLine(
                    color = softLavender,
                    start = Offset(docLeft + docW * 0.12f, sigY),
                    end = Offset(docLeft + docW * 0.86f, sigY),
                    strokeWidth = 1.dp.toPx(),
                    cap = StrokeCap.Round
                )
                val sigPath = Path().apply {
                    moveTo(docLeft + docW * 0.16f, sigY - 2.dp.toPx())
                    cubicTo(
                        docLeft + docW * 0.28f, sigY - 9.dp.toPx(),
                        docLeft + docW * 0.36f, sigY + 1.dp.toPx(),
                        docLeft + docW * 0.48f, sigY - 5.dp.toPx()
                    )
                    cubicTo(
                        docLeft + docW * 0.56f, sigY - 8.dp.toPx(),
                        docLeft + docW * 0.64f, sigY - 1.dp.toPx(),
                        docLeft + docW * 0.76f, sigY - 4.dp.toPx()
                    )
                }
                drawPath(
                    path = sigPath,
                    color = royalPurple,
                    style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )

                // Glowing Purple Laser Scan Beam sweeping smoothly up & down across the document
                val beamY = docTop + docH * scanProgress
                val glowH = docH * 0.22f
                val glowTop = (beamY - glowH * 0.5f).coerceIn(docTop, docTop + docH - 2f)
                val glowBottom = (beamY + glowH * 0.5f).coerceIn(glowTop + 2f, docTop + docH)
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            brightPurple.copy(alpha = 0.28f),
                            Color.Transparent
                        ),
                        startY = glowTop,
                        endY = glowBottom
                    ),
                    topLeft = Offset(docLeft, glowTop),
                    size = Size(docW, glowBottom - glowTop)
                )
                drawLine(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            royalPurple.copy(alpha = 0.3f),
                            brightPurple,
                            PureWhite,
                            brightPurple,
                            royalPurple.copy(alpha = 0.3f)
                        )
                    ),
                    start = Offset(docLeft - 2.dp.toPx(), beamY),
                    end = Offset(docLeft + docW + 2.dp.toPx(), beamY),
                    strokeWidth = 2.2.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Sleek Floating Stylus / Fountain Pen hovering near signature line
            val penAnchorX = w * 0.73f
            val penAnchorY = h * 0.66f + penBob * 3.5.dp.toPx()
            rotate(degrees = 34f + penBob * 3.5f, pivot = Offset(penAnchorX, penAnchorY)) {
                val penLen = h * 0.34f
                val penThick = 5.5.dp.toPx()
                // Pen barrel
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(brightPurple, royalPurple, phoneShell),
                        startY = penAnchorY - penLen,
                        endY = penAnchorY
                    ),
                    topLeft = Offset(penAnchorX - penThick / 2f, penAnchorY - penLen),
                    size = Size(penThick, penLen * 0.80f),
                    cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                )
                // Metallic collar ring
                drawRect(
                    color = softLavender,
                    topLeft = Offset(penAnchorX - penThick / 2f, penAnchorY - penLen * 0.22f),
                    size = Size(penThick, 2.dp.toPx())
                )
                // Tapered fountain nib
                val nibPath = Path().apply {
                    moveTo(penAnchorX - penThick * 0.44f, penAnchorY - penLen * 0.20f)
                    lineTo(penAnchorX + penThick * 0.44f, penAnchorY - penLen * 0.20f)
                    lineTo(penAnchorX, penAnchorY + 2.dp.toPx())
                    close()
                }
                drawPath(path = nibPath, color = softLavender)
                drawCircle(
                    color = brightPurple,
                    radius = 1.6.dp.toPx(),
                    center = Offset(penAnchorX, penAnchorY + 2.dp.toPx())
                )
            }

            // Twinkling Lavender Sparkles
            drawFourPointSparkle(
                center = Offset(w * 0.16f, h * 0.28f),
                radius = 5.dp.toPx() * (0.75f + 0.25f * sparklePulseA),
                color = royalPurple.copy(alpha = sparklePulseA)
            )
            drawFourPointSparkle(
                center = Offset(w * 0.84f, h * 0.24f),
                radius = 4.2.dp.toPx() * (0.75f + 0.25f * sparklePulseB),
                color = brightPurple.copy(alpha = sparklePulseB)
            )
            drawFourPointSparkle(
                center = Offset(w * 0.18f, h * 0.78f),
                radius = 3.6.dp.toPx() * (0.75f + 0.25f * sparklePulseB),
                color = softLavender.copy(alpha = sparklePulseB)
            )
        }

        // Floating Micro-Badges ("SCAN", "EDIT", "CONVERT", "SIGN") with staggered gentle bobbing
        HeroMicroBadge(
            label = "SCAN",
            isDarkSurface = isDarkSurface,
            modifier = Modifier
                .align(Alignment.TopStart)
                .offset { IntOffset(2.dp.roundToPx(), (2.dp.toPx() + sin(phase.toDouble()).toFloat() * 3.dp.toPx()).roundToInt()) }
        )
        HeroMicroBadge(
            label = "EDIT",
            isDarkSurface = isDarkSurface,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset { IntOffset((-2).dp.roundToPx(), (6.dp.toPx() + sin(phase.toDouble() + 1.5).toFloat() * 3.dp.toPx()).roundToInt()) }
        )
        HeroMicroBadge(
            label = "CONVERT",
            isDarkSurface = isDarkSurface,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .offset { IntOffset(0, ((-4).dp.toPx() + sin(phase.toDouble() + 3.0).toFloat() * 3.dp.toPx()).roundToInt()) }
        )
        HeroMicroBadge(
            label = "SIGN",
            isDarkSurface = isDarkSurface,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .offset { IntOffset((-2).dp.roundToPx(), ((-6).dp.toPx() + sin(phase.toDouble() + 4.4).toFloat() * 3.dp.toPx()).roundToInt()) }
        )
    }
}

@Composable
private fun HeroMicroBadge(
    label: String,
    isDarkSurface: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (isDarkSurface) Color(0xE62A1F4A) else PureWhite.copy(alpha = 0.94f),
        border = BorderStroke(
            0.8.dp,
            if (isDarkSurface) BrandSecondary.copy(alpha = 0.55f) else Color(0xFFDDD6FE)
        ),
        shadowElevation = 2.dp,
        modifier = modifier
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 8.sp,
                lineHeight = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.4.sp
            ),
            color = if (isDarkSurface) BrandSecondary else SecurityActionPurple,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 5.5.dp, vertical = 2.5.dp)
        )
    }
}

private fun DrawScope.drawFourPointSparkle(
    center: Offset,
    radius: Float,
    color: Color
) {
    val inner = radius * 0.28f
    val path = Path().apply {
        moveTo(center.x, center.y - radius)
        quadraticTo(center.x, center.y, center.x + radius, center.y)
        quadraticTo(center.x, center.y, center.x, center.y + radius)
        quadraticTo(center.x, center.y, center.x - radius, center.y)
        quadraticTo(center.x, center.y, center.x, center.y - radius)
        close()
    }
    drawPath(path = path, color = color)
    drawCircle(color = PureWhite.copy(alpha = color.alpha * 0.7f), radius = inner, center = center)
}
