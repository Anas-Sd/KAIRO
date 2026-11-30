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
import androidx.compose.foundation.Image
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kairo.app.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun KairoSplashScreen(
    onAnimationFinished: () -> Unit
) {
    // Stage Animators
    val dialProgress = remember { Animatable(0f) }
    val dialRotation = remember { Animatable(0f) }
    val frameProgress = remember { Animatable(0f) }
    val sandProgress = remember { Animatable(0f) }
    val logoCrossfade = remember { Animatable(0f) }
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

    LaunchedEffect(Unit) {
        // 1. Clock dial spins and assembles its tick marks
        launch {
            dialRotation.animateTo(360f, animationSpec = tween(1500, easing = FastOutSlowInEasing))
        }
        launch {
            dialProgress.animateTo(1f, animationSpec = tween(1300, easing = LinearEasing))
        }

        // 2. Geometric K lines draw into existence
        delay(350)
        launch {
            frameProgress.animateTo(1f, animationSpec = tween(1350, easing = FastOutSlowInEasing))
        }

        // 3. Falling sand stream begins pouring through hourglass neck
        delay(350)
        launch {
            sandProgress.animateTo(1f, animationSpec = tween(2000, easing = LinearEasing))
        }

        // 4. Typography appears
        delay(650)
        launch {
            textAlpha.animateTo(1f, animationSpec = tween(700, easing = FastOutSlowInEasing))
        }

        // 5. High-res logo smoothly crossfades in
        delay(800)
        launch {
            logoCrossfade.animateTo(1f, animationSpec = tween(800, easing = FastOutSlowInEasing))
        }

        // 6. Complete and fade out
        delay(650)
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
                            Color(0xFFA855F7).copy(alpha = 0.45f),
                            Color(0xFF5A45FF).copy(alpha = 0.35f),
                            Color(0xFF00FF9D).copy(alpha = 0.15f),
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
            // Main Kinetic Canvas & Logo Stack
            Box(
                modifier = Modifier.size(320.dp),
                contentAlignment = Alignment.Center
            ) {
                // Kinetic procedural animation (spinning dial, drawing K frame, falling purple sand)
                Canvas(
                    modifier = Modifier.fillMaxSize()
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

                    rotate(degrees = dialRotation.value * (1f - dialProgress.value * 0.78f), pivot = Offset(cx, cy)) {
                        for (i in 0 until visibleTicks) {
                            val angleRad = (i * 2.0 * Math.PI / totalTicks).toFloat()
                            val isCardinal = i % 12 == 0
                            val isMinor = i % 6 == 0

                            val curInner = if (isCardinal) cardinalInnerR else if (isMinor) innerR - 4f * density else innerR
                            val x1 = cx + cos(angleRad) * curInner
                            val y1 = cy + sin(angleRad) * curInner
                            val x2 = cx + cos(angleRad) * outerR
                            val y2 = cy + sin(angleRad) * outerR

                            val tickColor = if (isCardinal) Color(0xFF00FF9D) else if (isMinor) Color(0xFF10B981) else Color(0xFF10B981).copy(alpha = 0.42f)
                            val strokeWidth = if (isCardinal) 3.2f * density else if (isMinor) 2.2f * density else 1.2f * density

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
                                    radius = 2.5f * density,
                                    center = Offset(dotX, dotY)
                                )
                            }
                        }
                    }

                    // -------------------------------------------------------------
                    // 2. Geometric "K" / Hourglass Proper Lines Drawing
                    // -------------------------------------------------------------
                    val fp = frameProgress.value
                    if (fp > 0f) {
                        val kLeft = cx - 62f * density
                        val kRight = cx + 62f * density
                        val kTop = cy - 70f * density
                        val kBottom = cy + 70f * density
                        val waistX = cx - 2f * density
                        val waistY = cy

                        // Left vertical spine: metallic frame + neon green stripe
                        val leftProgress = (fp * 1.4f).coerceAtMost(1f)
                        drawLine(
                            color = Color(0xFF383742),
                            start = Offset(kLeft, kTop),
                            end = Offset(kLeft, kTop + (kBottom - kTop) * leftProgress),
                            strokeWidth = 6f * density
                        )
                        drawLine(
                            color = Color(0xFF00FF9D),
                            start = Offset(kLeft - 2f * density, kTop),
                            end = Offset(kLeft - 2f * density, kTop + (kBottom - kTop) * leftProgress),
                            strokeWidth = 2.5f * density
                        )

                        // Top and Bottom Horizontal Rails
                        if (fp > 0.2f) {
                            val railProgress = ((fp - 0.2f) * 1.7f).coerceAtMost(1f)
                            val railColor = Color(0xFF474556)
                            drawLine(
                                color = railColor,
                                start = Offset(kLeft, kTop),
                                end = Offset(kLeft + (kRight - kLeft) * railProgress, kTop),
                                strokeWidth = 5f * density
                            )
                            drawLine(
                                color = railColor,
                                start = Offset(kLeft, kBottom),
                                end = Offset(kLeft + (kRight - kLeft) * railProgress, kBottom),
                                strokeWidth = 5f * density
                            )
                        }

                        // Diagonal K Arms: meeting cleanly at waist
                        if (fp > 0.35f) {
                            val armProg = ((fp - 0.35f) * 1.8f).coerceAtMost(1f)
                            val armColor = Color(0xFF524F64)

                            // Upper K Arm: waist to top-right
                            drawLine(
                                color = armColor,
                                start = Offset(waistX, waistY),
                                end = Offset(waistX + (kRight - waistX) * armProg, waistY + (kTop - waistY) * armProg),
                                strokeWidth = 5f * density
                            )

                            // Lower K Arm: waist to bottom-right
                            drawLine(
                                color = armColor,
                                start = Offset(waistX, waistY),
                                end = Offset(waistX + (kRight - waistX) * armProg, waistY + (kBottom - waistY) * armProg),
                                strokeWidth = 5f * density
                            )

                            // Curved glass wall contours
                            val glassColor = Color(0xFFC084FC).copy(alpha = 0.40f)
                            val pathTopGlass = Path().apply {
                                moveTo(kLeft + 6f * density, kTop + 4f * density)
                                quadraticTo(cx - 28f * density, cy - 35f * density, waistX, waistY)
                            }
                            val pathBottomGlass = Path().apply {
                                moveTo(kLeft + 6f * density, kBottom - 4f * density)
                                quadraticTo(cx - 28f * density, cy + 35f * density, waistX, waistY)
                            }
                            drawPath(path = pathTopGlass, color = glassColor, style = Stroke(width = 1.8f * density))
                            drawPath(path = pathBottomGlass, color = glassColor, style = Stroke(width = 1.8f * density))
                        }
                    }

                    // -------------------------------------------------------------
                    // 3. Flowing Pure Purple Sand Simulation
                    // -------------------------------------------------------------
                    val sp = sandProgress.value
                    if (sp > 0f) {
                        val glassTopY = cy - 62f * density
                        val glassWaistY = cy
                        val glassBottomY = cy + 62f * density

                        // Top chamber purple sand (draining)
                        val topFill = (32f * (1f - sp * 0.88f)).coerceAtLeast(3f) * density
                        val topSandPath = Path().apply {
                            moveTo(cx - 34f * density, glassTopY + (32f * density - topFill))
                            quadraticTo(cx, glassTopY + (32f * density - topFill) + 8f * density, cx + 34f * density, glassTopY + (32f * density - topFill))
                            quadraticTo(cx + 18f * density, cy - 20f * density, cx + 5f * density, glassWaistY - 3f * density)
                            lineTo(cx - 5f * density, glassWaistY - 3f * density)
                            quadraticTo(cx - 18f * density, cy - 20f * density, cx - 34f * density, glassTopY + (32f * density - topFill))
                            close()
                        }
                        drawPath(
                            path = topSandPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(Color(0xFF7E22CE), Color(0xFF9333EA), Color(0xFFA855F7)),
                                startY = glassTopY,
                                endY = glassWaistY
                            )
                        )

                        // Flowing laser-thin stream through waist (pure violet/lavender)
                        if (sp < 0.98f) {
                            drawLine(
                                color = Color(0xFFE9D5FF),
                                start = Offset(cx, glassWaistY - 4f * density),
                                end = Offset(cx, glassBottomY - 8f * density),
                                strokeWidth = 2.2f * density
                            )
                        }

                        // Bottom chamber purple sand mound (rising)
                        val bottomFill = (32f * sp).coerceAtMost(30f) * density
                        val bottomSandPath = Path().apply {
                            moveTo(cx - 40f * density, glassBottomY)
                            quadraticTo(cx, glassBottomY - bottomFill - 6f * density, cx + 40f * density, glassBottomY)
                            close()
                        }
                        drawPath(
                            path = bottomSandPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(Color(0xFFC084FC), Color(0xFFA855F7), Color(0xFF6B21A8)),
                                startY = glassBottomY - bottomFill,
                                endY = glassBottomY
                            )
                        )
                    }
                }

                // Smooth final crossfade to high-res official logo
                if (logoCrossfade.value > 0f) {
                    Image(
                        painter = painterResource(id = R.drawable.kairo_logo),
                        contentDescription = "KAIRO Logo",
                        modifier = Modifier
                            .size(240.dp)
                            .alpha(logoCrossfade.value)
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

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
                                    Color(0xFFA855F7),
                                    Color(0xFFC5C0FF)
                                )
                            )
                        )
                )
            }
        }
    }
}
