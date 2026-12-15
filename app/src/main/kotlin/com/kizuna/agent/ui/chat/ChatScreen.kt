package com.kizuna.agent.ui.chat

import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.kizuna.agent.state.ChatMessage
import com.kizuna.agent.state.ChatModelChoice
import com.kizuna.agent.state.KizunaRoute
import com.kizuna.agent.state.KizunaUiState
import com.kizuna.agent.state.ModelBucket
import com.kizuna.agent.state.ReasoningEffort
import com.kizuna.agent.ui.theme.FrostedNeonCard
import com.kizuna.agent.ui.theme.KizunaOledBackdrop
import com.kizuna.agent.ui.theme.KizunaTopBar
import com.kizuna.agent.ui.theme.LocalKizunaAccent
import com.kizuna.agent.ui.theme.NeonAmber
import com.kizuna.agent.ui.theme.NeonCyan
import com.kizuna.agent.ui.theme.NeonEmerald
import com.kizuna.agent.ui.theme.NeonPillBadge
import com.kizuna.agent.ui.theme.NeonRose
import com.kizuna.agent.ui.theme.OledDangerRed
import com.kizuna.agent.ui.theme.OledGlassFillElevated
import com.kizuna.agent.ui.theme.OledPureBlack
import com.kizuna.agent.ui.theme.OledTextPrimary
import com.kizuna.agent.ui.theme.OledTextSecondary
import kotlin.math.roundToInt
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val starterPrompts = listOf(
    "Audit C++ lock-free ring buffer",
    "Verify ARM64 NEON dot-product math",
    "Inspect ELF header & section entropy",
    "Plan Godot 4 headless export check"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    state: KizunaUiState,
    modelCatalog: List<ChatModelChoice>,
    onSelectModel: (ChatModelChoice) -> Unit,
    onSelectReasoning: (ReasoningEffort) -> Unit,
    onSend: (String) -> Unit,
    onToggleMic: () -> Unit,
    onNavigate: (KizunaRoute) -> Unit,
    onHomeClick: () -> Unit
) {
    val context = LocalContext.current
    val accent = LocalKizunaAccent.current
    var draft by remember { mutableStateOf("") }
    var actionTrayOpen by remember { mutableStateOf(false) }
    var scratchpadOpen by remember { mutableStateOf(false) }
    var modelSheetOpen by remember { mutableStateOf(false) }
    var reasoningSheetOpen by remember { mutableStateOf(false) }
    var attachedNote by remember { mutableStateOf<String?>(null) }
    var attachedFileContent by remember { mutableStateOf<String?>(null) }

    val listState = rememberLazyListState()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val modelSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val reasoningSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            attachedNote = "Vision frame queued: ${uri.lastPathSegment ?: "image"}"
            attachedFileContent = null
            actionTrayOpen = false
        }
    }

    val documentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            var displayName = uri.lastPathSegment ?: "file"
            var sizeBytes = -1L
            runCatching {
                context.contentResolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (nameIdx >= 0) {
                            displayName = cursor.getString(nameIdx) ?: displayName
                        }
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                            sizeBytes = cursor.getLong(sizeIdx)
                        }
                    }
                }
            }
            val sizeLabel = when {
                sizeBytes >= 1024L * 1024L -> String.format(Locale.US, " (%.1f MB)", sizeBytes / (1024f * 1024f))
                sizeBytes >= 1024L -> "${sizeBytes / 1024L} KB"
                sizeBytes > 0L -> "$sizeBytes B"
                else -> ""
            }
            val ext = displayName.substringAfterLast('.', "").lowercase(Locale.US)
            val textExts = setOf(
                "txt", "md", "json", "kt", "java", "cpp", "h", "hpp", "c", "rs",
                "py", "js", "ts", "xml", "gradle", "kts", "gd", "gbnf", "csv",
                "yaml", "yml", "toml", "sh", "log", "ini", "cfg", "html", "css", "sql"
            )
            val snippet = if (ext in textExts) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        val buf = ByteArray(20480)
                        val read = stream.read(buf)
                        if (read > 0) String(buf, 0, read, Charsets.UTF_8) else null
                    }
                }.getOrNull()
            } else null

            attachedNote = "File: $displayName${if (sizeLabel.isNotBlank()) " · $sizeLabel" else ""}"
            attachedFileContent = snippet
            actionTrayOpen = false
        }
    }

    LaunchedEffect(state.chatMessages.size) {
        if (state.chatMessages.isNotEmpty()) {
            listState.animateScrollToItem(state.chatMessages.size - 1)
        }
    }

    val micPulse = if (state.duplexMicLocked) {
        val inf = rememberInfiniteTransition(label = "mic_pulse")
        inf.animateFloat(
            initialValue = 0.45f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(850, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "alpha"
        ).value
    } else 0f

    KizunaOledBackdrop(ambientIntensity = 0.12f) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .navigationBarsPadding()
        ) {
            KizunaTopBar(
                title = "KIZUNA",
                subtitle = if (state.duplexMicLocked) "DUPLEX MIC LIVE • ${state.telemetry.mood}" else "${state.telemetry.archetype} • n_ctx ${state.telemetry.activeNCtx}",
                onHomeClick = onHomeClick,
                trailingActions = {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .border(
                                width = if (state.avatarSpeaking) 2.dp else 1.2.dp,
                                color = if (state.avatarSpeaking) NeonEmerald else NeonEmerald.copy(alpha = 0.55f),
                                shape = CircleShape
                            )
                            .background(Color(0xFF000000))
                            .clickable { onNavigate(KizunaRoute.AVATAR) }
                            .testTag("chat_avatar_icon_button")
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_kizuna_bust),
                            contentDescription = "Open talking avatar stage",
                            contentScale = ContentScale.Crop,
                            alignment = Alignment.TopCenter,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    IconButton(
                        onClick = { scratchpadOpen = true },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("chat_scratchpad_button")
                            .clip(CircleShape)
                            .background(accent.primary.copy(alpha = 0.10f))
                            .border(1.dp, accent.primary.copy(alpha = 0.4f), CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Storage,
                            contentDescription = "Open BLAKE3 Scratchpad",
                            tint = accent.primary
                        )
                    }
                }
            )

            // Pure black message log
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                if (state.chatMessages.isEmpty()) {
                    EmptyChatState(
                        onPromptSelected = { prompt ->
                            onSend(prompt)
                        }
                    )
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 14.dp),
                        contentPadding = PaddingValues(vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(state.chatMessages, key = { it.id }) { msg ->
                            ChatBubble(
                                msg = msg,
                                showBadge = state.showModeBadges,
                                compact = state.compactChatMode
                            )
                        }
                        if (state.chatGenerating) {
                            item {
                                Row(
                                    modifier = Modifier.padding(start = 6.dp, top = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = accent.primary
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Synthesizing on Cores 4–7…",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = accent.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Optional attached vision/file badge
            AnimatedVisibility(visible = attachedNote != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    NeonPillBadge(
                        text = attachedNote.orEmpty(),
                        color = if (attachedFileContent != null) NeonEmerald else accent.secondary,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    IconButton(
                        onClick = {
                            attachedNote = null
                            attachedFileContent = null
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Remove attachment",
                            tint = OledTextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // Expandable '+' Action Tray
            AnimatedVisibility(visible = actionTrayOpen) {
                FrostedNeonCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    borderColor = accent.secondary.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        ActionTrayChip(Icons.Filled.Image, "Vision", Modifier.weight(1f), "chat_attach_image_button") {
                            photoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                        ActionTrayChip(Icons.Filled.AttachFile, "File", Modifier.weight(1f), "chat_attach_file_button") {
                            documentPicker.launch(arrayOf("*/*"))
                        }
                        ActionTrayChip(Icons.Filled.Face, "Avatar", Modifier.weight(1f), "chat_tray_avatar_button") {
                            actionTrayOpen = false
                            onNavigate(KizunaRoute.AVATAR)
                        }
                        ActionTrayChip(Icons.Filled.Science, "Lab", Modifier.weight(1f), "chat_tray_lab_button") {
                            actionTrayOpen = false
                            onNavigate(KizunaRoute.SENSES_LAB)
                        }
                        ActionTrayChip(Icons.Filled.Bedtime, "Sleep", Modifier.weight(1f), "chat_tray_sleep_button") {
                            actionTrayOpen = false
                            onNavigate(KizunaRoute.SLEEP)
                        }
                    }
                }
            }

            // Two Frosted Glass Selector Pills directly above the chat box (matching chat box glass & color)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 0.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FrostedNeonCard(
                    modifier = Modifier
                        .weight(1.35f)
                        .height(42.dp)
                        .testTag("chat_model_pill"),
                    borderColor = accent.primary.copy(alpha = 0.55f),
                    fillColor = OledGlassFillElevated,
                    tintColor = accent.primary,
                    tintStrength = 0.14f,
                    shape = RoundedCornerShape(50),
                    onClick = { modelSheetOpen = true }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SmartToy,
                                contentDescription = "Active AI model",
                                tint = accent.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = state.selectedChatModelLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = OledTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.Filled.KeyboardArrowDown,
                            contentDescription = "Choose AI model",
                            tint = accent.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                FrostedNeonCard(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .testTag("chat_reasoning_pill"),
                    borderColor = accent.primary.copy(alpha = 0.55f),
                    fillColor = OledGlassFillElevated,
                    tintColor = accent.primary,
                    tintStrength = 0.14f,
                    shape = RoundedCornerShape(50),
                    onClick = { reasoningSheetOpen = true }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Psychology,
                                contentDescription = "Reasoning effort",
                                tint = accent.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = state.reasoningEffort.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = OledTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.Filled.KeyboardArrowDown,
                            contentDescription = "Adjust reasoning level",
                            tint = accent.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Frosted Input Dock
            FrostedNeonCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                borderColor = if (state.duplexMicLocked) OledDangerRed.copy(alpha = micPulse) else accent.primary.copy(alpha = 0.55f),
                fillColor = OledGlassFillElevated,
                shape = RoundedCornerShape(24.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { actionTrayOpen = !actionTrayOpen },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("chat_plus_button")
                    ) {
                        Icon(
                            imageVector = if (actionTrayOpen) Icons.Filled.Close else Icons.Filled.Add,
                            contentDescription = "Toggle action tray",
                            tint = accent.primary
                        )
                    }

                    TextField(
                        value = draft,
                        onValueChange = { draft = it },
                        placeholder = {
                            Text(
                                "Message KIZUNA…",
                                color = OledTextSecondary,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("chat_input_field"),
                        maxLines = 4,
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            cursorColor = accent.primary,
                            focusedTextColor = OledTextPrimary,
                            unfocusedTextColor = OledTextPrimary
                        )
                    )

                    IconButton(
                        onClick = onToggleMic,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("chat_duplex_mic_button")
                            .clip(CircleShape)
                            .background(
                                if (state.duplexMicLocked) OledDangerRed.copy(alpha = 0.24f)
                                else Color.Transparent
                            )
                    ) {
                        Icon(
                            imageVector = if (state.duplexMicLocked) Icons.Filled.Mic else Icons.Filled.MicOff,
                            contentDescription = if (state.duplexMicLocked) "Unlock duplex microphone" else "Lock duplex microphone",
                            tint = if (state.duplexMicLocked) OledDangerRed else OledTextSecondary
                        )
                    }

                    val canSend = draft.isNotBlank() || attachedNote != null
                    IconButton(
                        onClick = {
                            val payload = buildString {
                                if (attachedNote != null) {
                                    append("[$attachedNote]\n")
                                }
                                if (!attachedFileContent.isNullOrBlank()) {
                                    append("```text\n")
                                    append(attachedFileContent)
                                    append("\n```\n")
                                }
                                append(draft)
                            }.trim()
                            if (payload.isNotBlank()) {
                                onSend(payload)
                                draft = ""
                                attachedNote = null
                                attachedFileContent = null
                            }
                        },
                        enabled = !state.chatGenerating && canSend,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("chat_send_button")
                            .clip(CircleShape)
                            .background(accent.primary.copy(alpha = if (canSend) 0.92f else 0.18f))
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Send message",
                            tint = if (canSend) OledPureBlack else accent.primary
                        )
                    }
                }
            }
        }
    }

    if (scratchpadOpen) {
        ModalBottomSheet(
            onDismissRequest = { scratchpadOpen = false },
            sheetState = sheetState,
            containerColor = Color(0xFF0A0E14),
            contentColor = OledTextPrimary
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Text(
                    text = "BLAKE3 Blackboard Scratchpad",
                    style = MaterialTheme.typography.headlineSmall,
                    color = accent.primary
                )
                Text(
                    text = "Delta-only shared state bus for sequential 1→2→3→4 swarm execution.",
                    style = MaterialTheme.typography.bodySmall,
                    color = OledTextSecondary
                )
                Spacer(modifier = Modifier.height(12.dp))
                FrostedNeonCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp),
                    borderColor = accent.primary.copy(alpha = 0.4f)
                ) {
                    Text(
                        text = state.scratchpadJson.ifBlank { "[]" },
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = OledTextPrimary,
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(14.dp)
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (modelSheetOpen) {
        ModalBottomSheet(
            onDismissRequest = { modelSheetOpen = false },
            sheetState = modelSheetState,
            containerColor = Color(0xFF0A0E14),
            contentColor = OledTextPrimary
        ) {
            val sections = listOf(
                ModelBucket.ONLINE to NeonCyan,
                ModelBucket.OFFLINE to NeonEmerald,
                ModelBucket.UNCENSORED_ONLINE to NeonRose,
                ModelBucket.UNCENSORED_OFFLINE to NeonAmber
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "SELECT AI MODEL",
                        style = MaterialTheme.typography.headlineSmall,
                        color = accent.primary
                    )
                    OutlinedButton(
                        onClick = {
                            modelSheetOpen = false
                            onNavigate(KizunaRoute.API_MODELS)
                        },
                        modifier = Modifier.height(40.dp)
                    ) {
                        Text("API Models", style = MaterialTheme.typography.labelSmall, color = accent.primary)
                    }
                }

                sections.forEach { (bucket, color) ->
                    val items = modelCatalog.filter { it.bucket == bucket }
                    if (items.isNotEmpty() || bucket == ModelBucket.ONLINE) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            NeonPillBadge(text = bucket.label.uppercase(), color = color)
                            if (items.isEmpty()) {
                                Text(
                                    text = "No connected online API models yet — add OpenRouter, Gemini, etc. in API Models.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = OledTextSecondary,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                                )
                            } else {
                                items.forEach { choice ->
                                    val selected = choice.id == state.selectedChatModelId
                                    FrostedNeonCard(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("model_choice_${choice.id}"),
                                        borderColor = if (selected) color else color.copy(alpha = 0.35f),
                                        fillColor = if (selected) color.copy(alpha = 0.16f) else OledGlassFillElevated,
                                        shape = RoundedCornerShape(14.dp),
                                        onClick = {
                                            onSelectModel(choice)
                                            modelSheetOpen = false
                                        }
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp, vertical = 12.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = choice.name,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = OledTextPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = choice.detail,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = OledTextSecondary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            if (selected) {
                                                NeonPillBadge(text = "ACTIVE", color = color)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
            }
        }
    }

    if (reasoningSheetOpen) {
        ModalBottomSheet(
            onDismissRequest = { reasoningSheetOpen = false },
            sheetState = reasoningSheetState,
            containerColor = Color(0xFF0A0E14),
            contentColor = OledTextPrimary
        ) {
            val efforts = ReasoningEffort.entries
            val currentIdx = efforts.indexOf(state.reasoningEffort).coerceAtLeast(0)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "REASONING DEPTH",
                        style = MaterialTheme.typography.headlineSmall,
                        color = accent.primary
                    )
                    NeonPillBadge(
                        text = "${state.reasoningEffort.label.uppercase()} • ${state.reasoningEffort.tokenLimit} TOK",
                        color = accent.primary
                    )
                }
                Text(
                    text = "Adjust how hard KIZUNA thinks before answering — higher levels enable multi-step S2·ECC checks.",
                    style = MaterialTheme.typography.bodySmall,
                    color = OledTextSecondary
                )

                Slider(
                    value = currentIdx.toFloat(),
                    onValueChange = { idx ->
                        val next = efforts[idx.roundToInt().coerceIn(0, efforts.lastIndex)]
                        onSelectReasoning(next)
                    },
                    valueRange = 0f..efforts.lastIndex.toFloat(),
                    steps = efforts.size - 2,
                    colors = SliderDefaults.colors(
                        thumbColor = accent.primary,
                        activeTrackColor = accent.primary,
                        inactiveTrackColor = Color(0x33FFFFFF)
                    ),
                    modifier = Modifier.testTag("reasoning_effort_slider")
                )

                efforts.forEach { eff ->
                    val selected = eff == state.reasoningEffort
                    FrostedNeonCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("reasoning_option_${eff.name.lowercase()}"),
                        borderColor = if (selected) accent.primary else accent.primary.copy(alpha = 0.28f),
                        fillColor = if (selected) accent.primary.copy(alpha = 0.16f) else OledGlassFillElevated,
                        shape = RoundedCornerShape(14.dp),
                        onClick = {
                            onSelectReasoning(eff)
                            reasoningSheetOpen = false
                        }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(eff.label, style = MaterialTheme.typography.titleMedium, color = OledTextPrimary)
                                Text(eff.description, style = MaterialTheme.typography.bodySmall, color = OledTextSecondary)
                            }
                            Text(
                                text = "${eff.tokenLimit} tok",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) accent.primary else OledTextSecondary
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
            }
        }
    }
}

@Composable
private fun EmptyChatState(onPromptSelected: (String) -> Unit) {
    val accent = LocalKizunaAccent.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        NeonPillBadge(text = "S1 FAST • S2 ECC VERIFY", color = accent.primary)
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "What are we building?",
            style = MaterialTheme.typography.headlineSmall,
            color = OledTextPrimary
        )
        Text(
            text = "Start typing or lock the duplex mic for hands-free voice turns.",
            style = MaterialTheme.typography.bodySmall,
            color = OledTextSecondary
        )
        Spacer(modifier = Modifier.height(20.dp))
        Column(
            modifier = Modifier.widthIn(max = 420.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            starterPrompts.forEach { prompt ->
                FrostedNeonCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("chat_prompt_chip"),
                    borderColor = accent.primary.copy(alpha = 0.35f),
                    shape = RoundedCornerShape(14.dp),
                    onClick = { onPromptSelected(prompt) }
                ) {
                    Text(
                        text = prompt,
                        style = MaterialTheme.typography.bodyMedium,
                        color = OledTextPrimary,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatBubble(
    msg: ChatMessage,
    showBadge: Boolean = true,
    compact: Boolean = false
) {
    val accent = LocalKizunaAccent.current
    val isUser = msg.role == "user"
    val timeLabel = remember(msg.timestampMs) {
        SimpleDateFormat("HH:mm", Locale.US).format(Date(msg.timestampMs))
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        FrostedNeonCard(
            modifier = Modifier.widthIn(max = 310.dp),
            borderColor = if (isUser) accent.primary.copy(alpha = 0.72f) else accent.secondary.copy(alpha = 0.42f),
            fillColor = if (isUser) accent.primary.copy(alpha = 0.14f) else OledGlassFillElevated,
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isUser) 18.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 18.dp
            )
        ) {
            Column(
                modifier = Modifier.padding(
                    horizontal = if (compact) 11.dp else 14.dp,
                    vertical = if (compact) 7.dp else 10.dp
                )
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isUser) "YOU" else "KIZUNA",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (isUser) accent.primary else accent.secondary
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = if (showBadge) "${msg.modeBadge} · $timeLabel" else timeLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                        color = OledTextSecondary
                    )
                }
                Spacer(modifier = Modifier.height(if (compact) 2.dp else 4.dp))
                Text(
                    text = msg.text,
                    style = if (compact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
                    color = OledTextPrimary
                )
            }
        }
    }
}

@Composable
private fun ActionTrayChip(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    testTag: String = "",
    onClick: () -> Unit
) {
    val accent = LocalKizunaAccent.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 6.dp)
            .then(if (testTag.isNotBlank()) Modifier.testTag(testTag) else Modifier),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = accent.primary,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = OledTextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
