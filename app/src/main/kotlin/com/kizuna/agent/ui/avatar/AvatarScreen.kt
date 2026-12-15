package com.kizuna.agent.ui.avatar

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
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
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Settings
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
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.example.R
import com.google.android.filament.utils.ModelViewer
import com.google.android.filament.utils.Utils
import com.kizuna.agent.state.ChatModelChoice
import com.kizuna.agent.state.KizunaUiState
import com.kizuna.agent.ui.components.ModelSelectorSheet
import com.kizuna.agent.ui.theme.FrostedNeonCard
import com.kizuna.agent.ui.theme.KizunaTopBar
import com.kizuna.agent.ui.theme.LocalKizunaAccent
import com.kizuna.agent.ui.theme.NeonCrimson
import com.kizuna.agent.ui.theme.NeonEmerald
import com.kizuna.agent.ui.theme.NeonPillBadge
import com.kizuna.agent.ui.theme.NeonRose
import com.kizuna.agent.ui.theme.OledDangerRed
import com.kizuna.agent.ui.theme.OledGlassFillElevated
import com.kizuna.agent.ui.theme.OledPureBlack
import com.kizuna.agent.ui.theme.OledTextPrimary
import com.kizuna.agent.ui.theme.OledTextSecondary
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin

private val coreEmotes = listOf("Idle", "Focus", "Smirk", "Sigh")
private val fullRangeEmotes = listOf(
    "Idle", "Focus", "Smirk", "Sigh",
    "Blush", "Tease", "Flirty", "Playful",
    "Dominant", "Spicy", "Chaotic", "Tender"
)

private const val BUST_MOUTH_X_FRAC = 0.4922f
private const val BUST_MOUTH_Y_FRAC = 0.4814f
private const val BUST_MOUTH_W_FRAC = 0.082f
private const val BUST_MOUTH_TILT_DEG = -6.5f

