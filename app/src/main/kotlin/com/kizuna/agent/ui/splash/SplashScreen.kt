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
    val alpha: Float
)

@Composable
fun SplashScreen(
    onEnter: () -> Unit
) {
    val titleAlpha = remember { Animatable(0f) }
    val titleSlide = remember { Animatable(-24f) }
    val bgAlpha = remember { Animatable(0f) }
    val ctaAlpha = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        bgAlpha.animateTo(1f, tween(800, easing = FastOutSlowInEasing))
    }
    LaunchedEffect(Unit) {
        titleAlpha.animateTo(1f, tween(700, delayMillis = 120, easing = FastOutSlowInEasing))
        titleSlide.animateTo(0f, spring(dampingRatio = 0.78f, stiffness = 200f))
    }
    LaunchedEffect(Unit) {
        ctaAlpha.animateTo(1f, tween(650, delayMillis = 480, easing = FastOutSlowInEasing))
    }

    val infinite = rememberInfiniteTransition(label = "kizuna_splash_fx")
    val ringSpin by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(20000, easing = LinearEasing), RepeatMode.Restart),
        label = "rune_spin"
    )
    val fogTime by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 6.283185f,
        animationSpec = infiniteRepeatable(tween(11000, easing = LinearEasing), RepeatMode.Restart),
        label = "fog_drift"
    )
    val emberTime by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(6200, easing = LinearEasing), RepeatMode.Restart),
        label = "ember_rise"
    )
    val pulse by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2000, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "emerald_pulse"
    )
    val waveExpand by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(3800, easing = LinearEasing), RepeatMode.Restart),
        label = "wave_expand"
    )
    val ctaPulse by infinite.animateFloat(
        initialValue = 0.70f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1100, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "cta_pulse"
    )
    val traceTravel by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2200, easing = LinearEasing), RepeatMode.Restart),
        label = "circuit_pulse"
    )

    val embers = remember {
        List(38) { i ->
            EmeraldEmber(
                xFrac = ((i * 29 + 11) % 100) / 100f,
                speed = 0.65f + ((i * 17) % 10) * 0.1f,
                radius = 1.8f + (i % 4) * 1.4f,
                phase = (i * 0.16f) % 1f,
                driftAmp = 16f + (i % 5) * 6f
            )
        }
    }

    // Pure soft emerald smoke/mist wisps — ZERO hard black rectangle!
    val fogPuffs = remember {
        listOf(
            FogPuff(0.14f, 0.90f, 0.56f, 0.16f, 1.0f, 0.0f, 0.24f),
            FogPuff(0.54f, 0.95f, 0.64f, 0.17f, -1.0f, 1.5f, 0.20f),
            FogPuff(0.86f, 0.89f, 0.56f, 0.16f, 1.0f, 2.8f, 0.22f),
            FogPuff(0.08f, 0.82f, 0.44f, 0.12f, 1.0f, 2.1f, 0.14f),
            FogPuff(0.92f, 0.80f, 0.46f, 0.12f, -1.0f, 4.3f, 0.15f),
            FogPuff(0.42f, 0.87f, 0.52f, 0.13f, 1.0f, 0.9f, 0.15f)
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
        // 1. Seamless full-height emerald rune + circuit artwork (no Lilith-OS, no seam!)
        Image(
            painter = painterResource(id = R.drawable.img_kizuna_splash_bg),
            contentDescription = "KIZUNA emerald rune splash artwork",
            contentScale = ContentScale.Crop,
            alignment = Alignment.TopCenter,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = bgAlpha.value
                    val s = 1.02f + pulse * 0.028f
                    scaleX = s
                    scaleY = s
                    translationY = -pulse * 6f
                }
        )

        // 2. Animated green background energy: pulsing aura, expanding energy rings,
        //    rotating rune circle, bilateral circuit sparks & drifting emerald embers
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val cx = w * 0.50f
            val cy = h * 0.34f

            // Pulsing emerald backlight breathing wave
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        NeonEmerald.copy(alpha = 0.22f + 0.14f * pulse),
                        Color(0xFF00A859).copy(alpha = 0.10f * pulse),
                        Color.Transparent
                    ),
                    center = Offset(cx, cy),
                    radius = w * (0.76f + 0.10f * pulse)
                ),
                radius = w * (0.76f + 0.10f * pulse),
                center = Offset(cx, cy),
                blendMode = BlendMode.Screen
            )

            // Expanding sonar-like emerald energy ripple
            val waveR = w * (0.22f + waveExpand * 0.62f)
            val waveAlpha = (1f - waveExpand) * 0.32f
            drawCircle(
                color = NeonEmerald.copy(alpha = waveAlpha),
                radius = waveR,
                center = Offset(cx, cy),
                style = Stroke(width = 2.5f),
                blendMode = BlendMode.Screen
            )

            // Counter-rotating glowing rune arcs echoing the background magic circle
            val ringR = w * 0.45f
            rotate(degrees = ringSpin, pivot = Offset(cx, cy)) {
                drawCircle(
                    color = NeonEmerald.copy(alpha = 0.34f + 0.16f * pulse),
                    radius = ringR,
                    center = Offset(cx, cy),
                    style = Stroke(
                        width = 2.4f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(24f, 16f, 8f, 14f))
                    ),
                    blendMode = BlendMode.Screen
                )
            }
            rotate(degrees = -ringSpin * 1.45f, pivot = Offset(cx, cy)) {
                drawCircle(
                    color = Color(0xFF4BFFAD).copy(alpha = 0.26f + 0.12f * pulse),
                    radius = ringR * 0.85f,
                    center = Offset(cx, cy),
                    style = Stroke(
                        width = 1.6f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 26f))
                    ),
                    blendMode = BlendMode.Screen
                )
                for (k in 0 until 6) {
                    val ang = (k * 60.0) * PI / 180.0
                    val px = cx + (cos(ang) * ringR * 0.85f).toFloat()
                    val py = cy + (sin(ang) * ringR * 0.85f).toFloat()
                    drawCircle(
                        color = Color(0xFFD6FFEC).copy(alpha = 0.72f + 0.25f * pulse),
                        radius = 4f + 2f * pulse,
                        center = Offset(px, py),
                        blendMode = BlendMode.Screen
                    )
                }
            }

            // Animated neon circuit-board energy pulses shooting upward along BOTH sides
            val traceXs = listOf(w * 0.06f, w * 0.12f, w * 0.84f, w * 0.89f, w * 0.94f)
            traceXs.forEachIndexed { idx, tx ->
                val headY = h * (0.92f - ((traceTravel + idx * 0.23f) % 1f) * 0.84f)
                drawLine(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color.Transparent, NeonEmerald.copy(alpha = 0.75f), Color.Transparent),
                        startY = headY + 95f,
                        endY = headY - 95f
                    ),
                    start = Offset(tx, headY + 95f),
                    end = Offset(tx, headY - 95f),
                    strokeWidth = 3f,
                    blendMode = BlendMode.Screen
                )
                drawCircle(
                    color = Color(0xFFD6FFEC).copy(alpha = 0.9f),
                    radius = 4.2f,
                    center = Offset(tx, headY - 12f),
                    blendMode = BlendMode.Screen
                )
            }

            // Rising glowing emerald firefly embers & bright bokeh sparks
            embers.forEach { em ->
                val p = (emberTime * em.speed + em.phase) % 1f
                val py = h * (1.02f - p * 1.06f)
                val px = w * em.xFrac + sin(p * 6.283f + em.phase * 10f) * em.driftAmp
                val a = sin(p * PI.toFloat()).coerceIn(0f, 1f) * 0.90f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFE0FFF2).copy(alpha = a),
                            NeonEmerald.copy(alpha = a * 0.7f),
                            Color.Transparent
                        ),
                        center = Offset(px, py),
                        radius = em.radius * 3.5f
                    ),
                    radius = em.radius * 3.5f,
                    center = Offset(px, py),
                    blendMode = BlendMode.Screen
                )
            }

            // Soft feathered emerald mist plumes at bottom (no hard box edges!)
            fogPuffs.forEach { puff ->
                val dx = sin(fogTime * puff.driftSpeed + puff.phase) * w * 0.12f
                val dy = cos(fogTime * 0.9f + puff.phase) * h * 0.025f
                val center = Offset(w * puff.baseX + dx, h * puff.baseYFrac + dy)
                val rx = w * puff.rxFrac
                val ry = h * puff.ryFrac
                drawOval(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF00E676).copy(alpha = puff.alpha * (0.80f + 0.35f * pulse)),
                            Color(0xFF005C36).copy(alpha = puff.alpha * 0.45f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = rx
                    ),
                    topLeft = Offset(center.x - rx, center.y - ry),
                    size = Size(rx * 2f, ry * 2f),
                    blendMode = BlendMode.Screen
                )
            }

            // Soft top vignette (explicit startY=0f, endY=h*0.20f) so KIZUNA reads ultra sharp
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        OledPureBlack.copy(alpha = 0.62f),
                        Color.Transparent
                    ),
                    startY = 0f,
                    endY = h * 0.20f
                ),
                topLeft = Offset.Zero,
                size = Size(w, h * 0.20f)
            )
        }

        // 3. TOP MIDDLE — Glowing "KIZUNA" title
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 18.dp, start = 20.dp, end = 20.dp)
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
                    fontSize = 42.sp,
                    letterSpacing = 12.sp,
                    fontWeight = FontWeight.Bold,
                    shadow = Shadow(
                        color = NeonEmerald.copy(alpha = 0.95f),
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

        // 4. BOTTOM — Frosted Emerald "TAP TO ENTER" floating inside pure animated smoke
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
                                Color(0xFF0A2016).copy(alpha = 0.58f),
                                NeonEmerald.copy(alpha = 0.24f * ctaPulse)
                            )
                        )
                    )
                    .border(
                        width = 1.5.dp,
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                NeonEmerald.copy(alpha = ctaPulse),
                                Color(0xFFD6FFEC).copy(alpha = 0.68f),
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
                                translationX = (ctaPulse - 0.70f) * 14f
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
