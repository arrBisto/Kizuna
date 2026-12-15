package com.kizuna.agent.ui.avatar

import android.net.Uri
import android.view.Choreographer
import android.view.SurfaceView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.google.android.filament.utils.ModelViewer
import com.google.android.filament.utils.Utils
import com.kizuna.agent.state.KizunaUiState
import com.kizuna.agent.ui.theme.FrostedNeonCard
import com.kizuna.agent.ui.theme.KizunaTopBar
import com.kizuna.agent.ui.theme.LocalKizunaAccent
import com.kizuna.agent.ui.theme.NeonCrimson
import com.kizuna.agent.ui.theme.NeonEmerald
import com.kizuna.agent.ui.theme.NeonPillBadge
import com.kizuna.agent.ui.theme.OledDangerRed
import com.kizuna.agent.ui.theme.OledPureBlack
import com.kizuna.agent.ui.theme.OledTextPrimary
import com.kizuna.agent.ui.theme.OledTextSecondary
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin

private val avatarEmotes = listOf("Idle", "Focus", "Smirk", "Sigh")

// Verified pixel-accurate normalized mouth center on img_kizuna_bust.png (1024x1024)
private const val BUST_MOUTH_X_FRAC = 0.4922f
private const val BUST_MOUTH_Y_FRAC = 0.4814f
private const val BUST_MOUTH_W_FRAC = 0.082f
private const val BUST_MOUTH_TILT_DEG = -6.5f

