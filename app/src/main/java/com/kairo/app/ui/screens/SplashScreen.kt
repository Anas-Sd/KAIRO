package com.kairo.app.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin

private const val TOTAL_CANVAS_SEC = 9.6f
private const val K_START_SEC = 0.95f
private const val K_DURATION_SEC = 3.05f
// Exact instant where easeInOutSine((t - K_START_SEC) / K_DURATION_SEC) reaches 0.60
private val HG_START_SEC: Float =
    K_START_SEC + (acos(1.0 - 2.0 * 0.60).toFloat() / PI.toFloat()) * K_DURATION_SEC
private const val HG_DURATION_SEC = 2.45f
private val SAND_APPEAR_START_SEC: Float = HG_START_SEC + HG_DURATION_SEC
private val SAND_FLOW_START_SEC: Float = SAND_APPEAR_START_SEC + 0.12f
private const val SAND_FLOW_DURATION_SEC = 3.55f
private val SETTLE_START_SEC: Float = SAND_FLOW_START_SEC + SAND_FLOW_DURATION_SEC

private data class GrainSpec(
    val phase: Float,
    val speed: Float,
    val driftX: Float,
    val radius: Float,
    val color: Color
)

private fun clamp01(v: Float): Float = v.coerceIn(0f, 1f)

private fun easeOutCubic(t: Float): Float {
    val u = 1f - clamp01(t)
    return 1f - u * u * u
}

private fun easeInOutSine(t: Float): Float =
    0.5f * (1f - cos(PI.toFloat() * clamp01(t)))

private fun easeInOutCubic(t: Float): Float {
    val u = clamp01(t)
    return if (u < 0.5f) 4f * u * u * u else 1f - (-2f * u + 2f).pow(3) / 2f
}

private fun sampleCubicPoints(
    p0: Offset,
    p1: Offset,
    p2: Offset,
    p3: Offset,
    steps: Int = 36
): List<Offset> = List(steps + 1) { i ->
    val t = i.toFloat() / steps
    val mt = 1f - t
    val mt2 = mt * mt
    val t2 = t * t
    Offset(
        x = mt2 * mt * p0.x + 3f * mt2 * t * p1.x + 3f * mt * t2 * p2.x + t2 * t * p3.x,
        y = mt2 * mt * p0.y + 3f * mt2 * t * p1.y + 3f * mt * t2 * p2.y + t2 * t * p3.y
    )
}

private fun tracePolylinePath(
    points: List<Offset>,
    progress: Float,
    outPath: Path
): Offset? {
    val p = clamp01(progress)
    if (p <= 0f || points.size < 2) return null

    var totalLen = 0f
    val cumLen = FloatArray(points.size)
    for (i in 1 until points.size) {
        totalLen += hypot(points[i].x - points[i - 1].x, points[i].y - points[i - 1].y)
        cumLen[i] = totalLen
    }
    if (totalLen <= 0.0001f) return null

    val targetLen = totalLen * p
    outPath.reset()
    outPath.moveTo(points[0].x, points[0].y)

    var tip = points[0]
    for (i in 1 until points.size) {
        val prev = cumLen[i - 1]
        val next = cumLen[i]
        if (next <= targetLen || p >= 0.9999f) {
            outPath.lineTo(points[i].x, points[i].y)
            tip = points[i]
        } else {
            val span = (next - prev).coerceAtLeast(0.0001f)
            val localT = clamp01((targetLen - prev) / span)
            tip = Offset(
                x = points[i - 1].x + (points[i].x - points[i - 1].x) * localT,
                y = points[i - 1].y + (points[i].y - points[i - 1].y) * localT
            )
            outPath.lineTo(tip.x, tip.y)
            break
        }
    }
    return tip
}

private fun DrawScope.drawSpark(pt: Offset?, color: Color, radius: Float) {
    if (pt == null) return
    val r = radius * 3.2f
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color.White, color, Color.Transparent),
            center = pt,
            radius = r
        ),
        radius = r,
        center = pt
    )
}