@Composable
fun AvatarScreen(
    state: KizunaUiState,
    modelCatalog: List<ChatModelChoice>,
    onSelectModel: (ChatModelChoice) -> Unit,
    onOpenApiModels: () -> Unit,
    onToggleNsfwMode: () -> Unit,
    onSelectEmotion: (String) -> Unit,
    onSelectPersonality: (String) -> Unit,
    onUnfilteredChange: (Float) -> Unit,
    onToggleAutoSpeak: () -> Unit,
    onVoicePitchChange: (Float) -> Unit,
    onVoiceRateChange: (Float) -> Unit,
    onLipSyncSensitivityChange: (Float) -> Unit,
    onToggleShowHalo: () -> Unit,
    onToggleShowEqualizer: () -> Unit,
    onToggleBreathing: () -> Unit,
    onToggleKeepAwake: () -> Unit,
    onSoulAxisChange: (String, Float) -> Unit,
    onSetPttActive: (Boolean) -> Unit,
    onToggleOpenConvo: () -> Unit,
    onStatusChange: (String) -> Unit,
    onSubmitVoiceTurn: (String, () -> Unit) -> Unit,
    onTestLipSync: () -> Unit,
    onStopLipSync: () -> Unit,
    onHomeClick: () -> Unit
) {
    val context = LocalContext.current
    val accent = LocalKizunaAccent.current
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    var useIconPortrait by remember { mutableStateOf(true) }
    var loadedModelUri by remember { mutableStateOf<Uri?>(null) }
    var filamentError by remember { mutableStateOf<String?>(null) }
    var modelSheetOpen by remember { mutableStateOf(false) }
    var settingsSheetOpen by remember { mutableStateOf(false) }

    val openConvoActiveState = rememberUpdatedState(state.avatarOpenConvoActive)
    val pttActiveState = rememberUpdatedState(state.avatarPttActive)
    val speechAvailable = remember(context) { SpeechRecognizer.isRecognitionAvailable(context) }

    val recognizer = remember(context, speechAvailable) {
        if (speechAvailable) runCatching { SpeechRecognizer.createSpeechRecognizer(context) }.getOrNull() else null
    }

    val listenIntent = remember {
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
    }

    fun startSpeechListen() {
        mainHandler.post {
            if (recognizer != null) {
                runCatching {
                    recognizer.cancel()
                    recognizer.startListening(listenIntent)
                }
            }
        }
    }

    fun stopSpeechListen() {
        mainHandler.post {
            runCatching { recognizer?.stopListening() }
        }
    }

    DisposableEffect(recognizer) {
        recognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                onStatusChange(if (openConvoActiveState.value) "Open convo listening…" else "Listening (speak now)…")
            }

            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {
                if (pttActiveState.value) onSetPttActive(false)
            }

            override fun onError(error: Int) {
                val isSilence = error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                if (openConvoActiveState.value) {
                    mainHandler.postDelayed({
                        if (openConvoActiveState.value) startSpeechListen()
                    }, if (isSilence) 450L else 1200L)
                } else {
                    onSetPttActive(false)
                    if (!isSilence) {
                        onStatusChange("Mic error ($error) — tap mic to retry")
                    }
                }
            }

            override fun onResults(results: Bundle?) {
                val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                if (spoken.isNotBlank()) {
                    onSubmitVoiceTurn(spoken) {
                        if (openConvoActiveState.value) {
                            mainHandler.postDelayed({
                                if (openConvoActiveState.value) startSpeechListen()
                            }, 350L)
                        }
                    }
                } else if (openConvoActiveState.value) {
                    mainHandler.postDelayed({
                        if (openConvoActiveState.value) startSpeechListen()
                    }, 400L)
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                if (partial.isNotBlank()) {
                    onStatusChange("“$partial”")
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        onDispose {
            mainHandler.removeCallbacksAndMessages(null)
            runCatching { recognizer?.destroy() }
        }
    }

    var pendingVoiceAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            pendingVoiceAction?.invoke()
        } else {
            onStatusChange("Microphone permission required for voice")
        }
        pendingVoiceAction = null
    }

    fun ensureMicPermissionThen(action: () -> Unit) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) {
            action()
        } else {
            pendingVoiceAction = action
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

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
        animationSpec = infiniteRepeatable(tween(3200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "breath"
    )
    val haloSpin by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(26000, easing = LinearEasing), RepeatMode.Restart),
        label = "halo_spin"
    )
    val eqPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 6.28318f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Restart),
        label = "eq_phase"
    )

    val mouthOpen = state.avatarMouthOpen
    val isSpeaking = state.avatarSpeaking
    val stageColor = if (state.avatarNsfwMode) NeonRose else NeonEmerald
    val activeEmotes = if (state.avatarNsfwMode) fullRangeEmotes else coreEmotes
    val breathAmount = if (state.avatarBreathingEnabled) breath else 0f

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(OledPureBlack)
    ) {
        if (loadedModelUri != null && filamentError == null) {
            FilamentModelViewport(
                modelUri = loadedModelUri!!,
                onError = { filamentError = it },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            if (state.avatarShowHalo) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cx = size.width / 2f
                    val cy = size.height * 0.42f
                    val speakBoost = mouthOpen * 0.22f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                stageColor.copy(alpha = (0.24f + 0.08f * breathAmount + speakBoost).coerceAtMost(0.65f)),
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
                            colors = listOf(NeonCrimson.copy(alpha = 0.12f + 0.05f * (1f - breathAmount)), Color.Transparent),
                            center = Offset(cx - size.width * 0.2f, cy - size.height * 0.16f),
                            radius = size.width * 0.48f
                        ),
                        radius = size.width * 0.48f,
                        center = Offset(cx - size.width * 0.2f, cy - size.height * 0.16f),
                        blendMode = BlendMode.Screen
                    )
                    rotate(degrees = haloSpin, pivot = Offset(cx, cy)) {
                        drawCircle(
                            color = stageColor.copy(alpha = 0.30f + mouthOpen * 0.38f),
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
            }

            if (useIconPortrait) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 66.dp, bottom = 212.dp, start = 8.dp, end = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val squareSide = min(maxWidth.value, maxHeight.value).dp
                    Box(
                        modifier = Modifier
                            .size(squareSide)
                            .graphicsLayer {
                                val s = 1.0f + breathAmount * 0.018f + mouthOpen * 0.012f
                                scaleX = s
                                scaleY = s
                                translationY = -breathAmount * 8f - mouthOpen * 3f
                            }
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_kizuna_bust),
                            contentDescription = "KIZUNA talking portrait avatar",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                        LipSyncMouthOverlay(mouthOpen = mouthOpen, modifier = Modifier.fillMaxSize())
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 64.dp, bottom = 196.dp),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_kizuna_full),
                        contentDescription = "KIZUNA full-body fallback avatar",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val scale = 1.0f + breathAmount * 0.02f + mouthOpen * 0.01f
                                scaleX = scale
                                scaleY = scale
                                translationY = -breathAmount * 8f
                            }
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(250.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Transparent,
                            0.55f to OledPureBlack.copy(alpha = 0.80f),
                            1.0f to OledPureBlack.copy(alpha = 0.99f)
                        )
                    )
            )
        }

        // Top Bar with Load 3D + Avatar Settings gear icon
        KizunaTopBar(
            title = "AVATAR",
            subtitle = when {
                isSpeaking -> "SPEAKING • LIP-SYNC ACTIVE"
                state.avatarOpenConvoActive -> "OPEN CONVO LIVE • ${state.avatarEmotion.uppercase()}"
                state.avatarPttActive -> "LISTENING • PUSH-TO-TALK"
                else -> "${state.avatarPersonality.uppercase()} • ${state.avatarEmotion.uppercase()}"
            },
            onHomeClick = onHomeClick,
            trailingActions = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IconButton(
                        onClick = { modelPicker.launch(arrayOf("*/*")) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("avatar_load_vrm_button")
                            .clip(CircleShape)
                            .background(NeonEmerald.copy(alpha = 0.16f))
                            .border(1.dp, NeonEmerald.copy(alpha = 0.6f), CircleShape)
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = "Load VRM or GLB avatar", tint = NeonEmerald)
                    }
                    IconButton(
                        onClick = { settingsSheetOpen = true },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("avatar_settings_button")
                            .clip(CircleShape)
                            .background(accent.primary.copy(alpha = 0.16f))
                            .border(1.dp, accent.primary.copy(alpha = 0.65f), CircleShape)
                    ) {
                        Icon(Icons.Rounded.Settings, contentDescription = "Open avatar settings", tint = accent.primary)
                    }
                }
            },
            modifier = Modifier.align(Alignment.TopCenter)
        )

        // Bottom Frosted Dock: Status/EQ -> Model + NSFW Pills -> Emotions + PTT Mic + Open Convo
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // 1. Live Status + Equalizer
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    NeonPillBadge(
                        text = if (isSpeaking) "LIP-SYNC ${(mouthOpen * 100).toInt()}%"
                        else if (loadedModelUri != null && filamentError == null) "FILAMENT 3D"
                        else "144Hz • ${state.avatarEmotion.uppercase()}",
                        color = stageColor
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
                            Text(if (useIconPortrait) "ICON" else "FULL", style = MaterialTheme.typography.labelSmall, color = accent.primary)
                        }
                    }
                }
                if (state.avatarShowEqualizer) {
                    Canvas(modifier = Modifier.width(68.dp).height(20.dp)) {
                        val bars = 8
                        val gap = 4.dp.toPx()
                        val bw = (size.width - gap * (bars - 1)) / bars
                        val active = isSpeaking || state.avatarOpenConvoActive || state.avatarPttActive
                        for (i in 0 until bars) {
                            val amp = if (isSpeaking) {
                                0.22f + 0.78f * mouthOpen * (0.45f + 0.55f * abs(sin(eqPhase * 1.4f + i * 0.85f)))
                            } else if (state.avatarOpenConvoActive || state.avatarPttActive) {
                                0.24f + 0.62f * abs(sin(eqPhase + i * 0.7f))
                            } else {
                                0.14f + 0.18f * abs(sin(eqPhase * 0.5f + i * 0.6f))
                            }
                            val h = size.height * amp.coerceIn(0.12f, 1f)
                            drawRoundRect(
                                color = if (active) stageColor else accent.primary.copy(alpha = 0.75f),
                                topLeft = Offset(i * (bw + gap), (size.height - h) / 2f),
                                size = Size(bw, h),
                                cornerRadius = CornerRadius(4f, 4f)
                            )
                        }
                    }
                }
            }

            if (filamentError != null) {
                Text("3D loader notice: $filamentError (using icon fallback)", style = MaterialTheme.typography.labelSmall, color = OledTextSecondary)
            }

            // 2. Active AI Model Pill (matching ChatScreen) + NSFW Full-Range Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FrostedNeonCard(
                    modifier = Modifier
                        .weight(1.45f)
                        .height(44.dp)
                        .testTag("avatar_model_pill"),
                    borderColor = accent.primary.copy(alpha = 0.55f),
                    fillColor = OledGlassFillElevated,
                    tintColor = accent.primary,
                    tintStrength = 0.14f,
                    shape = RoundedCornerShape(50),
                    onClick = { modelSheetOpen = true }
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Filled.SmartToy, contentDescription = "Active AI model", tint = accent.primary, modifier = Modifier.size(16.dp))
                            Text(
                                text = state.selectedChatModelLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = OledTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Choose AI model", tint = accent.primary, modifier = Modifier.size(18.dp))
                    }
                }

                FrostedNeonCard(
                    modifier = Modifier
                        .weight(0.72f)
                        .height(44.dp)
                        .testTag("avatar_nsfw_toggle"),
                    borderColor = if (state.avatarNsfwMode) NeonRose else Color(0x45FFFFFF),
                    fillColor = if (state.avatarNsfwMode) NeonRose.copy(alpha = 0.24f) else OledGlassFillElevated,
                    tintColor = if (state.avatarNsfwMode) NeonRose else accent.primary,
                    tintStrength = if (state.avatarNsfwMode) 0.20f else 0.08f,
                    shape = RoundedCornerShape(50),
                    onClick = onToggleNsfwMode
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LocalFireDepartment,
                            contentDescription = "Toggle NSFW full-range emotions & personalities",
                            tint = if (state.avatarNsfwMode) NeonRose else OledTextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = if (state.avatarNsfwMode) "NSFW ON" else "NSFW",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (state.avatarNsfwMode) NeonRose else OledTextPrimary,
                            maxLines = 1
                        )
                    }
                }
            }

            // 3. Frosted Emotion & Dual Voice Control Dock
            FrostedNeonCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = stageColor.copy(alpha = 0.72f),
                tintColor = stageColor,
                tintStrength = 0.16f
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    // Scrollable Emotion Chips (4 standard, 12 in NSFW / Full-Range mode)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        activeEmotes.forEach { emote ->
                            val selected = emote == state.avatarEmotion
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) stageColor.copy(alpha = 0.28f) else Color(0x18FFFFFF))
                                    .border(1.dp, if (selected) stageColor else Color(0x30FFFFFF), RoundedCornerShape(10.dp))
                                    .clickable { onSelectEmotion(emote) }
                                    .padding(horizontal = 11.dp, vertical = 8.dp)
                                    .testTag("avatar_emote_${emote.lowercase()}")
                            ) {
                                Text(
                                    text = emote,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal),
                                    color = if (selected) stageColor else OledTextPrimary,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    // Voice Row: Status + Test Lip-Sync + Push-to-Talk Mic + Open Convo
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = state.avatarStatusLine,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (state.avatarOpenConvoActive || state.avatarPttActive) stageColor else OledTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Hold Mic • Tap Open Convo",
                                style = MaterialTheme.typography.labelSmall,
                                color = OledTextSecondary.copy(alpha = 0.72f),
                                maxLines = 1
                            )
                        }

                        // Compact Lip-Sync Test Speaker
                        IconButton(
                            onClick = { if (isSpeaking) onStopLipSync() else onTestLipSync() },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("avatar_test_lipsync_button")
                                .clip(CircleShape)
                                .background(if (isSpeaking) stageColor.copy(alpha = 0.28f) else accent.primary.copy(alpha = 0.14f))
                                .border(1.2.dp, if (isSpeaking) stageColor else accent.primary, CircleShape)
                        ) {
                            Icon(
                                imageVector = if (isSpeaking) Icons.Rounded.Stop else Icons.Rounded.RecordVoiceOver,
                                contentDescription = if (isSpeaking) "Stop lip-sync test" else "Test voice lip-sync",
                                tint = if (isSpeaking) stageColor else accent.primary
                            )
                        }

                        // Push-to-Talk Mic (Press & Hold to Speak)
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(if (state.avatarPttActive) OledDangerRed.copy(alpha = 0.34f) else NeonEmerald.copy(alpha = 0.18f))
                                .border(1.4.dp, if (state.avatarPttActive) OledDangerRed else NeonEmerald, CircleShape)
                                .pointerInput(speechAvailable) {
                                    awaitEachGesture {
                                        awaitFirstDown(requireUnconsumed = false)
                                        ensureMicPermissionThen {
                                            onSetPttActive(true)
                                            if (speechAvailable) {
                                                startSpeechListen()
                                            } else {
                                                onStatusChange("PTT capturing RMS (no speech service)")
                                            }
                                        }
                                        waitForUpOrCancellation()
                                        if (speechAvailable) {
                                            stopSpeechListen()
                                        }
                                        onSetPttActive(false)
                                    }
                                }
                                .testTag("avatar_ptt_mic_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Mic,
                                contentDescription = "Hold to talk (push-to-talk microphone)",
                                tint = if (state.avatarPttActive) OledDangerRed else NeonEmerald
                            )
                        }

                        // Open Convo (Back-and-Forth Continuous Duplex)
                        Row(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(50))
                                .background(if (state.avatarOpenConvoActive) stageColor.copy(alpha = 0.28f) else accent.secondary.copy(alpha = 0.16f))
                                .border(1.4.dp, if (state.avatarOpenConvoActive) stageColor else accent.secondary, RoundedCornerShape(50))
                                .clickable {
                                    if (state.avatarOpenConvoActive) {
                                        stopSpeechListen()
                                        onToggleOpenConvo()
                                    } else {
                                        ensureMicPermissionThen {
                                            onToggleOpenConvo()
                                            if (speechAvailable) {
                                                startSpeechListen()
                                            } else {
                                                onStatusChange("Open convo RMS live (no speech service)")
                                            }
                                        }
                                    }
                                }
                                .padding(horizontal = 12.dp)
                                .testTag("avatar_open_convo_button"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = if (state.avatarOpenConvoActive) Icons.Rounded.Stop else Icons.Rounded.GraphicEq,
                                contentDescription = "Toggle open back-and-forth voice conversation",
                                tint = if (state.avatarOpenConvoActive) stageColor else accent.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (state.avatarOpenConvoActive) "LIVE" else "CONVO",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (state.avatarOpenConvoActive) stageColor else accent.secondary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }

    if (modelSheetOpen) {
        ModelSelectorSheet(
            modelCatalog = modelCatalog,
            selectedModelId = state.selectedChatModelId,
            onSelectModel = onSelectModel,
            onOpenApiModels = onOpenApiModels,
            onDismiss = { modelSheetOpen = false }
        )
    }

    if (settingsSheetOpen) {
        AvatarSettingsSheet(
            state = state,
            useIconPortrait = useIconPortrait,
            hasLoadedModel = loadedModelUri != null && filamentError == null,
            onToggleViewMode = { icon ->
                useIconPortrait = icon
                if (loadedModelUri != null) {
                    loadedModelUri = null
                    filamentError = null
                }
            },
            onPickModel = {
                settingsSheetOpen = false
                modelPicker.launch(arrayOf("*/*"))
            },
            onClearModel = {
                loadedModelUri = null
                filamentError = null
            },
            onSelectPersonality = onSelectPersonality,
            onToggleNsfwMode = onToggleNsfwMode,
            onUnfilteredChange = onUnfilteredChange,
            onToggleAutoSpeak = onToggleAutoSpeak,
            onVoicePitchChange = onVoicePitchChange,
            onVoiceRateChange = onVoiceRateChange,
            onLipSyncSensitivityChange = onLipSyncSensitivityChange,
            onToggleShowHalo = onToggleShowHalo,
            onToggleShowEqualizer = onToggleShowEqualizer,
            onToggleBreathing = onToggleBreathing,
            onToggleKeepAwake = onToggleKeepAwake,
            onSoulAxisChange = onSoulAxisChange,
            onTestLipSync = onTestLipSync,
            onStopLipSync = onStopLipSync,
            onDismiss = { settingsSheetOpen = false }
        )
    }
}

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
            drawPath(
                path = mouthPath,
                brush = Brush.verticalGradient(listOf(Color(0xFF230C12), Color(0xFF421520)), topY, botY)
            )
            clipPath(mouthPath) {
                drawOval(
                    brush = Brush.verticalGradient(listOf(Color(0xFFD66A7B), Color(0xFF9E3F50)), cy + mh * 0.22f, botY + mh * 0.2f),
                    topLeft = Offset(cx - mw * 0.34f, cy + mh * 0.28f),
                    size = Size(mw * 0.68f, mh * 0.72f)
                )
                drawRect(
                    color = Color(0xFFF6F0F2).copy(alpha = 0.90f),
                    topLeft = Offset(cx - mw * 0.36f, topY - mh * 0.06f),
                    size = Size(mw * 0.72f, mh * 0.26f)
                )
            }
            drawPath(path = mouthPath, color = Color(0xFF3A1A22).copy(alpha = 0.88f), style = Stroke(width = 1.6f))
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
                viewerRef?.let { mv -> runCatching { mv.render(frameTimeNanos) } }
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
                        val buf = ByteBuffer.allocateDirect(bytes.size).apply { put(bytes); rewind() }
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
                }.onFailure { onError(it.message ?: "EGL/Filament unavailable") }
            }
        }
    )
}