@Composable
fun AvatarScreen(
    state: KizunaUiState,
    onToggleMic: () -> Unit,
    onTestLipSync: () -> Unit,
    onStopLipSync: () -> Unit,
    onHomeClick: () -> Unit
) {
    val accent = LocalKizunaAccent.current

    var selectedEmote by remember { mutableStateOf("Idle") }
    // Default fallback AI avatar is the icon portrait image (img_kizuna_bust) with live lip-sync
    var useIconPortrait by remember { mutableStateOf(true) }
    var loadedModelUri by remember { mutableStateOf<Uri?>(null) }
    var filamentError by remember { mutableStateOf<String?>(null) }

    val modelPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            loadedModelUri = uri
            filamentError = null
        }
    }

    val infinite = rememberInfiniteTransition(label = "avatar_motion")
    val breath by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(3200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breath"
    )
    val haloSpin by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(26000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "halo_spin"
    )
    val eqPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 6.28318f,
        animationSpec = infiniteRepeatable(
            animation = tween(900),
            repeatMode = RepeatMode.Restart
        ),
        label = "eq_phase"
    )

    val mouthOpen = state.avatarMouthOpen
    val isSpeaking = state.avatarSpeaking

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(OledPureBlack)
    ) {
        if (loadedModelUri != null && filamentError == null) {
            FilamentModelViewport(
                modelUri = loadedModelUri!!,
                onError = { err -> filamentError = err },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            // Cinematic emerald/crimson aurora & rotating magic ring pulsing brighter when speaking
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val cy = size.height * 0.44f
                val speakBoost = mouthOpen * 0.22f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            NeonEmerald.copy(alpha = (0.24f + 0.08f * breath + speakBoost).coerceAtMost(0.65f)),
                            accent.primary.copy(alpha = 0.12f),
                            Color.Transparent
                        ),
                        center = Offset(cx, cy),
                        radius = size.width * (0.82f + mouthOpen * 0.12f)
                    ),
                    radius = size.width * (0.82f + mouthOpen * 0.12f),
                    center = Offset(cx, cy),
                    blendMode = BlendMode.Screen
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            NeonCrimson.copy(alpha = 0.12f + 0.05f * (1f - breath)),
                            Color.Transparent
                        ),
                        center = Offset(cx - size.width * 0.2f, cy - size.height * 0.16f),
                        radius = size.width * 0.48f
                    ),
                    radius = size.width * 0.48f,
                    center = Offset(cx - size.width * 0.2f, cy - size.height * 0.16f),
                    blendMode = BlendMode.Screen
                )
                rotate(degrees = haloSpin, pivot = Offset(cx, cy)) {
                    drawCircle(
                        color = NeonEmerald.copy(alpha = 0.30f + mouthOpen * 0.38f),
                        radius = size.width * (0.43f + mouthOpen * 0.03f),
                        center = Offset(cx, cy),
                        style = Stroke(
                            width = 2.2f + mouthOpen * 2f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(24f, 18f))
                        ),
                        blendMode = BlendMode.Screen
                    )
                }
            }

            if (useIconPortrait) {
                // Exact 1:1 icon portrait with pixel-locked animated lip-sync mouth overlay!
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 68.dp, bottom = 148.dp, start = 8.dp, end = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val squareSide = min(maxWidth.value, maxHeight.value).dp
                    Box(
                        modifier = Modifier
                            .size(squareSide)
                            .graphicsLayer {
                                val s = 1.0f + breath * 0.018f + mouthOpen * 0.012f
                                scaleX = s
                                scaleY = s
                                translationY = -breath * 8f - mouthOpen * 3f
                            }
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_kizuna_bust),
                            contentDescription = "KIZUNA talking portrait avatar",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )

                        // Lip-sync mouth Canvas aligned pixel-accurately inside the exact 1024x1024 frame
                        LipSyncMouthOverlay(
                            mouthOpen = mouthOpen,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            } else {
                // Optional Full-body toggle view
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 64.dp, bottom = 122.dp),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_kizuna_full),
                        contentDescription = "KIZUNA full-body fallback avatar",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val scale = 1.0f + breath * 0.02f + mouthOpen * 0.01f
                                scaleX = scale
                                scaleY = scale
                                translationY = -breath * 8f
                            }
                    )
                }
            }

            // Smooth bottom vignette fade into #000000 OLED
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Transparent,
                            0.62f to OledPureBlack.copy(alpha = 0.78f),
                            1.0f to OledPureBlack.copy(alpha = 0.98f)
                        )
                    )
            )
        }

        // Top Bar overlay
        KizunaTopBar(
            title = "AVATAR",
            subtitle = if (isSpeaking) "SPEAKING • LIP-SYNC ACTIVE" else "AFTER-HOURS • ${state.telemetry.archetype}",
            onHomeClick = onHomeClick,
            trailingActions = {
                IconButton(
                    onClick = { modelPicker.launch(arrayOf("*/*")) },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("avatar_load_vrm_button")
                        .clip(CircleShape)
                        .background(NeonEmerald.copy(alpha = 0.16f))
                        .border(1.dp, NeonEmerald.copy(alpha = 0.6f), CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FolderOpen,
                        contentDescription = "Load VRM or GLB avatar",
                        tint = NeonEmerald
                    )
                }
            },
            modifier = Modifier.align(Alignment.TopCenter)
        )

        // Bottom Frosted Rig, Lip-Sync & Voice Dock
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    NeonPillBadge(
                        text = if (isSpeaking) {
                            "LIP-SYNC ${(mouthOpen * 100).toInt()}%"
                        } else if (loadedModelUri != null && filamentError == null) {
                            "FILAMENT 3D"
                        } else {
                            "144Hz • ${selectedEmote.uppercase()}"
                        },
                        color = NeonEmerald
                    )
                    if (loadedModelUri == null || filamentError != null) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(accent.primary.copy(alpha = 0.18f))
                                .border(1.dp, accent.primary.copy(alpha = 0.6f), RoundedCornerShape(50))
                                .clickable { useIconPortrait = !useIconPortrait }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                .testTag("avatar_view_mode_toggle")
                        ) {
                            Text(
                                text = if (useIconPortrait) "ICON" else "FULL",
                                style = MaterialTheme.typography.labelSmall,
                                color = accent.primary
                            )
                        }
                    }
                }

                // Live talking audio equalizer synced with mouthOpen
                Canvas(
                    modifier = Modifier
                        .width(68.dp)
                        .height(22.dp)
                ) {
                    val bars = 8
                    val gap = 4.dp.toPx()
                    val bw = (size.width - gap * (bars - 1)) / bars
                    for (i in 0 until bars) {
                        val amp = if (isSpeaking) {
                            (0.22f + 0.78f * mouthOpen * (0.45f + 0.55f * abs(sin(eqPhase * 1.4f + i * 0.85f))))
                        } else if (state.duplexMicLocked) {
                            (0.24f + 0.60f * abs(sin(eqPhase + i * 0.7f)))
                        } else {
                            (0.14f + 0.18f * abs(sin(eqPhase * 0.5f + i * 0.6f)))
                        }
                        val h = size.height * amp.coerceIn(0.12f, 1f)
                        drawRoundRect(
                            color = if (isSpeaking || state.duplexMicLocked) NeonEmerald else accent.primary.copy(alpha = 0.75f),
                            topLeft = Offset(i * (bw + gap), (size.height - h) / 2f),
                            size = Size(bw, h),
                            cornerRadius = CornerRadius(4f, 4f)
                        )
                    }
                }
            }

            if (filamentError != null) {
                Text(
                    text = "3D loader notice: $filamentError (using icon fallback)",
                    style = MaterialTheme.typography.labelSmall,
                    color = OledTextSecondary
                )
            }

            FrostedNeonCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = NeonEmerald.copy(alpha = 0.72f),
                tintColor = NeonEmerald,
                tintStrength = 0.16f
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Emotes + Mic Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            avatarEmotes.forEach { emote ->
                                val selected = emote == selectedEmote
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            if (selected) NeonEmerald.copy(alpha = 0.28f)
                                            else Color(0x18FFFFFF)
                                        )
                                        .border(
                                            1.dp,
                                            if (selected) NeonEmerald else Color(0x30FFFFFF),
                                            RoundedCornerShape(10.dp)
                                        )
                                        .clickable { selectedEmote = emote }
                                        .padding(horizontal = 10.dp, vertical = 8.dp)
                                        .testTag("avatar_emote_${emote.lowercase()}")
                                ) {
                                    Text(
                                        text = emote,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                        ),
                                        color = if (selected) NeonEmerald else OledTextPrimary
                                    )
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            // Live Test Lip-Sync button
                            IconButton(
                                onClick = { if (isSpeaking) onStopLipSync() else onTestLipSync() },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("avatar_test_lipsync_button")
                                    .clip(CircleShape)
                                    .background(
                                        if (isSpeaking) NeonEmerald.copy(alpha = 0.30f)
                                        else accent.primary.copy(alpha = 0.16f)
                                    )
                                    .border(
                                        1.2.dp,
                                        if (isSpeaking) NeonEmerald else accent.primary,
                                        CircleShape
                                    )
                            ) {
                                Icon(
                                    imageVector = if (isSpeaking) Icons.Rounded.Stop else Icons.Rounded.RecordVoiceOver,
                                    contentDescription = if (isSpeaking) "Stop lip-sync test" else "Test voice lip-sync",
                                    tint = if (isSpeaking) NeonEmerald else accent.primary
                                )
                            }

                            IconButton(
                                onClick = onToggleMic,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("avatar_mic_button")
                                    .clip(CircleShape)
                                    .background(
                                        if (state.duplexMicLocked) OledDangerRed.copy(alpha = 0.28f)
                                        else NeonEmerald.copy(alpha = 0.18f)
                                    )
                                    .border(
                                        1.2.dp,
                                        if (state.duplexMicLocked) OledDangerRed else NeonEmerald,
                                        CircleShape
                                    )
                            ) {
                                Icon(
                                    imageVector = if (state.duplexMicLocked) Icons.Rounded.Mic else Icons.Rounded.MicOff,
                                    contentDescription = "Toggle duplex voice on avatar stage",
                                    tint = if (state.duplexMicLocked) OledDangerRed else NeonEmerald
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isSpeaking) "Playing live TTS lip-sync animation…" else "Tap speaker icon to test lip-sync or mic to talk",
                            style = MaterialTheme.typography.labelSmall,
                            color = OledTextSecondary
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                }
            }
        }
    }
}