@Composable
fun KairoSplashScreen(
    onAnimationFinished: () -> Unit
) {
    val masterProgress = remember { Animatable(0f) }
    val textAlpha = remember { Animatable(0f) }
    val overallAlpha = remember { Animatable(1f) }

    // Pre-allocated paths to eliminate per-frame allocations
    val kMetalPath = remember { Path() }
    val tracePath = remember { Path() }
    val hgInteriorPath = remember { Path() }
    val sandTopPath = remember { Path() }
    val sandBotPath = remember { Path() }
    val bezelClipPath = remember { Path() }

    // Deterministic shimmering sand grain specs
    val grainSpecs = remember {
        val colors = listOf(
            Color(0xFFF3E8FF),
            Color(0xFFDDD6FE),
            Color(0xFFC084FC),
            Color(0xFFA855F7)
        )
        List(26) { i ->
            val golden = (i * 0.6180339f) % 1f
            GrainSpec(
                phase = golden,
                speed = 1.05f + (i % 5) * 0.16f,
                driftX = ((i % 7) - 3) * 0.62f,
                radius = 1.05f + (i % 3) * 0.42f,
                color = colors[i % colors.size]
            )
        }
    }

    LaunchedEffect(Unit) {
        launch {
            kotlinx.coroutines.delay(1400)
            textAlpha.animateTo(1f, animationSpec = tween(900, easing = FastOutSlowInEasing))
        }
        masterProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = (TOTAL_CANVAS_SEC * 1000).toInt(),
                easing = LinearEasing
            )
        )
        overallAlpha.animateTo(0f, animationSpec = tween(520, easing = FastOutSlowInEasing))
        onAnimationFinished()
    }

    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .alpha(overallAlpha.value)
            .background(Color(0xFF09090B))
            .clickable(
                interactionSource = interactionSource,
                indication = null
            ) { onAnimationFinished() },
        contentAlignment = Alignment.Center
    ) {
        val elapsed = masterProgress.value * TOTAL_CANVAS_SEC
        val dialProgress = easeOutCubic(elapsed / 1.35f)
        val kProgress = easeInOutSine((elapsed - K_START_SEC) / K_DURATION_SEC)
        val hgProgress = if (kProgress >= 0.60f) {
            easeInOutCubic((elapsed - HG_START_SEC) / HG_DURATION_SEC)
        } else {
            0f
        }
        val hgComplete = hgProgress >= 0.999f
        val sandAppear = if (hgComplete) {
            easeOutCubic((elapsed - SAND_APPEAR_START_SEC) / 0.24f)
        } else {
            0f
        }
        val sandFlow = if (hgComplete) {
            easeInOutSine((elapsed - SAND_FLOW_START_SEC) / SAND_FLOW_DURATION_SEC)
        } else {
            0f
        }
        val settleProgress = if (elapsed >= SETTLE_START_SEC) {
            clamp01((elapsed - SETTLE_START_SEC) / 0.75f)
        } else {
            0f
        }

        val ambientAlpha = 0.26f + 0.34f * sandAppear + 0.08f * sin(elapsed * 2.2f)

        // Ambient blurred backdrop glow
        Box(
            modifier = Modifier
                .size(340.dp)
                .scale(1.08f)
                .alpha(ambientAlpha.coerceIn(0f, 1f))
                .blur(88.dp)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF8B5CF6).copy(alpha = 0.45f),
                            Color(0xFF4C1D95).copy(alpha = 0.30f),
                            Color(0xFF10B981).copy(alpha = 0.16f),
                            Color.Transparent
                        )
                    ),
                    shape = CircleShape
                )
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier.size(332.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val s = size.minDimension / 345f
                    val bezelR = 148f * s

                    // -------------------------------------------------------
                    // A. Outer Dark Bezel & 60-Tick Emerald Clock Dial
                    // -------------------------------------------------------
                    if (dialProgress > 0f) {
                        val dialAlpha = clamp01(dialProgress * 1.4f)
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    Color(0xFF10121B),
                                    Color(0xFF090A0F),
                                    Color(0xFF06070B)
                                ),
                                center = Offset(cx, cy - 22f * s),
                                radius = bezelR
                            ),
                            radius = bezelR,
                            center = Offset(cx, cy),
                            alpha = dialAlpha
                        )

                        // Outer bezel arc sweep
                        drawArc(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    Color(0xFF4B4666),
                                    Color(0xFF282738),
                                    Color(0xFF3B3752)
                                ),
                                start = Offset(cx - bezelR, cy - bezelR),
                                end = Offset(cx + bezelR, cy + bezelR)
                            ),
                            startAngle = -90f,
                            sweepAngle = 360f * dialProgress,
                            useCenter = false,
                            topLeft = Offset(cx - bezelR + 2f * s, cy - bezelR + 2f * s),
                            size = Size((bezelR - 2f * s) * 2f, (bezelR - 2f * s) * 2f),
                            alpha = dialAlpha,
                            style = Stroke(width = 6f * s, cap = StrokeCap.Round)
                        )

                        // Subtle inner violet bezel highlight
                        val innerRimR = bezelR - 10f * s
                        drawArc(
                            color = Color(0xFFA78BFA).copy(alpha = 0.14f * dialAlpha),
                            startAngle = -90f,
                            sweepAngle = 360f * dialProgress,
                            useCenter = false,
                            topLeft = Offset(cx - innerRimR, cy - innerRimR),
                            size = Size(innerRimR * 2f, innerRimR * 2f),
                            style = Stroke(width = 1.2f * s)
                        )

                        // 60 Precision Emerald Clock Ticks + Cardinal Inner Dots
                        val totalTicks = 60
                        val tickOuter = 132f * s
                        val dialRotDeg = (1f - dialProgress) * -24f

                        rotate(degrees = dialRotDeg, pivot = Offset(cx, cy)) {
                            for (i in 0 until totalTicks) {
                                val frac = i.toFloat() / totalTicks
                                val tickVis = clamp01((dialProgress - frac * 0.72f) / 0.28f)
                                if (tickVis <= 0f) continue

                                val angleRad = (-PI / 2.0 + frac * PI * 2.0).toFloat()
                                val isCardinal = i % 15 == 0
                                val isHour = i % 5 == 0

                                val tickLen = if (isCardinal) 15f * s else if (isHour) 11.5f * s else 7.5f * s
                                val outer = tickOuter
                                val inner = outer - tickLen * tickVis

                                val tickColor = when {
                                    isCardinal -> Color(0xFF4AF8B0).copy(alpha = 0.98f * tickVis)
                                    isHour -> Color(0xFF34D399).copy(alpha = 0.88f * tickVis)
                                    else -> Color(0xFF10B981).copy(alpha = 0.46f * tickVis)
                                }
                                val strokeW = if (isCardinal) 3.1f * s else if (isHour) 2.0f * s else 1.25f * s

                                val cosA = cos(angleRad)
                                val sinA = sin(angleRad)
                                drawLine(
                                    color = tickColor,
                                    start = Offset(cx + cosA * inner, cy + sinA * inner),
                                    end = Offset(cx + cosA * outer, cy + sinA * outer),
                                    strokeWidth = strokeW,
                                    cap = StrokeCap.Round
                                )

                                if (isCardinal) {
                                    val dotR = tickOuter - 22.5f * s
                                    val pulseDot = if (settleProgress > 0f) {
                                        1f + 0.18f * sin(settleProgress * PI.toFloat())
                                    } else {
                                        1f
                                    }
                                    drawCircle(
                                        color = Color(0xFF4AF8B0).copy(alpha = tickVis),
                                        radius = 2.4f * s * tickVis * pulseDot,
                                        center = Offset(cx + cosA * dotR, cy + sinA * dotR)
                                    )
                                }
                            }
                        }
                    }

                    // Logo K + Hourglass Anchor Coordinates
                    val kLeftOuter = cx - 58f * s
                    val kLeftInner = cx - 42f * s
                    val kRightTip = cx + 60f * s
                    val kRightInner = cx + 41f * s
                    val kTopOuter = cy - 55f * s
                    val kTopInner = cy - 43f * s
                    val kBotOuter = cy + 55f * s
                    val kBotInner = cy + 43f * s
                    val kRightWaistOuter = cx + 16f * s
                    val kRightWaistInner = cx + 4.5f * s

                    // -------------------------------------------------------
                    // B. Stage 1: Sleek Metallic "K" Frame & Outline
                    // -------------------------------------------------------
                    if (kProgress > 0f) {
                        val bodyFillAlpha = easeOutCubic((kProgress - 0.55f) / 0.45f)
                        if (bodyFillAlpha > 0f) {
                            // Subtle rear diagonal cradle braces
                            drawLine(
                                color = Color(0xFF2C3342).copy(alpha = 0.85f * bodyFillAlpha),
                                start = Offset(kLeftInner, kTopInner),
                                end = Offset(cx - 2f * s, cy),
                                strokeWidth = 7f * s,
                                cap = StrokeCap.Round
                            )
                            drawLine(
                                color = Color(0xFF2C3342).copy(alpha = 0.85f * bodyFillAlpha),
                                start = Offset(cx - 2f * s, cy),
                                end = Offset(kLeftInner, kBotInner),
                                strokeWidth = 7f * s,
                                cap = StrokeCap.Round
                            )

                            // Metallic beveled K body (outer - inner cavity)
                            kMetalPath.reset()
                            kMetalPath.fillType = PathFillType.EvenOdd
                            kMetalPath.moveTo(kLeftOuter, kTopOuter)
                            kMetalPath.lineTo(kRightTip, kTopOuter)
                            kMetalPath.lineTo(kRightWaistOuter, cy)
                            kMetalPath.lineTo(kRightTip, kBotOuter)
                            kMetalPath.lineTo(kLeftOuter, kBotOuter)
                            kMetalPath.close()

                            kMetalPath.moveTo(kLeftInner, kTopInner)
                            kMetalPath.lineTo(kLeftInner, kBotInner)
                            kMetalPath.lineTo(kRightInner, kBotInner)
                            kMetalPath.lineTo(kRightWaistInner, cy)
                            kMetalPath.lineTo(kRightInner, kTopInner)
                            kMetalPath.close()

                            drawPath(
                                path = kMetalPath,
                                brush = Brush.linearGradient(
                                    colors = listOf(
                                        Color(0xFF2C3340),
                                        Color(0xFF1B2029),
                                        Color(0xFF2A3240)
                                    ),
                                    start = Offset(kLeftOuter, kTopOuter),
                                    end = Offset(kRightTip, kBotOuter)
                                ),
                                alpha = bodyFillAlpha
                            )
                        }

                        // Outer K outline trace (0.0 -> 0.72)
                        val outerTraceP = clamp01(kProgress / 0.72f)
                        val kOuterPts = listOf(
                            Offset(kLeftOuter, kTopOuter),
                            Offset(kRightTip, kTopOuter),
                            Offset(kRightWaistOuter, cy),
                            Offset(kRightTip, kBotOuter),
                            Offset(kLeftOuter, kBotOuter),
                            Offset(kLeftOuter, kTopOuter)
                        )
                        val outerTip = tracePolylinePath(kOuterPts, outerTraceP, tracePath)
                        if (outerTip != null) {
                            drawPath(
                                path = tracePath,
                                brush = Brush.linearGradient(
                                    colors = listOf(
                                        Color(0xFF94A3B8),
                                        Color(0xFF64748B),
                                        Color(0xFF94A3B8)
                                    ),
                                    start = Offset(kLeftOuter, kTopOuter),
                                    end = Offset(kRightTip, kBotOuter)
                                ),
                                style = Stroke(
                                    width = 2.4f * s,
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )
                            if (outerTraceP < 0.995f) {
                                drawSpark(outerTip, Color(0xFFE2E8F0), 3.4f * s)
                            }
                        }

                        // Inner K aperture bevels & rear braces (0.35 -> 0.96)
                        val innerTraceP = clamp01((kProgress - 0.35f) / 0.61f)
                        if (innerTraceP > 0f) {
                            val spinePts = listOf(
                                Offset(kLeftInner, kTopInner),
                                Offset(kLeftInner, kBotInner)
                            )
                            if (tracePolylinePath(spinePts, clamp01(innerTraceP * 1.3f), tracePath) != null) {
                                drawPath(
                                    path = tracePath,
                                    color = Color(0xFF475569),
                                    style = Stroke(width = 1.6f * s, cap = StrokeCap.Round)
                                )
                            }

                            val rightVPts = listOf(
                                Offset(kLeftInner, kTopInner),
                                Offset(kRightInner, kTopInner),
                                Offset(kRightWaistInner, cy),
                                Offset(kRightInner, kBotInner),
                                Offset(kLeftInner, kBotInner)
                            )
                            if (tracePolylinePath(rightVPts, innerTraceP, tracePath) != null) {
                                drawPath(
                                    path = tracePath,
                                    color = Color(0xFF475569),
                                    style = Stroke(
                                        width = 1.6f * s,
                                        cap = StrokeCap.Round,
                                        join = StrokeJoin.Round
                                    )
                                )
                            }

                            val diagP = clamp01((innerTraceP - 0.25f) / 0.75f)
                            if (diagP > 0f) {
                                val topDiag = listOf(
                                    Offset(kLeftInner + 2f * s, kTopInner),
                                    Offset(cx - 4.5f * s, cy)
                                )
                                if (tracePolylinePath(topDiag, diagP, tracePath) != null) {
                                    drawPath(
                                        path = tracePath,
                                        color = Color(0xFF64748B).copy(alpha = 0.48f),
                                        style = Stroke(width = 1.2f * s, cap = StrokeCap.Round)
                                    )
                                }
                                val botDiag = listOf(
                                    Offset(kLeftInner + 2f * s, kBotInner),
                                    Offset(cx - 4.5f * s, cy)
                                )
                                if (tracePolylinePath(botDiag, diagP, tracePath) != null) {
                                    drawPath(
                                        path = tracePath,
                                        color = Color(0xFF64748B).copy(alpha = 0.48f),
                                        style = Stroke(width = 1.2f * s, cap = StrokeCap.Round)
                                    )
                                }
                            }
                        }

                        // Emerald vertical accent stripe on left K pillar (0.45 -> 0.98)
                        val greenTraceP = clamp01((kProgress - 0.45f) / 0.53f)
                        if (greenTraceP > 0f) {
                            val greenPts = listOf(
                                Offset(cx - 49.5f * s, kTopOuter + 5f * s),
                                Offset(cx - 49.5f * s, kBotOuter - 5f * s)
                            )
                            val greenTip = tracePolylinePath(greenPts, greenTraceP, tracePath)
                            if (greenTip != null) {
                                drawPath(
                                    path = tracePath,
                                    color = Color(0xFF34F5A8),
                                    style = Stroke(width = 2.0f * s, cap = StrokeCap.Round)
                                )
                                if (greenTraceP < 0.995f) {
                                    drawSpark(greenTip, Color(0xFF34F5A8), 2.8f * s)
                                }
                            }
                        }
                    }

                    // Hourglass Geometry Anchor Points (inside K cradle)
                    val hgCx = cx + 1.5f * s
                    val hgHalfW = 33f * s
                    val hgWaistHalf = 3.2f * s
                    val hgTopY = kTopInner + 0.5f * s
                    val hgBotY = kBotInner - 0.5f * s

                    // Prepare closed hourglass interior path for glass tint & sand clipping
                    hgInteriorPath.reset()
                    hgInteriorPath.moveTo(hgCx - hgHalfW + 1.5f * s, hgTopY)
                    hgInteriorPath.lineTo(hgCx + hgHalfW - 1.5f * s, hgTopY)
                    hgInteriorPath.cubicTo(
                        hgCx + hgHalfW - 1.5f * s, cy - 17f * s,
                        hgCx + hgWaistHalf - 0.8f * s, cy - 13f * s,
                        hgCx + hgWaistHalf - 0.8f * s, cy
                    )
                    hgInteriorPath.cubicTo(
                        hgCx + hgWaistHalf - 0.8f * s, cy + 13f * s,
                        hgCx + hgHalfW - 1.5f * s, cy + 17f * s,
                        hgCx + hgHalfW - 1.5f * s, hgBotY
                    )
                    hgInteriorPath.lineTo(hgCx - hgHalfW + 1.5f * s, hgBotY)
                    hgInteriorPath.cubicTo(
                        hgCx - hgHalfW + 1.5f * s, cy + 17f * s,
                        hgCx - hgWaistHalf + 0.8f * s, cy + 13f * s,
                        hgCx - hgWaistHalf + 0.8f * s, cy
                    )
                    hgInteriorPath.cubicTo(
                        hgCx - hgWaistHalf + 0.8f * s, cy - 13f * s,
                        hgCx - hgHalfW + 1.5f * s, cy - 17f * s,
                        hgCx - hgHalfW + 1.5f * s, hgTopY
                    )
                    hgInteriorPath.close()

                    // -------------------------------------------------------
                    // C. Stage 2: Symmetric Hourglass Outline (Starts at K = 60%)
                    // -------------------------------------------------------
                    if (hgProgress > 0f) {
                        if (hgProgress > 0.78f) {
                            val glassAlpha = easeOutCubic((hgProgress - 0.78f) / 0.22f)
                            clipPath(hgInteriorPath) {
                                drawRect(
                                    brush = Brush.radialGradient(
                                        colors = listOf(
                                            Color(0xFF8B5CF6).copy(alpha = 0.26f * glassAlpha),
                                            Color(0xFF5B21B6).copy(alpha = 0.14f * glassAlpha),
                                            Color(0xFF110C22).copy(alpha = 0.05f * glassAlpha)
                                        ),
                                        center = Offset(hgCx, cy),
                                        radius = 48f * s
                                    ),
                                    topLeft = Offset(hgCx - 45f * s, hgTopY),
                                    size = Size(90f * s, hgBotY - hgTopY)
                                )
                            }
                        }

                        val leftGlassPts = sampleCubicPoints(
                            Offset(hgCx - hgHalfW, hgTopY),
                            Offset(hgCx - hgHalfW, cy - 17f * s),
                            Offset(hgCx - hgWaistHalf, cy - 13f * s),
                            Offset(hgCx - hgWaistHalf, cy)
                        ) + sampleCubicPoints(
                            Offset(hgCx - hgWaistHalf, cy),
                            Offset(hgCx - hgWaistHalf, cy + 13f * s),
                            Offset(hgCx - hgHalfW, cy + 17f * s),
                            Offset(hgCx - hgHalfW, hgBotY)
                        ).drop(1)

                        val rightGlassPts = sampleCubicPoints(
                            Offset(hgCx + hgHalfW, hgTopY),
                            Offset(hgCx + hgHalfW, cy - 17f * s),
                            Offset(hgCx + hgWaistHalf, cy - 13f * s),
                            Offset(hgCx + hgWaistHalf, cy)
                        ) + sampleCubicPoints(
                            Offset(hgCx + hgWaistHalf, cy),
                            Offset(hgCx + hgWaistHalf, cy + 13f * s),
                            Offset(hgCx + hgHalfW, cy + 17f * s),
                            Offset(hgCx + hgHalfW, hgBotY)
                        ).drop(1)

                        val wallBrush = Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFFA78BFA),
                                Color(0xFFC4B5FD),
                                Color(0xFF8B5CF6)
                            ),
                            startY = hgTopY,
                            endY = hgBotY
                        )

                        val leftTip = tracePolylinePath(leftGlassPts, hgProgress, tracePath)
                        if (leftTip != null) {
                            drawPath(
                                path = tracePath,
                                brush = wallBrush,
                                style = Stroke(width = 2.0f * s, cap = StrokeCap.Round)
                            )
                        }

                        val rightTip = tracePolylinePath(rightGlassPts, hgProgress, tracePath)
                        if (rightTip != null) {
                            drawPath(
                                path = tracePath,
                                brush = wallBrush,
                                style = Stroke(width = 2.0f * s, cap = StrokeCap.Round)
                            )
                        }

                        if (hgProgress < 0.995f) {
                            drawSpark(leftTip, Color(0xFFDDD6FE), 2.8f * s)
                            drawSpark(rightTip, Color(0xFFDDD6FE), 2.8f * s)
                        }

                        // Glass shoulder specular highlights
                        if (hgProgress > 0.80f) {
                            val specAlpha = 0.32f * clamp01((hgProgress - 0.80f) / 0.20f)
                            tracePath.reset()
                            tracePath.moveTo(hgCx - 25f * s, hgTopY + 5f * s)
                            tracePath.quadraticTo(
                                hgCx - 21f * s,
                                cy - 18f * s,
                                hgCx - 7f * s,
                                cy - 7f * s
                            )
                            drawPath(
                                path = tracePath,
                                color = Color(0xFFF3E8FF).copy(alpha = specAlpha),
                                style = Stroke(width = 1.1f * s, cap = StrokeCap.Round)
                            )

                            tracePath.reset()
                            tracePath.moveTo(hgCx + 24f * s, hgBotY - 5f * s)
                            tracePath.quadraticTo(
                                hgCx + 20f * s,
                                cy + 18f * s,
                                hgCx + 7f * s,
                                cy + 7f * s
                            )
                            drawPath(
                                path = tracePath,
                                color = Color(0xFFF3E8FF).copy(alpha = specAlpha),
                                style = Stroke(width = 1.1f * s, cap = StrokeCap.Round)
                            )
                        }
                    }

                    // -------------------------------------------------------
                    // D. Stage 3: Luminous Purple Sand (Starts at HG = 100%)
                    // -------------------------------------------------------
                    if (hgComplete && sandAppear > 0f) {
                        clipPath(hgInteriorPath) {
                            val upperH = cy - hgTopY
                            val lowerH = hgBotY - cy
                            val drainFrac = clamp01(sandFlow * 0.88f)
                            val topSurfaceY = hgTopY + (6f * s) + drainFrac * (upperH - 13f * s)
                            val meniscusDip = (3.5f + 4.5f * sin(sandFlow * PI.toFloat())) * s

                            // 1. Draining upper sand bulb
                            if (topSurfaceY < cy - 2f * s) {
                                sandTopPath.reset()
                                sandTopPath.moveTo(hgCx - hgHalfW - 2f * s, topSurfaceY)
                                sandTopPath.quadraticTo(
                                    hgCx,
                                    topSurfaceY + meniscusDip,
                                    hgCx + hgHalfW + 2f * s,
                                    topSurfaceY
                                )
                                sandTopPath.lineTo(hgCx + hgHalfW + 2f * s, cy + 2f * s)
                                sandTopPath.lineTo(hgCx - hgHalfW - 2f * s, cy + 2f * s)
                                sandTopPath.close()

                                drawPath(
                                    path = sandTopPath,
                                    brush = Brush.verticalGradient(
                                        colors = listOf(
                                            Color(0xFFA855F7),
                                            Color(0xFF7E22CE),
                                            Color(0xFFC084FC)
                                        ),
                                        startY = topSurfaceY,
                                        endY = cy
                                    ),
                                    alpha = sandAppear
                                )

                                // Luminous upper meniscus edge
                                tracePath.reset()
                                tracePath.moveTo(hgCx - hgHalfW, topSurfaceY)
                                tracePath.quadraticTo(
                                    hgCx,
                                    topSurfaceY + meniscusDip,
                                    hgCx + hgHalfW,
                                    topSurfaceY
                                )
                                drawPath(
                                    path = tracePath,
                                    color = Color(0xFFE9D5FF).copy(alpha = 0.88f * sandAppear),
                                    style = Stroke(width = 1.6f * s, cap = StrokeCap.Round)
                                )
                            }

                            // 2. Rising bottom sand mound
                            val fillAmt = (sandFlow * 1.05f).coerceAtMost(1f) * (lowerH * 0.64f)
                            val moundCrestY = hgBotY - fillAmt

                            if (fillAmt > 0.5f) {
                                sandBotPath.reset()
                                sandBotPath.moveTo(hgCx - hgHalfW - 2f * s, hgBotY + 2f * s)
                                sandBotPath.lineTo(hgCx - hgHalfW - 2f * s, hgBotY - fillAmt * 0.28f)
                                sandBotPath.cubicTo(
                                    hgCx - 16f * s, hgBotY - fillAmt * 0.35f,
                                    hgCx - 12f * s, moundCrestY - 4f * s,
                                    hgCx, moundCrestY - 4f * s
                                )
                                sandBotPath.cubicTo(
                                    hgCx + 12f * s, moundCrestY - 4f * s,
                                    hgCx + 16f * s, hgBotY - fillAmt * 0.35f,
                                    hgCx + hgHalfW + 2f * s, hgBotY - fillAmt * 0.28f
                                )
                                sandBotPath.lineTo(hgCx + hgHalfW + 2f * s, hgBotY + 2f * s)
                                sandBotPath.close()

                                drawPath(
                                    path = sandBotPath,
                                    brush = Brush.verticalGradient(
                                        colors = listOf(
                                            Color(0xFFE9D5FF),
                                            Color(0xFFC084FC),
                                            Color(0xFF8B5CF6),
                                            Color(0xFF4C1D95)
                                        ),
                                        startY = moundCrestY - 8f * s,
                                        endY = hgBotY
                                    )
                                )

                                // Soft luminous crest halo
                                drawRect(
                                    brush = Brush.radialGradient(
                                        colors = listOf(
                                            Color(0xFFF3E8FF).copy(alpha = 0.72f),
                                            Color(0xFFC084FC).copy(alpha = 0.25f),
                                            Color.Transparent
                                        ),
                                        center = Offset(hgCx, moundCrestY - 1f * s),
                                        radius = 24f * s
                                    ),
                                    topLeft = Offset(hgCx - 28f * s, moundCrestY - 12f * s),
                                    size = Size(56f * s, 28f * s)
                                )
                            }

                            // 3. Falling sand stream + deterministic shimmering grains
                            val streamActive = elapsed >= SAND_FLOW_START_SEC && sandFlow < 0.96f
                            if (streamActive) {
                                val headT = clamp01((elapsed - SAND_FLOW_START_SEC) / 0.16f)
                                val streamEndY = cy + (moundCrestY - 2f * s - cy) * easeOutCubic(headT)
                                val taper = if (sandFlow > 0.86f) {
                                    clamp01((0.96f - sandFlow) / 0.10f)
                                } else {
                                    1f
                                }

                                if (taper > 0.02f) {
                                    drawLine(
                                        color = Color(0xFFE9D5FF).copy(alpha = 0.95f * taper),
                                        start = Offset(hgCx, cy - 1f * s),
                                        end = Offset(hgCx, streamEndY),
                                        strokeWidth = 2.0f * s * taper,
                                        cap = StrokeCap.Round
                                    )

                                    val flowElapsed = elapsed - SAND_FLOW_START_SEC
                                    for (g in grainSpecs) {
                                        val frac = (flowElapsed * g.speed + g.phase) % 1f
                                        val py = cy + (moundCrestY - 2f * s - cy) * frac
                                        if (py > streamEndY) continue
                                        val px = hgCx + g.driftX * sin(frac * PI.toFloat()) * s
                                        val gAlpha = (1f - frac * 0.25f) * taper
                                        drawCircle(
                                            color = g.color.copy(alpha = gAlpha),
                                            radius = g.radius * s,
                                            center = Offset(px, py)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // -------------------------------------------------------
                    // E. Final Settle Specular Sweep & Dual-Color Radiance Pulse
                    // -------------------------------------------------------
                    if (settleProgress > 0f) {
                        val pulseCurve = sin(settleProgress * PI.toFloat())
                        val pulseR = 132f * s + 22f * s * settleProgress

                        drawCircle(
                            color = Color(0xFFA855F7).copy(alpha = 0.32f * pulseCurve),
                            radius = pulseR,
                            center = Offset(cx, cy),
                            style = Stroke(width = 2.0f * s)
                        )
                        drawCircle(
                            color = Color(0xFF34F5A8).copy(alpha = 0.24f * pulseCurve),
                            radius = pulseR * 1.07f,
                            center = Offset(cx, cy),
                            style = Stroke(width = 1.4f * s)
                        )

                        bezelClipPath.reset()
                        bezelClipPath.addOval(
                            androidx.compose.ui.geometry.Rect(
                                left = cx - bezelR + 3f * s,
                                top = cy - bezelR + 3f * s,
                                right = cx + bezelR - 3f * s,
                                bottom = cy + bezelR - 3f * s
                            )
                        )
                        clipPath(bezelClipPath) {
                            val sweepX = cx - 180f * s + settleProgress * 360f * s
                            drawRect(
                                brush = Brush.linearGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        Color(0xFFE9D5FF).copy(alpha = 0.14f * pulseCurve),
                                        Color.Transparent
                                    ),
                                    start = Offset(sweepX - 35f * s, cy - 120f * s),
                                    end = Offset(sweepX + 35f * s, cy + 120f * s)
                                ),
                                topLeft = Offset(cx - bezelR, cy - bezelR),
                                size = Size(bezelR * 2f, bezelR * 2f)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.alpha(textAlpha.value)
            ) {
                Text(
                    text = "K A I R O",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                    letterSpacing = 9.sp
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = "MASTER YOUR TIMEFLOW",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF34F5A8),
                    letterSpacing = 2.8.sp
                )
            }

            Spacer(modifier = Modifier.height(30.dp))

            Box(
                modifier = Modifier
                    .width(156.dp)
                    .height(2.5.dp)
                    .clip(RoundedCornerShape(100.dp))
                    .background(Color(0xFF1C1C22))
                    .alpha(textAlpha.value)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(masterProgress.value)
                        .height(2.5.dp)
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    Color(0xFF34F5A8),
                                    Color(0xFFA855F7),
                                    Color(0xFFDDD6FE)
                                )
                            )
                        )
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "TAP ANYWHERE TO SKIP",
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                color = Color(0xFFA1A1AA),
                letterSpacing = 2.5.sp,
                modifier = Modifier.alpha(textAlpha.value * 0.42f)
            )
        }
    }
}
