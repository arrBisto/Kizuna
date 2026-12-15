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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kizuna.agent.state.KizunaUiState
import com.kizuna.agent.state.OnlineModelConfig
import com.kizuna.agent.ui.theme.FrostedNeonCard
import com.kizuna.agent.ui.theme.KizunaDisplayFont
import com.kizuna.agent.ui.theme.KizunaOledBackdrop
import com.kizuna.agent.ui.theme.KizunaTopBar
import com.kizuna.agent.ui.theme.NeonAmber
import com.kizuna.agent.ui.theme.NeonCyan
import com.kizuna.agent.ui.theme.NeonEmerald
import com.kizuna.agent.ui.theme.NeonIndigo
import com.kizuna.agent.ui.theme.NeonPillBadge
import com.kizuna.agent.ui.theme.OledDangerRed
import com.kizuna.agent.ui.theme.OledPureBlack
import com.kizuna.agent.ui.theme.OledTextPrimary
import com.kizuna.agent.ui.theme.OledTextSecondary
import java.text.NumberFormat
import java.util.Locale

private data class ProviderTemplate(
    val label: String,
    val defaultUrl: String,
    val defaultModel: String
)

private val providerTemplates = listOf(
    ProviderTemplate("OpenRouter", "https://openrouter.ai/api/v1/chat/completions", "google/gemini-2.5-flash"),
    ProviderTemplate("Gemini", "https://generativelanguage.googleapis.com/v1beta", "gemini-2.5-pro"),
    ProviderTemplate("OpenAI", "https://api.openai.com/v1/chat/completions", "gpt-4.1"),
    ProviderTemplate("Anthropic", "https://api.anthropic.com/v1/messages", "claude-sonnet-4"),
    ProviderTemplate("DeepSeek", "https://api.deepseek.com/v1/chat/completions", "deepseek-chat"),
    ProviderTemplate("Groq", "https://api.groq.com/openai/v1/chat/completions", "llama-3.3-70b-versatile"),
    ProviderTemplate("Custom", "https://api.example.com/v1/chat/completions", "custom-model")
)

