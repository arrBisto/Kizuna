package com.kizuna.agent.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Memory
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
import androidx.compose.ui.unit.dp
import com.kizuna.agent.state.BotConfig
import com.kizuna.agent.state.KizunaUiState
import com.kizuna.agent.ui.theme.FrostedNeonCard
import com.kizuna.agent.ui.theme.KizunaOledBackdrop
import com.kizuna.agent.ui.theme.KizunaTopBar
import com.kizuna.agent.ui.theme.LocalKizunaAccent
import com.kizuna.agent.ui.theme.NeonPillBadge
import com.kizuna.agent.ui.theme.OledPureBlack
import com.kizuna.agent.ui.theme.OledSuccessGreen
import com.kizuna.agent.ui.theme.OledTextPrimary
import com.kizuna.agent.ui.theme.OledTextSecondary

@Composable
fun BotsSwarmScreen(
    state: KizunaUiState,
    onToggleBot: (String) -> Unit,
    onAddBot: (name: String, role: String, modelOrAlias: String, isOnline: Boolean) -> Unit,
    onHomeClick: () -> Unit
) {
    val accent = LocalKizunaAccent.current
    var showCreator by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var newRole by remember { mutableStateOf("") }
    var newModel by remember { mutableStateOf("") }
    var newOnline by remember { mutableStateOf(false) }

    val enabledCount = state.bots.count { it.enabled }

    KizunaOledBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            KizunaTopBar(
                title = "SWARM",
                subtitle = "1→2→3→4 SEQUENTIAL • $enabledCount ACTIVE",
                onHomeClick = onHomeClick,
                trailingActions = {
                    IconButton(
                        onClick = { showCreator = !showCreator },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("swarm_add_toggle_button")
                            .clip(CircleShape)
                            .background(accent.primary.copy(alpha = 0.14f))
                            .border(1.dp, accent.primary.copy(alpha = 0.45f), CircleShape)
                    ) {
                        Icon(
                            imageVector = if (showCreator) Icons.Filled.Close else Icons.Filled.Add,
                            contentDescription = "Create custom worker bot",
                            tint = accent.primary
                        )
                    }
                }
            )

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .widthIn(max = 600.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    FrostedNeonCard(borderColor = accent.primary.copy(alpha = 0.45f)) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = "Single-Active-Model Mutex Queue",
                                style = MaterialTheme.typography.titleMedium,
                                color = accent.primary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Workers execute strictly in order 1→2→3→4 using BLAKE3 delta scratchpad handoffs and POSIX_FADV_DONTNEED memory flushes.",
                                style = MaterialTheme.typography.bodySmall,
                                color = OledTextSecondary
                            )
                        }
                    }
                }

                item {
                    AnimatedVisibility(visible = showCreator) {
                        FrostedNeonCard(
                            modifier = Modifier.fillMaxWidth(),
                            borderColor = accent.secondary.copy(alpha = 0.7f)
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text("Add Custom Bot", style = MaterialTheme.typography.titleMedium)
                                NeonTextField(newName, { newName = it }, "Bot name", "swarm_name_input")
                                NeonTextField(newRole, { newRole = it }, "Role (e.g. Shader Reviewer)", "swarm_role_input")
                                NeonTextField(
                                    newModel,
                                    { newModel = it },
                                    if (newOnline) "Vault alias (e.g. vault://openai_key)" else "GGUF file (e.g. Qwen2.5-Coder-7B.gguf)",
                                    "swarm_model_input"
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text("Use Brokered Online API", style = MaterialTheme.typography.bodyMedium)
                                        Text("Routes strictly through vault_sodium proxy", style = MaterialTheme.typography.bodySmall)
                                    }
                                    Switch(
                                        checked = newOnline,
                                        onCheckedChange = { newOnline = it },
                                        modifier = Modifier.testTag("swarm_online_switch"),
                                        colors = SwitchDefaults.colors(checkedThumbColor = OledPureBlack, checkedTrackColor = accent.primary)
                                    )
                                }
                                Button(
                                    onClick = {
                                        onAddBot(newName, newRole, newModel, newOnline)
                                        newName = ""
                                        newRole = ""
                                        newModel = ""
                                        showCreator = false
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = accent.primary, contentColor = OledPureBlack),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("swarm_create_submit_button")
                                ) {
                                    Text("Add to Queue", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                itemsIndexed(state.bots, key = { _, b -> b.id }) { idx, bot ->
                    BotQueueCard(
                        slotNumber = idx + 1,
                        bot = bot,
                        onToggle = { onToggleBot(bot.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun BotQueueCard(
    slotNumber: Int,
    bot: BotConfig,
    onToggle: () -> Unit
) {
    val accent = LocalKizunaAccent.current
    val borderColor = if (bot.enabled) accent.primary.copy(alpha = 0.65f) else Color(0x26FFFFFF)

    FrostedNeonCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("swarm_bot_card_${bot.id}"),
        borderColor = borderColor
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(if (bot.enabled) accent.primary.copy(alpha = 0.2f) else Color(0x16FFFFFF))
                    .border(1.dp, borderColor, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "$slotNumber",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (bot.enabled) accent.primary else OledTextSecondary
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = bot.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (bot.enabled) OledTextPrimary else OledTextSecondary
                    )
                    NeonPillBadge(
                        text = if (bot.isOnline) "ONLINE" else "LOCAL",
                        color = if (bot.isOnline) accent.secondary else OledSuccessGreen
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(bot.role, style = MaterialTheme.typography.bodySmall, color = OledTextSecondary)
                Spacer(modifier = Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (bot.isOnline) Icons.Filled.Cloud else Icons.Filled.Memory,
                        contentDescription = null,
                        tint = accent.primary.copy(alpha = 0.8f),
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "${bot.modelOrAlias} • ${bot.personality}",
                        style = MaterialTheme.typography.labelSmall,
                        color = OledTextSecondary
                    )
                }
            }
            Switch(
                checked = bot.enabled,
                onCheckedChange = { onToggle() },
                modifier = Modifier.testTag("swarm_bot_switch_${bot.id}"),
                colors = SwitchDefaults.colors(
                    checkedThumbColor = OledPureBlack,
                    checkedTrackColor = accent.primary
                )
            )
        }
    }
}

@Composable
internal fun NeonTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    tag: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true
) {
    val accent = LocalKizunaAccent.current
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, style = MaterialTheme.typography.bodySmall) },
        singleLine = singleLine,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag(tag),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = accent.primary,
            unfocusedBorderColor = Color(0x38FFFFFF),
            focusedLabelColor = accent.primary,
            unfocusedLabelColor = OledTextSecondary,
            cursorColor = accent.primary,
            focusedTextColor = OledTextPrimary,
            unfocusedTextColor = OledTextPrimary
        )
    )
}
