package com.kizuna.agent.ui.sleep

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kizuna.agent.state.KizunaUiState
import com.kizuna.agent.ui.theme.FrostedNeonCard
import com.kizuna.agent.ui.theme.KizunaOledBackdrop
import com.kizuna.agent.ui.theme.KizunaTopBar
import com.kizuna.agent.ui.theme.LocalKizunaAccent
import com.kizuna.agent.ui.theme.NeonPillBadge
import com.kizuna.agent.ui.theme.OledPureBlack
import com.kizuna.agent.ui.theme.OledTextPrimary
import com.kizuna.agent.ui.theme.OledTextSecondary
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun SleepScreen(
    state: KizunaUiState,
    onBeginSleep: () -> Unit,
    onHomeClick: () -> Unit
) {
    val accent = LocalKizunaAccent.current
    val infinite = rememberInfiniteTransition(label = "sleep_brain")
    val pulse by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )
    val rotation by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(18000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rotation"
    )

    val progressAnim by animateFloatAsState(
        targetValue = (state.sleepPercent / 100f).coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.9f, stiffness = 200f),
        label = "sleep_progress"
    )

    KizunaOledBackdrop(ambientIntensity = 0.14f + (pulse * 0.10f)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            KizunaTopBar(
                title = "SLEEP & SELF-HEAL",
                subtitle = if (state.sleepRunning) "CONSOLIDATING" else "MEMORY RITUAL",
                onHomeClick = onHomeClick
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                NeonPillBadge(
                    text = if (state.sleepRunning) "ACTIVE • ${state.sleepPercent}%" else "BLAKE3 WAL READY",
                    color = accent.primary
                )

                Spacer(modifier = Modifier.height(22.dp))

                // Pulsing animated neon wireframe neural brain
                Box(
                    modifier = Modifier.size(230.dp),
                    contentAlignment = Alignment.Center
                ) {
                    WireframeBrainCanvas(
                        primary = accent.primary,
                        secondary = accent.secondary,
                        pulse = pulse,
                        phaseDeg = rotation,
                        active = state.sleepRunning
                    )
                }

                Spacer(modifier = Modifier.height(22.dp))

                Text(
                    text = state.sleepStage,
                    style = MaterialTheme.typography.headlineSmall.copy(letterSpacing = 1.sp),
                    color = OledTextPrimary,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = state.sleepDetail,
                    style = MaterialTheme.typography.bodySmall,
                    color = OledTextSecondary,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(24.dp))

                FrostedNeonCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = accent.primary.copy(alpha = 0.55f)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        LinearProgressIndicator(
                            progress = { progressAnim },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(RoundedCornerShape(50)),
                            color = accent.primary,
                            trackColor = Color(0x24FFFFFF)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "${state.sleepPercent}% — Distills memories, rebuilds 9-domain sdot RAG, clears sandbox tmp, and writes last_good_state.snap.",
                            style = MaterialTheme.typography.labelSmall,
                            color = OledTextSecondary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                if (!state.sleepRunning) {
                    Button(
                        onClick = onBeginSleep,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accent.primary,
                            contentColor = OledPureBlack
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("sleep_begin_button")
                    ) {
                        Text(
                            text = if (state.sleepPercent >= 100) "Run Consolidation Again" else "Begin Sleep & Self-Heal",
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onHomeClick,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("sleep_done_home_button")
                    ) {
                        Text("Return to Launcher", color = accent.primary)
                    }
                }
            }
        }
    }
}

@Composable
private fun WireframeBrainCanvas(
    primary: Color,
    secondary: Color,
    pulse: Float,
    phaseDeg: Float,
    active: Boolean
) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val baseR = size.minDimension * 0.36f
        val breathScale = 1f + (if (active) 0.08f else 0.035f) * pulse

        // Outer concentric glow rings
        drawCircle(
            color = primary.copy(alpha = 0.08f + 0.08f * pulse),
            radius = baseR * 1.28f * breathScale,
            center = Offset(cx, cy),
            style = Stroke(width = 1.5f)
        )
        drawCircle(
            color = secondary.copy(alpha = 0.14f + 0.12f * pulse),
            radius = baseR * 1.08f * breathScale,
            center = Offset(cx, cy),
            style = Stroke(width = 1.2f)
        )

        // Generate 16 dual-hemisphere neural nodes
        val nodes = ArrayList<Offset>(16)
        val count = 16
        for (i in 0 until count) {
            val angle = ((i.toFloat() / count) * 360f + phaseDeg * 0.35f) * (PI / 180.0)
            val lobeX = if (cos(angle) >= 0) 0.96f else 0.96f
            val lobeIndent = 1f - 0.18f * (sin(angle) * sin(angle)).toFloat().let { if (i % 8 == 0) 0.9f else it * 0.35f }
            val r = baseR * breathScale * lobeIndent
            val x = cx + (cos(angle) * r * lobeX).toFloat()
            val y = cy + (sin(angle) * r * 0.86f).toFloat()
            nodes.add(Offset(x, y))
        }

        // Inner cortical ring nodes
        val innerNodes = ArrayList<Offset>(8)
        for (i in 0 until 8) {
            val angle = ((i * 45f) - phaseDeg * 0.5f) * (PI / 180.0)
            val r = baseR * 0.50f * breathScale
            innerNodes.add(
                Offset(
                    cx + (cos(angle) * r).toFloat(),
                    cy + (sin(angle) * r * 0.85f).toFloat()
                )
            )
        }

        // Midline corpus callosum wireframe
        drawLine(
            color = secondary.copy(alpha = 0.45f),
            start = Offset(cx, cy - baseR * 0.78f * breathScale),
            end = Offset(cx, cy + baseR * 0.78f * breathScale),
            strokeWidth = 2f,
            cap = StrokeCap.Round
        )

        // Outer mesh connections
        for (i in nodes.indices) {
            val a = nodes[i]
            val b = nodes[(i + 1) % nodes.size]
            val c = nodes[(i + 3) % nodes.size]
            drawLine(
                color = primary.copy(alpha = 0.42f + 0.35f * pulse),
                start = a,
                end = b,
                strokeWidth = 2f
            )
            drawLine(
                color = secondary.copy(alpha = 0.18f + 0.25f * pulse),
                start = a,
                end = c,
                strokeWidth = 1.2f
            )
            // Bridge to inner ring
            val inner = innerNodes[i % innerNodes.size]
            drawLine(
                color = primary.copy(alpha = 0.22f + 0.30f * pulse),
                start = a,
                end = inner,
                strokeWidth = 1.2f
            )
        }

        // Inner core mesh
        for (i in innerNodes.indices) {
            drawLine(
                color = secondary.copy(alpha = 0.55f),
                start = innerNodes[i],
                end = innerNodes[(i + 1) % innerNodes.size],
                strokeWidth = 1.8f
            )
            drawLine(
                color = primary.copy(alpha = 0.35f + 0.2f * pulse),
                start = innerNodes[i],
                end = Offset(cx, cy),
                strokeWidth = 1.2f
            )
        }

        // Nodes
        nodes.forEachIndexed { idx, p ->
            drawCircle(
                color = if (idx % 2 == 0) primary else secondary,
                radius = if (active) 5.5f + 2f * pulse else 4.5f,
                center = p
            )
        }
        innerNodes.forEach { p ->
            drawCircle(
                color = primary.copy(alpha = 0.9f),
                radius = 4f + 1.5f * pulse,
                center = p
            )
        }
        drawCircle(
            color = primary,
            radius = 9f + 4f * pulse,
            center = Offset(cx, cy)
        )
    }
}