@Composable
fun OnlineModelsScreen(
    state: KizunaUiState,
    onAddModel: (provider: String, displayName: String, modelId: String, baseUrl: String, apiKey: String, tokenBudget: Long) -> Unit,
    onToggleAutoFailover: () -> Unit,
    onSelectActive: (String) -> Unit,
    onToggleEnabled: (String) -> Unit,
    onMovePriority: (String, Int) -> Unit,
    onTriggerFailover: (String) -> Unit,
    onResetModelTokens: (String) -> Unit,
    onResetAllTokens: () -> Unit,
    onDeleteModel: (String) -> Unit,
    onHomeClick: () -> Unit
) {
    var showForm by remember { mutableStateOf(state.onlineModels.isEmpty()) }
    var selectedProvider by remember { mutableStateOf(providerTemplates.first()) }
    var displayName by remember { mutableStateOf("OpenRouter Flash") }
    var modelId by remember { mutableStateOf(providerTemplates.first().defaultModel) }
    var baseUrl by remember { mutableStateOf(providerTemplates.first().defaultUrl) }
    var apiKey by remember { mutableStateOf("") }
    var budgetText by remember { mutableStateOf("0") }

    val sortedModels = remember(state.onlineModels) { state.onlineModels.sortedBy { it.priority } }
    val totalPrompt = remember(sortedModels) { sortedModels.sumOf { it.promptTokens } }
    val totalCompletion = remember(sortedModels) { sortedModels.sumOf { it.completionTokens } }
    val grandTotal = totalPrompt + totalCompletion
    val readyCount = remember(sortedModels) { sortedModels.count { it.isUsable } }
    val activeModel = remember(sortedModels, state.activeOnlineModelId) {
        sortedModels.firstOrNull { it.id == state.activeOnlineModelId }
    }
    val fmt = remember { NumberFormat.getIntegerInstance(Locale.US) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = NeonIndigo,
        unfocusedBorderColor = NeonIndigo.copy(alpha = 0.35f),
        focusedLabelColor = NeonIndigo,
        unfocusedLabelColor = OledTextSecondary,
        focusedTextColor = OledTextPrimary,
        unfocusedTextColor = OledTextPrimary,
        cursorColor = NeonIndigo,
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
                title = "API MODELS",
                subtitle = "$readyCount/${sortedModels.size} Ready • Vault-Sealed Keys",
                onHomeClick = onHomeClick,
                trailingActions = {
                    IconButton(
                        onClick = { showForm = !showForm },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("api_models_add_toggle")
                            .clip(CircleShape)
                            .background(NeonIndigo.copy(alpha = 0.20f))
                            .border(1.dp, NeonIndigo.copy(alpha = 0.65f), CircleShape)
                    ) {
                        Icon(
                            imageVector = if (showForm) Icons.Rounded.Close else Icons.Rounded.Add,
                            contentDescription = if (showForm) "Hide add model form" else "Add online API model",
                            tint = NeonIndigo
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
                // TOP: Overall Combined Token Counter Card
                item {
                    FrostedNeonCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("api_models_total_tokens_card"),
                        borderColor = NeonIndigo.copy(alpha = 0.85f),
                        tintColor = NeonIndigo,
                        tintStrength = 0.20f,
                        shape = RoundedCornerShape(22.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "OVERALL TOTAL TOKENS",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = KizunaDisplayFont,
                                        letterSpacing = 1.8.sp
                                    ),
                                    color = NeonIndigo
                                )
                                NeonPillBadge(
                                    text = activeModel?.provider?.uppercase() ?: "LOCAL GGUF",
                                    color = if (activeModel != null) NeonEmerald else NeonCyan
                                )
                            }

                            Text(
                                text = fmt.format(grandTotal),
                                style = MaterialTheme.typography.displaySmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 36.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = OledTextPrimary,
                                modifier = Modifier.testTag("api_models_total_tokens_value")
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("Prompt", style = MaterialTheme.typography.labelSmall, color = OledTextSecondary)
                                    Text(fmt.format(totalPrompt), style = MaterialTheme.typography.labelMedium, color = NeonCyan)
                                }
                                Column {
                                    Text("Completion", style = MaterialTheme.typography.labelSmall, color = OledTextSecondary)
                                    Text(fmt.format(totalCompletion), style = MaterialTheme.typography.labelMedium, color = NeonEmerald)
                                }
                                Column {
                                    Text("Connected", style = MaterialTheme.typography.labelSmall, color = OledTextSecondary)
                                    Text("${sortedModels.size} models", style = MaterialTheme.typography.labelMedium, color = NeonIndigo)
                                }
                                OutlinedButton(
                                    onClick = onResetAllTokens,
                                    enabled = sortedModels.isNotEmpty(),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("api_models_reset_all_button")
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = "Reset all token counts", tint = NeonIndigo, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Reset", color = OledTextPrimary, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }

                // Automatic Failover Chain Toggle Card
                item {
                    FrostedNeonCard(
                        modifier = Modifier.fillMaxWidth(),
                        borderColor = (if (state.autoFailoverEnabled) NeonEmerald else NeonAmber).copy(alpha = 0.68f),
                        tintColor = if (state.autoFailoverEnabled) NeonEmerald else NeonAmber,
                        tintStrength = 0.14f,
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.SwapHoriz,
                                        contentDescription = "Auto Failover",
                                        tint = if (state.autoFailoverEnabled) NeonEmerald else NeonAmber,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Column {
                                        Text(
                                            text = "Auto-Failover Chain",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = OledTextPrimary
                                        )
                                        Text(
                                            text = "When one model runs out or stops, the next ready model carries on automatically (then local GGUF).",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = OledTextSecondary
                                        )
                                    }
                                }
                                Switch(
                                    checked = state.autoFailoverEnabled,
                                    onCheckedChange = { onToggleAutoFailover() },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = OledPureBlack,
                                        checkedTrackColor = NeonEmerald,
                                        uncheckedThumbColor = OledTextPrimary,
                                        uncheckedTrackColor = Color(0x33FFFFFF)
                                    ),
                                    modifier = Modifier.testTag("api_models_failover_switch")
                                )
                            }

                            if (state.failoverLog.isNotEmpty()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(0x55000000))
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text("Recent Handoffs", style = MaterialTheme.typography.labelSmall, color = NeonEmerald)
                                    state.failoverLog.take(3).forEach { entry ->
                                        Text(
                                            text = entry,
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                            color = OledTextPrimary.copy(alpha = 0.85f),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Collapsible Add Online Model Form
                item {
                    AnimatedVisibility(visible = showForm) {
                        FrostedNeonCard(
                            modifier = Modifier.fillMaxWidth(),
                            borderColor = NeonIndigo.copy(alpha = 0.72f),
                            tintColor = NeonIndigo,
                            tintStrength = 0.14f,
                            shape = RoundedCornerShape(20.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "ADD ONLINE MODEL",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = KizunaDisplayFont,
                                        letterSpacing = 1.6.sp
                                    ),
                                    color = NeonIndigo
                                )

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    providerTemplates.forEach { tpl ->
                                        val selected = tpl.label == selectedProvider.label
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(50))
                                                .background(if (selected) NeonIndigo.copy(alpha = 0.30f) else Color(0x28FFFFFF))
                                                .border(
                                                    1.dp,
                                                    if (selected) NeonIndigo else Color(0x33FFFFFF),
                                                    RoundedCornerShape(50)
                                                )
                                                .clickable {
                                                    selectedProvider = tpl
                                                    displayName = "${tpl.label} ${tpl.defaultModel.substringAfterLast('/').take(12)}"
                                                    modelId = tpl.defaultModel
                                                    baseUrl = tpl.defaultUrl
                                                }
                                                .padding(horizontal = 12.dp, vertical = 8.dp)
                                        ) {
                                            Text(
                                                text = tpl.label,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (selected) OledTextPrimary else OledTextSecondary
                                            )
                                        }
                                    }
                                }

                                OutlinedTextField(
                                    value = displayName,
                                    onValueChange = { displayName = it },
                                    label = { Text("Display Name") },
                                    singleLine = true,
                                    colors = fieldColors,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("api_model_name_input")
                                )
                                OutlinedTextField(
                                    value = modelId,
                                    onValueChange = { modelId = it },
                                    label = { Text("Model ID") },
                                    singleLine = true,
                                    colors = fieldColors,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("api_model_id_input")
                                )
                                OutlinedTextField(
                                    value = baseUrl,
                                    onValueChange = { baseUrl = it },
                                    label = { Text("HTTPS Endpoint URL") },
                                    singleLine = true,
                                    colors = fieldColors,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = apiKey,
                                    onValueChange = { apiKey = it },
                                    label = { Text("API Key (sealed into vault://)") },
                                    placeholder = { Text("Stored encrypted — never shown again") },
                                    visualTransformation = PasswordVisualTransformation(),
                                    singleLine = true,
                                    leadingIcon = { Icon(Icons.Rounded.Key, contentDescription = null, tint = NeonIndigo) },
                                    colors = fieldColors,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("api_model_key_input")
                                )
                                OutlinedTextField(
                                    value = budgetText,
                                    onValueChange = { budgetText = it.filter { ch -> ch.isDigit() } },
                                    label = { Text("Token Limit (0 = unlimited, triggers failover)") },
                                    singleLine = true,
                                    colors = fieldColors,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Button(
                                    onClick = {
                                        val budget = budgetText.toLongOrNull() ?: 0L
                                        onAddModel(
                                            selectedProvider.label,
                                            displayName,
                                            modelId,
                                            baseUrl,
                                            apiKey,
                                            budget
                                        )
                                        apiKey = ""
                                        showForm = false
                                    },
                                    enabled = displayName.isNotBlank() && modelId.isNotBlank(),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = NeonIndigo,
                                        contentColor = OledPureBlack
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag("api_model_add_submit")
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("CONNECT MODEL", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                                }
                            }
                        }
                    }
                }

                // Connected Models List
                if (sortedModels.isEmpty()) {
                    item {
                        FrostedNeonCard(
                            modifier = Modifier.fillMaxWidth(),
                            borderColor = NeonIndigo.copy(alpha = 0.35f),
                            tintColor = NeonIndigo,
                            tintStrength = 0.08f,
                            shape = RoundedCornerShape(20.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp, vertical = 32.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.Cloud, contentDescription = null, tint = NeonIndigo, modifier = Modifier.size(42.dp))
                                Text("No online models connected", style = MaterialTheme.typography.titleMedium, color = OledTextPrimary)
                                Text(
                                    text = "Add OpenRouter, Gemini, OpenAI, Anthropic, DeepSeek, or Groq above to track combined tokens and enable automatic failover.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = OledTextSecondary,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                } else {
                    itemsIndexed(sortedModels, key = { _, m -> m.id }) { idx, model ->
                        OnlineModelCard(
                            model = model,
                            rank = idx + 1,
                            isActive = model.id == state.activeOnlineModelId,
                            canMoveUp = idx > 0,
                            canMoveDown = idx < sortedModels.lastIndex,
                            fmt = fmt,
                            onSelectActive = { onSelectActive(model.id) },
                            onToggleEnabled = { onToggleEnabled(model.id) },
                            onMoveUp = { onMovePriority(model.id, -1) },
                            onMoveDown = { onMovePriority(model.id, 1) },
                            onTriggerFailover = { onTriggerFailover(model.id) },
                            onResetTokens = { onResetModelTokens(model.id) },
                            onDelete = { onDeleteModel(model.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OnlineModelCard(
    model: OnlineModelConfig,
    rank: Int,
    isActive: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    fmt: NumberFormat,
    onSelectActive: () -> Unit,
    onToggleEnabled: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onTriggerFailover: () -> Unit,
    onResetTokens: () -> Unit,
    onDelete: () -> Unit
) {
    val statusColor = when {
        model.status == "EXHAUSTED" || model.status == "ERROR" -> OledDangerRed
        model.status == "PAUSED" || !model.enabled -> NeonAmber
        isActive -> NeonEmerald
        else -> NeonIndigo
    }

    FrostedNeonCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("online_model_card_${model.id}"),
        borderColor = statusColor.copy(alpha = if (isActive) 0.88f else 0.55f),
        tintColor = statusColor,
        tintStrength = if (isActive) 0.16f else 0.11f,
        shape = RoundedCornerShape(18.dp),
        onClick = onSelectActive
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(statusColor.copy(alpha = 0.22f))
                            .border(1.dp, statusColor.copy(alpha = 0.72f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "#$rank",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = statusColor
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = model.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            color = OledTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${model.provider} • ${model.modelId}",
                            style = MaterialTheme.typography.labelSmall,
                            color = OledTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Switch(
                    checked = model.enabled,
                    onCheckedChange = { onToggleEnabled() },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = OledPureBlack,
                        checkedTrackColor = statusColor,
                        uncheckedThumbColor = OledTextSecondary,
                        uncheckedTrackColor = Color(0x33FFFFFF)
                    )
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                NeonPillBadge(text = if (isActive) "ACTIVE" else model.status, color = statusColor)
                NeonPillBadge(text = model.vaultAlias, color = NeonCyan)
            }

            // Per-model token count + optional budget progress bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Tokens: ${fmt.format(model.totalTokens)}" +
                        if (model.tokenBudget > 0L) " / ${fmt.format(model.tokenBudget)}" else " (∞)",
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                    color = OledTextPrimary
                )
                Text(
                    text = "In ${fmt.format(model.promptTokens)} · Out ${fmt.format(model.completionTokens)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = OledTextSecondary
                )
            }

            if (model.tokenBudget > 0L) {
                val pct = (model.totalTokens.toFloat() / model.tokenBudget.toFloat()).coerceIn(0f, 1f)
                LinearProgressIndicator(
                    progress = { pct },
                    color = statusColor,
                    trackColor = Color(0x33FFFFFF),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(50))
                )
            }

            if (model.lastError.isNotBlank()) {
                Text(
                    text = model.lastError,
                    style = MaterialTheme.typography.labelSmall,
                    color = OledDangerRed
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onMoveUp,
                    enabled = canMoveUp,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0x28FFFFFF))
                ) {
                    Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move priority up", tint = if (canMoveUp) OledTextPrimary else OledTextSecondary.copy(alpha = 0.35f), modifier = Modifier.size(18.dp))
                }
                IconButton(
                    onClick = onMoveDown,
                    enabled = canMoveDown,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0x28FFFFFF))
                ) {
                    Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move priority down", tint = if (canMoveDown) OledTextPrimary else OledTextSecondary.copy(alpha = 0.35f), modifier = Modifier.size(18.dp))
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(NeonAmber.copy(alpha = 0.14f))
                        .border(1.dp, NeonAmber.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                        .clickable(onClick = onTriggerFailover)
                        .testTag("online_model_failover_${model.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Failover", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = NeonAmber)
                }
                IconButton(
                    onClick = onResetTokens,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(NeonCyan.copy(alpha = 0.14f))
                        .border(1.dp, NeonCyan.copy(alpha = 0.50f), RoundedCornerShape(12.dp))
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Reset model tokens", tint = NeonCyan, modifier = Modifier.size(18.dp))
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(OledDangerRed.copy(alpha = 0.14f))
                        .border(1.dp, OledDangerRed.copy(alpha = 0.50f), RoundedCornerShape(12.dp))
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete model", tint = OledDangerRed, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}
