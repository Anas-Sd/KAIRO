package com.kairo.app.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin

private data class ComposeSandParticle(
    var x: Float,
    var y: Float,
    var vy: Float,
    var alpha: Float,
    val size: Float,
    val color: Color
)

@Composable
fun KairoSplashScreen(
    onAnimationFinished: () -> Unit
) {
    // Stage Animators
    val dialProgress = remember { Animatable(0f) }
    val dialRotation = remember { Animatable(0f) }
    val frameProgress = remember { Animatable(0f) }
    val sandProgress = remember { Animatable(0f) }
    val pulseBurst = remember { Animatable(0f) }
    val textAlpha = remember { Animatable(0f) }
    val overallAlpha = remember { Animatable(1f) }

    // Ambient background glow pulse
    val infiniteTransition = rememberInfiniteTransition(label = "SplashAmbient")
    val ambientGlow by infiniteTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.70f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "AmbientGlowAlpha"
    )

    // Sand particles
    val particles = remember { mutableStateListOf<ComposeSandParticle>() }

    LaunchedEffect(Unit) {
        // 1. Clock dial spins and assembles its tick marks
        launch {
            dialRotation.animateTo(360f, animationSpec = tween(1500, easing = FastOutSlowInEasing))
        }
        launch {
            dialProgress.animateTo(1f, animationSpec = tween(1300, easing = LinearEasing))
        }

        // 2. Geometric K lines draw into existence
        delay(400)
        launch {
            frameProgress.animateTo(1f, animationSpec = tween(1400, easing = FastOutSlowInEasing))
        }

        // 3. Falling sand stream begins pouring through hourglass neck
        delay(400)
        launch {
            sandProgress.animateTo(1f, animationSpec = tween(2200, easing = LinearEasing))
        }

        // 4. Typography appears
        delay(800)
        launch {
            textAlpha.animateTo(1f, animationSpec = tween(700, easing = FastOutSlowInEasing))
        }

        // 5. Completion pulse burst
        delay(600)
        launch {
            pulseBurst.animateTo(1f, animationSpec = tween(800, easing = FastOutSlowInEasing))
        }

        // 6. Complete and fade out
        delay(600)
        overallAlpha.animateTo(0f, animationSpec = tween(450, easing = FastOutSlowInEasing))
        onAnimationFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .alpha(overallAlpha.value)
            .background(Color(0xFF09090B))
            .clickable { onAnimationFinished() }, // tap to skip
        contentAlignment = Alignment.Center
    ) {
        // Ambient background neon glow
        Box(
            modifier = Modifier
                .size(340.dp)
                .scale(1.1f)
                .alpha(ambientGlow)
                .blur(90.dp)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF5A45FF).copy(alpha = 0.50f),
                            Color(0xFF00FF9D).copy(alpha = 0.20f),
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
            // Main Kinetic Canvas: forming clock dial, drawing K lines, falling sand
            Canvas(
                modifier = Modifier.size(320.dp)
            ) {
                val cx = size.width / 2f
                val cy = size.height / 2f

                // -------------------------------------------------------------
                // 1. Clock Dial Ticks Assembly & Spin
                // -------------------------------------------------------------
                val totalTicks = 48
                val visibleTicks = (dialProgress.value * totalTicks).toInt()
                val outerR = 135f * density
                val innerR = 122f * density
                val cardinalInnerR = 114f * density

                rotate(degrees = dialRotation.value * (1f - dialProgress.value * 0.75f), pivot = Offset(cx, cy)) {
                    for (i in 0 until visibleTicks) {
                        val angleRad = (i * 2.0 * Math.PI / totalTicks).toFloat()
                        val isCardinal = i % 12 == 0
                        val isMinor = i % 6 == 0

                        val curInner = if (isCardinal) cardinalInnerR else if (isMinor) innerR - 4f * density else innerR
                        val x1 = cx + cos(angleRad) * curInner
                        val y1 = cy + sin(angleRad) * curInner
                        val x2 = cx + cos(angleRad) * outerR
                        val y2 = cy + sin(angleRad) * outerR

                        val tickColor = if (isCardinal) Color(0xFF00FF9D) else if (isMinor) Color(0xFF10B981) else Color(0xFF10B981).copy(alpha = 0.40f)
                        val strokeWidth = if (isCardinal) 3.5f * density else if (isMinor) 2.2f * density else 1.2f * density

                        drawLine(
                            color = tickColor,
                            start = Offset(x1, y1),
                            end = Offset(x2, y2),
                            strokeWidth = strokeWidth
                        )

                        // Cardinal dots at 12, 3, 6, 9
                        if (isCardinal) {
                            val dotR = outerR + 6f * density
                            val dotX = cx + cos(angleRad) * dotR
                            val dotY = cy + sin(angleRad) * dotR
                            drawCircle(
                                color = Color(0xFF00FF9D),
                                radius = 2.8f * density,
                                center = Offset(dotX, dotY)
                            )
                        }
                    }
                }

                // -------------------------------------------------------------
                // 2. Geometric "K" / Hourglass Lines Drawing
                // -------------------------------------------------------------
                val fp = frameProgress.value
                if (fp > 0f) {
                    val kLeft = cx - 64f * density
                    val kRight = cx + 64f * density
                    val kTop = cy - 74f * density
                    val kBottom = cy + 74f * density
                    val kMidY = cy
                    val kMidX = cx - 10f * density

                    // Left vertical neon spine (K)
                    val leftProgress = (fp * 1.5f).coerceAtMost(1f)
                    drawLine(
                        color = Color(0xFF00FF9D),
                        start = Offset(kLeft, kTop),
                        end = Offset(kLeft, kTop + (kBottom - kTop) * leftProgress),
                        strokeWidth = 3.5f * density
                    )

                    // Top and Bottom Horizontal Rails
                    if (fp > 0.25f) {
                        val railProgress = ((fp - 0.25f) * 1.6f).coerceAtMost(1f)
                        val railColor = Color(0xFF6B7280)
                        drawLine(
                            color = railColor,
                            start = Offset(kLeft, kTop),
                            end = Offset(kLeft + (kRight - kLeft) * railProgress, kTop),
                            strokeWidth = 2.5f * density
                        )
                        drawLine(
                            color = railColor,
                            start = Offset(kLeft, kBottom),
                            end = Offset(kLeft + (kRight - kLeft) * railProgress, kBottom),
                            strokeWidth = 2.5f * density
                        )
                    }

                    // Diagonal arms forming the K right wing
                    if (fp > 0.4f) {
                        val diagProg = ((fp - 0.4f) * 1.8f).coerceAtMost(1f)
                        val armColor = Color(0xFFC5C0FF)

                        // Upper diagonal: top-right to waist
                        drawLine(
                            color = armColor,
                            start = Offset(kRight, kTop),
                            end = Offset(kRight + (kMidX - kRight) * diagProg, kTop + (kMidY - kTop) * diagProg),
                            strokeWidth = 3f * density
                        )

                        // Lower diagonal: waist to bottom-right
                        drawLine(
                            color = armColor,
                            start = Offset(kMidX, kMidY),
                            end = Offset(kMidX + (kRight - kMidX) * diagProg, kMidY + (kBottom - kMidY) * diagProg),
                            strokeWidth = 3f * density
                        )

                        // Inner glass X-facets
                        val glassColor = Color(0xFFA855F7).copy(alpha = 0.45f)
                        val pathX = Path().apply {
                            moveTo(kLeft + 8f * density, kTop + 6f * density)
                            lineTo(kLeft + 8f * density + (kMidX - (kLeft + 8f * density)) * diagProg, kMidY)
                            lineTo(kLeft + 8f * density, kBottom - 6f * density)
                        }
                        drawPath(path = pathX, color = glassColor, style = Stroke(width = 1.6f * density))
                    }
                }

                // -------------------------------------------------------------
                // 3. Falling Neon Sand Flow
                // -------------------------------------------------------------
                val sp = sandProgress.value
                if (sp > 0f) {
                    val glassTopY = cy - 62f * density
                    val glassWaistY = cy
                    val glassBottomY = cy + 62f * density

                    // Top chamber sand (draining)
                    val topFill = (34f * (1f - sp * 0.85f)).coerceAtLeast(4f) * density
                    val topSandPath = Path().apply {
                        moveTo(cx - 36f * density, glassTopY + (34f * density - topFill))
                        quadraticBezierTo(cx, glassTopY + 18f * density, cx + 36f * density, glassTopY + (34f * density - topFill))
                        lineTo(cx + 5f * density, glassWaistY - 4f * density)
                        lineTo(cx - 5f * density, glassWaistY - 4f * density)
                        close()
                    }
                    drawPath(path = topSandPath, color = Color(0xFFA855F7).copy(alpha = 0.80f))

                    // Flowing stream through waist
                    if (sp < 0.96f) {
                        drawLine(
                            color = Color(0xFFE0E7FF),
                            start = Offset(cx, glassWaistY - 6f * density),
                            end = Offset(cx, glassBottomY - 10f * density),
                            strokeWidth = 2.5f * density
                        )
                    }

                    // Bottom chamber sand mound (rising)
                    val bottomFill = (34f * sp).coerceAtMost(32f) * density
                    val bottomSandPath = Path().apply {
                        moveTo(cx - 40f * density, glassBottomY)
                        lineTo(cx + 40f * density, glassBottomY)
                        quadraticBezierTo(cx, glassBottomY - bottomFill - 6f * density, cx - 40f * density, glassBottomY)
                        close()
                    }
                    drawPath(path = bottomSandPath, color = Color(0xFFC084FC).copy(alpha = 0.88f))
                }

                // -------------------------------------------------------------
                // 4. Completion Pulse Burst
                // -------------------------------------------------------------
                val pb = pulseBurst.value
                if (pb > 0f) {
                    val burstR = (80f + pb * 100f) * density
                    val burstAlpha = ((1f - pb) * 0.60f).coerceAtLeast(0f)

                    drawCircle(
                        color = Color(0xFF00FF9D).copy(alpha = burstAlpha),
                        radius = burstR,
                        center = Offset(cx, cy),
                        style = Stroke(width = 2.5f * density)
                    )

                    drawCircle(
                        color = Color(0xFFA855F7).copy(alpha = burstAlpha * 0.8f),
                        radius = burstR * 0.82f,
                        center = Offset(cx, cy),
                        style = Stroke(width = 1.5f * density)
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Typography appearing as the logo assembles
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.alpha(textAlpha.value)
            ) {
                Text(
                    text = "K A I R O",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    letterSpacing = 8.sp
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = "MASTER YOUR TIMEFLOW",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF00FF9D),
                    letterSpacing = 2.5.sp
                )
            }

            Spacer(modifier = Modifier.height(36.dp))

            // Smooth linear progress bar
            Box(
                modifier = Modifier
                    .width(140.dp)
                    .height(2.5.dp)
                    .clip(RoundedCornerShape(100.dp))
                    .background(Color(0xFF1C1C20))
                    .alpha(textAlpha.value)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(sandProgress.value)
                        .height(2.5.dp)
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    Color(0xFF00FF9D),
                                    Color(0xFF5A45FF),
                                    Color(0xFFC5C0FF)
                                )
                            )
                        )
                )
            }
        }
    }
}
