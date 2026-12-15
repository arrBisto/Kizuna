package com.kizuna.agent.ui.splash

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardDoubleArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.kizuna.agent.ui.theme.KizunaDisplayFont
import com.kizuna.agent.ui.theme.KizunaMonoFont
import com.kizuna.agent.ui.theme.NeonEmerald
import com.kizuna.agent.ui.theme.OledPureBlack
import com.kizuna.agent.ui.theme.OledTextPrimary
import com.kizuna.agent.ui.theme.OledTextSecondary
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private data class EmeraldEmber(
    val xFrac: Float,
    val speed: Float,
    val radius: Float,
    val phase: Float,
    val driftAmp: Float
)

private data class FogPuff(
    val baseX: Float,
    val baseYFrac: Float,
    val rxFrac: Float,
    val ryFrac: Float,
    val driftSpeed: Float,
    val phase: Float,
    val isEmerald: Boolean,
    val alpha: Float
)

@Composable
fun SplashScreen(
    onEnter: () -> Unit
) {
    // Staggered entrance reveals
    val titleAlpha = remember { Animatable(0f) }
    val titleSlide = remember { Animatable(-24f) }
    val bgAlpha = remember { Animatable(0f) }
    val ctaAlpha = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        bgAlpha.animateTo(1f, tween(850, easing = FastOutSlowInEasing))
    }
    LaunchedEffect(Unit) {
        titleAlpha.animateTo(1f, tween(700, delayMillis = 120, easing = FastOutSlowInEasing))
        titleSlide.animateTo(0f, spring(dampingRatio = 0.78f, stiffness = 200f))
    }
    LaunchedEffect(Unit) {
        ctaAlpha.animateTo(1f, tween(700, delayMillis = 520, easing = FastOutSlowInEasing))
    }

    val infinite = rememberInfiniteTransition(label = "kizuna_splash_fx")
    val ringSpin by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(26000, easing = LinearEasing), RepeatMode.Restart),
        label = "rune_spin"
    )
    val fogTime by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 6.283185f,
        animationSpec = infiniteRepeatable(tween(14000, easing = LinearEasing), RepeatMode.Restart),
        label = "fog_drift"
    )
    val emberTime by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(7500, easing = LinearEasing), RepeatMode.Restart),
        label = "ember_rise"
    )
    val pulse by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "emerald_pulse"
    )
    val ctaPulse by infinite.animateFloat(
        initialValue = 0.68f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1150, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "cta_pulse"
    )
    val traceTravel by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2800, easing = LinearEasing), RepeatMode.Restart),
        label = "circuit_pulse"
    )

    val embers = remember {
        List(32) { i ->
            EmeraldEmber(
                xFrac = ((i * 31 + 7) % 100) / 100f,
                speed = 0.65f + ((i * 13) % 9) * 0.1f,
                radius = 1.8f + (i % 4) * 1.4f,
                phase = (i * 0.19f) % 1f,
                driftAmp = 14f + (i % 5) * 6f
            )
        }
    }

    val fogPuffs = remember {
        listOf(
            FogPuff(0.12f, 0.90f, 0.52f, 0.18f, 1.0f, 0.0f, true, 0.28f),
            FogPuff(0.55f, 0.94f, 0.62f, 0.20f, -1.0f, 1.4f, true, 0.24f),
            FogPuff(0.88f, 0.89f, 0.54f, 0.19f, 1.0f, 2.7f, true, 0.22f),
            FogPuff(0.32f, 0.97f, 0.58f, 0.17f, -1.0f, 3.8f, false, 0.82f),
            FogPuff(0.72f, 0.96f, 0.56f, 0.18f, 1.0f, 5.1f, false, 0.80f),
            FogPuff(0.05f, 0.83f, 0.44f, 0.14f, 1.0f, 2.1f, true, 0.18f),
            FogPuff(0.92f, 0.82f, 0.45f, 0.15f, -1.0f, 4.3f, true, 0.18f),
            FogPuff(0.46f, 0.86f, 0.50f, 0.15f, 1.0f, 0.9f, true, 0.20f)
        )
    }

    val interaction = remember { MutableInteractionSource() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(OledPureBlack)
            .clickable(interactionSource = interaction, indication = null, onClick = onEnter)
            .testTag("splash_root")
    ) {
        // 1. Clean Emerald Rune + Circuit Artwork (Lilith-OS completely cropped & faded into #000000)
        Image(
            painter = painterResource(id = R.drawable.img_kizuna_splash_bg),
            contentDescription = "KIZUNA emerald rune splash artwork",
            contentScale = ContentScale.Crop,
            alignment = Alignment.TopCenter,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = bgAlpha.value
                    val s = 1.02f + pulse * 0.025f
                    scaleX = s
                    scaleY = s
                    translationY = -pulse * 6f
                }
        )

        // 2. Animated green background layer: pulsing emerald aura, rotating rune arcs, circuit sparks & embers
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val cx = w * 0.50f
            val cy = h * 0.34f

            // Pulsing emerald backlight breathing wave
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        NeonEmerald.copy(alpha = 0.16f + 0.12f * pulse),
                        Color(0xFF00A859).copy(alpha = 0.08f * pulse),
                        Color.Transparent
                    ),
                    center = Offset(cx, cy),
                    radius = w * (0.72f + 0.08f * pulse)
                ),
                radius = w * (0.72f + 0.08f * pulse),
                center = Offset(cx, cy),
                blendMode = BlendMode.Screen
            )

            // Rotating glowing dashed rune ring echoing the background magic circle
            val ringR = w * 0.46f
            rotate(degrees = ringSpin, pivot = Offset(cx, cy)) {
                drawCircle(
                    color = NeonEmerald.copy(alpha = 0.28f + 0.14f * pulse),
                    radius = ringR,
                    center = Offset(cx, cy),
                    style = Stroke(
                        width = 2.2f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(22f, 18f, 6f, 14f))
                    ),
                    blendMode = BlendMode.Screen
                )
            }
            rotate(degrees = -ringSpin * 1.35f, pivot = Offset(cx, cy)) {
                drawCircle(
                    color = Color(0xFF39FF9E).copy(alpha = 0.20f + 0.10f * pulse),
                    radius = ringR * 0.86f,
                    center = Offset(cx, cy),
                    style = Stroke(
                        width = 1.4f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 30f))
                    ),
                    blendMode = BlendMode.Screen
                )
            }

            // Animated neon circuit-board pulse streaks along the right edge
            val traceXs = listOf(w * 0.84f, w * 0.89f, w * 0.94f)
            traceXs.forEachIndexed { idx, tx ->
                val headY = h * (0.85f - ((traceTravel + idx * 0.31f) % 1f) * 0.78f)
                drawLine(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color.Transparent, NeonEmerald.copy(alpha = 0.65f), Color.Transparent),
                        startY = headY + 90f,
                        endY = headY - 90f
                    ),
                    start = Offset(tx, headY + 90f),
                    end = Offset(tx, headY - 90f),
                    strokeWidth = 3f,
                    blendMode = BlendMode.Screen
                )
                drawCircle(
                    color = Color(0xFFB8FFE0).copy(alpha = 0.85f),
                    radius = 4f,
                    center = Offset(tx, headY - 12f),
                    blendMode = BlendMode.Screen
                )
            }

            // Rising glowing emerald firefly embers & bokeh sparks
            embers.forEach { em ->
                val p = (emberTime * em.speed + em.phase) % 1f
                val py = h * (1.02f - p * 1.06f)
                val px = w * em.xFrac + sin(p * 6.283f + em.phase * 10f) * em.driftAmp
                val a = sin(p * PI.toFloat()).coerceIn(0f, 1f) * 0.85f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFD6FFEC).copy(alpha = a),
                            NeonEmerald.copy(alpha = a * 0.65f),
                            Color.Transparent
                        ),
                        center = Offset(px, py),
                        radius = em.radius * 3.2f
                    ),
                    radius = em.radius * 3.2f,
                    center = Offset(px, py),
                    blendMode = BlendMode.Screen
                )
            }

            // Top dark subtle vignette so "KIZUNA" title pops razor sharp
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        OledPureBlack.copy(alpha = 0.72f),
                        OledPureBlack.copy(alpha = 0.18f),
                        Color.Transparent
                    ),
                    startY = 0f,
                    endY = h * 0.22f
                ),
                topLeft = Offset.Zero,
                size = Size(w, h * 0.22f)
            )
        }

        // 3. Billowing Animated Volumetric Smoke / Fog Effect across the bottom
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Grounded dark OLED fog bed
            drawRect(
                brush = Brush.verticalGradient(
                    0.0f to Color.Transparent,
                    0.55f to OledPureBlack.copy(alpha = 0.76f),
                    1.0f to OledPureBlack.copy(alpha = 0.96f)
                ),
                topLeft = Offset(0f, h * 0.68f),
                size = Size(w, h * 0.32f)
            )

            // Rolling overlapping smoke plumes (emerald mist + deep shadow swirls)
            fogPuffs.forEach { puff ->
                val dx = sin(fogTime * puff.driftSpeed + puff.phase) * w * 0.10f
                val dy = cos(fogTime * 0.85f + puff.phase) * h * 0.022f
                val center = Offset(w * puff.baseX + dx, h * puff.baseYFrac + dy)
                val rx = w * puff.rxFrac
                val ry = h * puff.ryFrac
                val coreColor = if (puff.isEmerald) {
                    Color(0xFF00D97E).copy(alpha = puff.alpha * (0.85f + 0.3f * pulse))
                } else {
                    Color(0xFF030D09).copy(alpha = puff.alpha)
                }
                val midColor = if (puff.isEmerald) {
                    Color(0xFF004D2E).copy(alpha = puff.alpha * 0.45f)
                } else {
                    OledPureBlack.copy(alpha = puff.alpha * 0.55f)
                }

                // Draw horizontally stretched soft radial fog cloud
                drawOval(
                    brush = Brush.radialGradient(
                        colors = listOf(coreColor, midColor, Color.Transparent),
                        center = center,
                        radius = rx
                    ),
                    topLeft = Offset(center.x - rx, center.y - ry),
                    size = Size(rx * 2f, ry * 2f),
                    blendMode = if (puff.isEmerald) BlendMode.Screen else BlendMode.SrcOver
                )
            }

            // Extra rising green mist tongues curling up near left & right corners
            for (side in 0..1) {
                val baseX = if (side == 0) w * 0.12f else w * 0.88f
                val sway = sin(fogTime + side * 2.5f) * w * 0.06f
                val cy = h * (0.76f + 0.03f * cos(fogTime * 1.2f + side))
                val r = w * 0.34f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            NeonEmerald.copy(alpha = 0.16f + 0.06f * pulse),
                            Color.Transparent
                        ),
                        center = Offset(baseX + sway, cy),
                        radius = r
                    ),
                    radius = r,
                    center = Offset(baseX + sway, cy),
                    blendMode = BlendMode.Screen
                )
            }
        }

        // 4. TOP MIDDLE — Glowing "KIZUNA" title
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 20.dp, start = 20.dp, end = 20.dp)
                .graphicsLayer {
                    alpha = titleAlpha.value
                    translationY = titleSlide.value
                },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "KIZUNA",
                style = MaterialTheme.typography.displaySmall.copy(
                    fontFamily = KizunaDisplayFont,
                    fontSize = 44.sp,
                    letterSpacing = 12.sp,
                    fontWeight = FontWeight.Bold,
                    shadow = Shadow(
                        color = NeonEmerald.copy(alpha = 0.92f),
                        offset = Offset.Zero,
                        blurRadius = 32f
                    )
                ),
                color = OledTextPrimary,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(38.dp)
                        .height(1.5.dp)
                        .background(Brush.horizontalGradient(listOf(Color.Transparent, NeonEmerald)))
                )
                Text(
                    text = "NEURAL COMPANION",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = KizunaMonoFont,
                        letterSpacing = 3.sp
                    ),
                    color = NeonEmerald
                )
                Box(
                    modifier = Modifier
                        .width(38.dp)
                        .height(1.5.dp)
                        .background(Brush.horizontalGradient(listOf(NeonEmerald, Color.Transparent)))
                )
            }
        }

        // 5. BOTTOM — Frosted Emerald "TAP TO ENTER" floating inside the animated fog
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 32.dp, start = 28.dp, end = 28.dp)
                .alpha(ctaAlpha.value),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .clip(RoundedCornerShape(50))
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                NeonEmerald.copy(alpha = 0.24f * ctaPulse),
                                Color(0xFF0A1F16).copy(alpha = 0.65f),
                                NeonEmerald.copy(alpha = 0.24f * ctaPulse)
                            )
                        )
                    )
                    .border(
                        width = 1.5.dp,
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                NeonEmerald.copy(alpha = ctaPulse),
                                Color(0xFFD6FFEC).copy(alpha = 0.65f),
                                NeonEmerald.copy(alpha = ctaPulse)
                            )
                        ),
                        shape = RoundedCornerShape(50)
                    )
                    .clickable(onClick = onEnter)
                    .testTag("splash_enter_button"),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "TAP TO ENTER",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = KizunaDisplayFont,
                            letterSpacing = 4.sp,
                            fontWeight = FontWeight.Bold,
                            shadow = Shadow(
                                color = NeonEmerald.copy(alpha = 0.85f),
                                offset = Offset.Zero,
                                blurRadius = 16f
                            )
                        ),
                        color = OledTextPrimary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.Rounded.KeyboardDoubleArrowRight,
                        contentDescription = "Enter KIZUNA",
                        tint = NeonEmerald,
                        modifier = Modifier
                            .size(22.dp)
                            .graphicsLayer {
                                translationX = (ctaPulse - 0.68f) * 14f
                            }
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Tap anywhere to enter workspace",
                style = MaterialTheme.typography.labelSmall,
                color = OledTextSecondary.copy(alpha = 0.82f)
            )
        }
    }
}