/**
 * Anime-shaded procedural mouth cavity overlay precisely locked to img_kizuna_bust.png's
 * smile curve (49.2% X, 48.1% Y, -6.5 deg tilt). Invisible when mouthOpen < 0.04f so her
 * original crisp artwork smile remains untouched at rest.
 */
@Composable
private fun LipSyncMouthOverlay(
    mouthOpen: Float,
    modifier: Modifier = Modifier
) {
    if (mouthOpen < 0.04f) return
    Canvas(modifier = modifier) {
        val cx = size.width * BUST_MOUTH_X_FRAC
        val cy = size.height * BUST_MOUTH_Y_FRAC
        val mw = size.width * BUST_MOUTH_W_FRAC * (0.86f + 0.16f * mouthOpen)
        val mh = size.height * (0.008f + 0.040f * mouthOpen)

        rotate(degrees = BUST_MOUTH_TILT_DEG, pivot = Offset(cx, cy)) {
            val left = cx - mw * 0.48f
            val right = cx + mw * 0.48f
            val topY = cy - mh * 0.18f
            val botY = cy + mh * 0.88f

            val mouthPath = Path().apply {
                moveTo(left, topY + mh * 0.12f)
                quadraticTo(cx, topY - mh * 0.16f, right, topY + mh * 0.10f)
                quadraticTo(cx, botY + mh * 0.25f, left, topY + mh * 0.12f)
                close()
            }

            // Deep anime inner mouth cavity
            drawPath(
                path = mouthPath,
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFF230C12), Color(0xFF421520)),
                    startY = topY,
                    endY = botY
                )
            )

            // Clip tongue & upper teeth cleanly inside the mouth opening
            clipPath(mouthPath) {
                // Soft rosy tongue arc at bottom
                drawOval(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0xFFD66A7B), Color(0xFF9E3F50)),
                        startY = cy + mh * 0.22f,
                        endY = botY + mh * 0.2f
                    ),
                    topLeft = Offset(cx - mw * 0.34f, cy + mh * 0.28f),
                    size = Size(mw * 0.68f, mh * 0.72f)
                )
                // Clean upper teeth highlight crescent
                drawRect(
                    color = Color(0xFFF6F0F2).copy(alpha = 0.90f),
                    topLeft = Offset(cx - mw * 0.36f, topY - mh * 0.06f),
                    size = Size(mw * 0.72f, mh * 0.26f)
                )
            }

            // Soft glossy lip outline & bottom rim matching her portrait's lighting
            drawPath(
                path = mouthPath,
                color = Color(0xFF3A1A22).copy(alpha = 0.88f),
                style = Stroke(width = 1.6f)
            )
            // Subtle lower-lip specular glint
            drawLine(
                color = Color(0xFFFFD8DF).copy(alpha = 0.50f * mouthOpen),
                start = Offset(cx - mw * 0.14f, botY + mh * 0.14f),
                end = Offset(cx + mw * 0.16f, botY + mh * 0.10f),
                strokeWidth = 2.0f
            )
        }
    }
}

