package com.kizuna.agent.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kizuna.agent.state.BotConfig
import com.kizuna.agent.state.KizunaUiState
import com.kizuna.agent.ui.theme.FrostedNeonCard
import com.kizuna.agent.ui.theme.KizunaDisplayFont
import com.kizuna.agent.ui.theme.KizunaOledBackdrop
import com.kizuna.agent.ui.theme.KizunaTopBar
import com.kizuna.agent.ui.theme.NeonCyan
import com.kizuna.agent.ui.theme.NeonEmerald
import com.kizuna.agent.ui.theme.NeonOrange
import com.kizuna.agent.ui.theme.NeonPillBadge
import com.kizuna.agent.ui.theme.OledDangerRed
import com.kizuna.agent.ui.theme.OledPureBlack
import com.kizuna.agent.ui.theme.OledTextPrimary
import com.kizuna.agent.ui.theme.OledTextSecondary

private val botPersonalities = listOf(
    "Cold Operator",
    "Analytical",
    "Witty",
    "Concise",
    "After-Hours"
)

@Composable
fun BotCreatorScreen(
    state: KizunaUiState,
    onCreateBot: (name: String, role: String, modelOrAlias: String, isOnline: Boolean, personality: String, systemPrompt: String) -> Unit,
    onSelectActiveBot: (String) -> Unit,
    onUseInChat: (String) -> Unit,
    onToggleBot: (String) -> Unit,
    onDeleteBot: (String) -> Unit,
    onHomeClick: () -> Unit
) {
    var showBuilder by remember { mutableStateOf(true) }
    var botName by remember { mutableStateOf("") }
    var botRole by remember { mutableStateOf("") }
    var botModel by remember { mutableStateOf("Gemma-4-E4B-Q4_K_M.gguf") }
    var botOnline by remember { mutableStateOf(false) }
    var selectedPersonality by remember { mutableStateOf("Cold Operator") }
    var systemPrompt by remember { mutableStateOf("") }

    val activeBot = remember(state.bots, state.activeBotId) {
        state.bots.firstOrNull { it.id == state.activeBotId } ?: state.bots.firstOrNull()
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = NeonOrange,
        unfocusedBorderColor = NeonOrange.copy(alpha = 0.35f),
        focusedLabelColor = NeonOrange,
        unfocusedLabelColor = OledTextSecondary,
        focusedTextColor = OledTextPrimary,
        unfocusedTextColor = OledTextPrimary,
        cursorColor = NeonOrange,
        focusedContainerColor = Color(0x660B111A),
        unfocusedContainerColor = Color(0x440B111A)
    )

    KizunaOledBackdrop(ambientIntensity = 0.22f, showSubtleGrid = true) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
        ) {
            KizunaTopBar(
                title = "BOT CREATOR",
                subtitle = "${state.bots.size} Bots • Active: ${activeBot?.name ?: "KIZUNA Core"}",
                onHomeClick = onHomeClick,
                trailingActions = {
                    IconButton(
                        onClick = { showBuilder = !showBuilder },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("bot_creator_toggle_builder")
                            .clip(CircleShape)
                            .background(NeonOrange.copy(alpha = 0.18f))
                            .border(1.dp, NeonOrange.copy(alpha = 0.65f), CircleShape)
                    ) {
                        Icon(
                            imageVector = if (showBuilder) Icons.Rounded.Close else Icons.Rounded.Add,
                            contentDescription = if (showBuilder) "Collapse bot builder" else "Open bot builder",
                            tint = NeonOrange
                        )
                    }
                }
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 620.dp)
                    .align(Alignment.CenterHorizontally)
                    .padding(horizontal = 14.dp),
                contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    AnimatedVisibility(visible = showBuilder) {
                        FrostedNeonCard(
                            modifier = Modifier.fillMaxWidth(),
                            borderColor = NeonOrange.copy(alpha = 0.78f),
                            tintColor = NeonOrange,
                            tintStrength = 0.16f,
                            shape = RoundedCornerShape(22.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(NeonOrange.copy(alpha = 0.22f))
                                            .border(1.dp, NeonOrange.copy(alpha = 0.7f), RoundedCornerShape(12.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.SmartToy,
                                            contentDescription = "New bot studio",
                                            tint = NeonOrange,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Column {
                                        Text(
                                            text = "BUILD NEW BOT",
                                            style = MaterialTheme.typography.titleMedium.copy(
                                                fontFamily = KizunaDisplayFont,
                                                letterSpacing = 1.6.sp
                                            ),
                                            color = OledTextPrimary
                                        )
                                        Text(
                                            text = "Customize persona, model backend & system rules",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = OledTextSecondary
                                        )
                                    }
                                }

                                OutlinedTextField(
                                    value = botName,
                                    onValueChange = { botName = it },
                                    label = { Text("Bot Name") },
                                    placeholder = { Text("e.g. Shader Architect") },
                                    singleLine = true,
                                    colors = fieldColors,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("bot_name_input")
                                )

                                OutlinedTextField(
                                    value = botRole,
                                    onValueChange = { botRole = it },
                                    label = { Text("Specialty / Role") },
                                    placeholder = { Text("e.g. Godot 4 GLSL & Optimization") },
                                    singleLine = true,
                                    colors = fieldColors,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("bot_role_input")
                                )

                                Text(
                                    text = "Personality",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = NeonOrange.copy(alpha = 0.92f)
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    botPersonalities.forEach { p ->
                                        val selected = p == selectedPersonality
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(50))
                                                .background(
                                                    if (selected) NeonOrange.copy(alpha = 0.28f)
                                                    else Color(0x33FFFFFF)
                                                )
                                                .border(
                                                    width = 1.dp,
                                                    color = if (selected) NeonOrange else Color(0x33FFFFFF),
                                                    shape = RoundedCornerShape(50)
                                                )
                                                .clickable { selectedPersonality = p }
                                                .padding(horizontal = 14.dp, vertical = 8.dp)
                                                .testTag("bot_personality_${p.lowercase().replace(" ", "_")}")
                                        ) {
                                            Text(
                                                text = p,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (selected) OledTextPrimary else OledTextSecondary
                                            )
                                        }
                                    }
                                }

                                // Backend mode switch: Local GGUF vs Online Vault API
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color(0x33000000))
                                        .border(1.dp, NeonOrange.copy(alpha = 0.28f), RoundedCornerShape(14.dp))
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (botOnline) Icons.Rounded.Cloud else Icons.Rounded.Memory,
                                            contentDescription = null,
                                            tint = if (botOnline) NeonCyan else NeonEmerald,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Column {
                                            Text(
                                                text = if (botOnline) "Online Brokered API (vault://)" else "Local On-Device GGUF",
                                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = OledTextPrimary
                                            )
                                            Text(
                                                text = if (botOnline) "Uses encrypted Vault alias" else "Runs offline on ARM64 cores",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = OledTextSecondary
                                            )
                                        }
                                    }
                                    Switch(
                                        checked = botOnline,
                                        onCheckedChange = { isCloud ->
                                            botOnline = isCloud
                                            botModel = if (isCloud) "vault://openai_key" else "Gemma-4-E4B-Q4_K_M.gguf"
                                        },
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = OledPureBlack,
                                            checkedTrackColor = NeonCyan,
                                            uncheckedThumbColor = OledTextPrimary,
                                            uncheckedTrackColor = NeonEmerald.copy(alpha = 0.35f)
                                        ),
                                        modifier = Modifier.testTag("bot_online_switch")
                                    )
                                }

                                OutlinedTextField(
                                    value = botModel,
                                    onValueChange = { botModel = it },
                                    label = { Text(if (botOnline) "Vault Secret Alias" else "Local Model File") },
                                    singleLine = true,
                                    colors = fieldColors,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("bot_model_input")
                                )

                                OutlinedTextField(
                                    value = systemPrompt,
                                    onValueChange = { systemPrompt = it },
                                    label = { Text("System Prompt / Rules") },
                                    placeholder = { Text("Define how this bot reasons, formats code, and responds…") },
                                    minLines = 3,
                                    maxLines = 5,
                                    colors = fieldColors,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("bot_system_prompt_input")
                                )

                                Button(
                                    onClick = {
                                        if (botName.isNotBlank()) {
                                            onCreateBot(
                                                botName,
                                                botRole,
                                                botModel,
                                                botOnline,
                                                selectedPersonality,
                                                systemPrompt
                                            )
                                            botName = ""
                                            botRole = ""
                                            systemPrompt = ""
                                        }
                                    },
                                    enabled = botName.isNotBlank(),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = NeonOrange,
                                        contentColor = OledPureBlack,
                                        disabledContainerColor = NeonOrange.copy(alpha = 0.28f),
                                        disabledContentColor = OledTextSecondary
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag("bot_create_submit_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "CREATE BOT",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontFamily = KizunaDisplayFont,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 1.5.sp
                                        )
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "YOUR BOTS",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = KizunaDisplayFont,
                                letterSpacing = 2.sp
                            ),
                            color = NeonOrange
                        )
                        NeonPillBadge(
                            text = "${state.bots.count { it.enabled }} ACTIVE",
                            color = NeonEmerald
                        )
                    }
                }

                items(state.bots, key = { it.id }) { bot ->
                    BotStudioCard(
                        bot = bot,
                        isActive = bot.id == state.activeBotId,
                        canDelete = bot.id != "orchestrator",
                        onToggle = { onToggleBot(bot.id) },
                        onActivate = { onSelectActiveBot(bot.id) },
                        onUseInChat = { onUseInChat(bot.id) },
                        onDelete = { onDeleteBot(bot.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun BotStudioCard(
    bot: BotConfig,
    isActive: Boolean,
    canDelete: Boolean,
    onToggle: () -> Unit,
    onActivate: () -> Unit,
    onUseInChat: () -> Unit,
    onDelete: () -> Unit
) {
    val cardTint = if (isActive) NeonEmerald else if (bot.isOnline) NeonCyan else NeonOrange
    FrostedNeonCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("bot_card_${bot.id}"),
        borderColor = cardTint.copy(alpha = if (isActive) 0.90f else 0.55f),
        tintColor = cardTint,
        tintStrength = if (isActive) 0.18f else 0.12f,
        shape = RoundedCornerShape(18.dp),
        onClick = onActivate
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(cardTint.copy(alpha = 0.22f))
                            .border(1.dp, cardTint.copy(alpha = 0.72f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (bot.isOnline) Icons.Rounded.Cloud else Icons.Rounded.SmartToy,
                            contentDescription = bot.name,
                            tint = cardTint,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = bot.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = OledTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = bot.role,
                            style = MaterialTheme.typography.bodySmall,
                            color = OledTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Switch(
                    checked = bot.enabled,
                    onCheckedChange = { onToggle() },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = OledPureBlack,
                        checkedTrackColor = cardTint,
                        uncheckedThumbColor = OledTextSecondary,
                        uncheckedTrackColor = Color(0x33FFFFFF)
                    ),
                    modifier = Modifier.testTag("bot_switch_${bot.id}")
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isActive) {
                    NeonPillBadge(text = "IN CHAT", color = NeonEmerald)
                }
                NeonPillBadge(text = bot.personality, color = cardTint)
                NeonPillBadge(
                    text = if (bot.isOnline) "CLOUD" else "LOCAL",
                    color = if (bot.isOnline) NeonCyan else NeonOrange
                )
            }

            Text(
                text = bot.modelOrAlias,
                style = MaterialTheme.typography.labelSmall,
                color = OledTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            if (bot.systemPrompt.isNotBlank()) {
                Text(
                    text = bot.systemPrompt,
                    style = MaterialTheme.typography.bodySmall,
                    color = OledTextPrimary.copy(alpha = 0.85f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(NeonEmerald.copy(alpha = if (isActive) 0.24f else 0.14f))
                        .border(1.dp, NeonEmerald.copy(alpha = 0.72f), RoundedCornerShape(12.dp))
                        .clickable(onClick = onUseInChat)
                        .testTag("bot_use_chat_${bot.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (isActive) Icons.Rounded.CheckCircle else Icons.Rounded.Forum,
                            contentDescription = "Use ${bot.name} in Chat",
                            tint = NeonEmerald,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isActive) "OPEN IN CHAT" else "USE IN CHAT",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = NeonEmerald
                        )
                    }
                }

                if (canDelete) {
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(OledDangerRed.copy(alpha = 0.14f))
                            .border(1.dp, OledDangerRed.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                            .testTag("bot_delete_${bot.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete ${bot.name}",
                            tint = OledDangerRed
                        )
                    }
                }
            }
        }
    }
}
