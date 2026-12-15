package com.kizuna.agent.ui.avatar

import android.net.Uri
import android.view.Choreographer
import android.view.SurfaceView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import com.kizuna.agent.ui.theme.NeonPillBadge
import com.kizuna.agent.ui.theme.OledDangerRed
import com.kizuna.agent.ui.theme.OledPureBlack
import com.kizuna.agent.ui.theme.OledTextPrimary
import com.kizuna.agent.ui.theme.OledTextSecondary
import java.nio.ByteBuffer
import kotlin.math.sin

private val avatarEmotes = listOf("Idle", "Focus", "Smirk", "Sigh")

@Composable
fun AvatarScreen(
    state: KizunaUiState,
    onToggleMic: () -> Unit,
    onHomeClick: () -> Unit
) {
    val context = LocalContext.current
    val accent = LocalKizunaAccent.current

    var selectedEmote by remember { mutableStateOf("Idle") }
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
    val eqPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 6.28318f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100),
            repeatMode = RepeatMode.Restart
        ),
        label = "eq_phase"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(OledPureBlack)
    ) {
        // 3D Filament surface when a user .vrm / .glb / .gltf model is loaded,
        // else seamless animated 2.5D portrait stage blending into #000000 OLED.
        if (loadedModelUri != null && filamentError == null) {
            FilamentModelViewport(
                modelUri = loadedModelUri!!,
                onError = { err -> filamentError = err },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(OledPureBlack),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_kizuna_avatar_1797346180459),
                    contentDescription = "KIZUNA 3D avatar preview stage",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val scale = 1.02f + (breath * 0.025f)
                            scaleX = scale
                            scaleY = scale
                            translationY = -breath * 12f
                        }
                )
                // Bottom & top vignette into pure OLED black
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to OledPureBlack.copy(alpha = 0.7f),
                                0.2f to Color.Transparent,
                                0.65f to Color.Transparent,
                                1.0f to OledPureBlack.copy(alpha = 0.96f)
                            )
                        )
                )
            }
        }

        // Top Bar overlay
        KizunaTopBar(
            title = "AVATAR",
            subtitle = "AFTER-HOURS • ${state.telemetry.archetype}",
            onHomeClick = onHomeClick,
            trailingActions = {
                IconButton(
                    onClick = { modelPicker.launch(arrayOf("*/*")) },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("avatar_load_vrm_button")
                        .clip(CircleShape)
                        .background(accent.primary.copy(alpha = 0.14f))
                        .border(1.dp, accent.primary.copy(alpha = 0.45f), CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Filled.FolderOpen,
                        contentDescription = "Load VRM or GLB avatar",
                        tint = accent.primary
                    )
                }
            },
            modifier = Modifier.align(Alignment.TopCenter)
        )

        // Bottom Frosted Rig & Voice Dock
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                NeonPillBadge(
                    text = if (loadedModelUri != null && filamentError == null) {
                        "FILAMENT 3D ACTIVE"
                    } else if (filamentError != null) {
                        "STAGE FALLBACK"
                    } else {
                        "144Hz RIG • ${selectedEmote.uppercase()}"
                    },
                    color = accent.primary
                )

                // Mini audio lip-sync equalizer
                Canvas(
                    modifier = Modifier
                        .width(68.dp)
                        .height(22.dp)
                ) {
                    val bars = 8
                    val gap = 4.dp.toPx()
                    val bw = (size.width - gap * (bars - 1)) / bars
                    for (i in 0 until bars) {
                        val amp = if (state.duplexMicLocked) {
                            (0.3f + 0.7f * kotlin.math.abs(sin(eqPhase + i * 0.7f)))
                        } else {
                            (0.18f + 0.22f * kotlin.math.abs(sin(eqPhase * 0.5f + i * 0.6f)))
                        }
                        val h = size.height * amp
                        drawRoundRect(
                            color = if (state.duplexMicLocked) accent.primary else accent.secondary.copy(alpha = 0.7f),
                            topLeft = Offset(i * (bw + gap), (size.height - h) / 2f),
                            size = Size(bw, h),
                            cornerRadius = CornerRadius(4f, 4f)
                        )
                    }
                }
            }

            if (filamentError != null) {
                Text(
                    text = "3D loader notice: $filamentError (displaying portrait stage)",
                    style = MaterialTheme.typography.labelSmall,
                    color = OledTextSecondary
                )
            }

            FrostedNeonCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = accent.primary.copy(alpha = 0.52f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 10.dp),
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
                                        if (selected) accent.primary.copy(alpha = 0.24f)
                                        else Color(0x14FFFFFF)
                                    )
                                    .border(
                                        1.dp,
                                        if (selected) accent.primary else Color(0x28FFFFFF),
                                        RoundedCornerShape(10.dp)
                                    )
                                    .clickable { selectedEmote = emote }
                                    .padding(horizontal = 11.dp, vertical = 8.dp)
                                    .testTag("avatar_emote_${emote.lowercase()}")
                            ) {
                                Text(
                                    text = emote,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                    ),
                                    color = if (selected) accent.primary else OledTextPrimary
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = onToggleMic,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("avatar_mic_button")
                            .clip(CircleShape)
                            .background(
                                if (state.duplexMicLocked) OledDangerRed.copy(alpha = 0.26f)
                                else accent.primary.copy(alpha = 0.16f)
                            )
                            .border(
                                1.dp,
                                if (state.duplexMicLocked) OledDangerRed else accent.primary,
                                CircleShape
                            )
                    ) {
                        Icon(
                            imageVector = if (state.duplexMicLocked) Icons.Filled.Mic else Icons.Filled.MicOff,
                            contentDescription = "Toggle duplex voice on avatar stage",
                            tint = if (state.duplexMicLocked) OledDangerRed else accent.primary
                        )
                    }
                }
            }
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