@Composable
private fun FilamentModelViewport(
    modelUri: Uri,
    onError: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var viewerRef by remember { mutableStateOf<ModelViewer?>(null) }

    DisposableEffect(modelUri) {
        val choreographer = Choreographer.getInstance()
        val frameCallback = object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                viewerRef?.let { mv ->
                    runCatching { mv.render(frameTimeNanos) }
                }
                choreographer.postFrameCallback(this)
            }
        }
        choreographer.postFrameCallback(frameCallback)
        onDispose {
            choreographer.removeFrameCallback(frameCallback)
            viewerRef = null
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            SurfaceView(ctx).apply {
                runCatching {
                    Utils.init()
                    val mv = ModelViewer(this)
                    setOnTouchListener(mv)
                    context.contentResolver.openInputStream(modelUri)?.use { stream ->
                        val bytes = stream.readBytes()
                        val buf = ByteBuffer.allocateDirect(bytes.size).apply {
                            put(bytes)
                            rewind()
                        }
                        val name = modelUri.lastPathSegment?.lowercase().orEmpty()
                        if (name.endsWith(".gltf")) {
                            mv.loadModelGltfAsync(buf) { uriStr ->
                                context.contentResolver.openInputStream(Uri.parse(uriStr))?.use { res ->
                                    val r = res.readBytes()
                                    ByteBuffer.allocateDirect(r.size).apply { put(r); rewind() }
                                } ?: ByteBuffer.allocateDirect(0)
                            }
                        } else {
                            mv.loadModelGlb(buf)
                        }
                        mv.transformToUnitCube()
                    }
                    viewerRef = mv
                }.onFailure { t ->
                    onError(t.message ?: "EGL/Filament unavailable")
                }
            }
        }
    )
}
