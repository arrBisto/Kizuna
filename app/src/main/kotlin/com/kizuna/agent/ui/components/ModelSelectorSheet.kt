package com.kizuna.agent.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kizuna.agent.state.ChatModelChoice
import com.kizuna.agent.state.ModelBucket
import com.kizuna.agent.ui.theme.FrostedNeonCard
import com.kizuna.agent.ui.theme.LocalKizunaAccent
import com.kizuna.agent.ui.theme.NeonAmber
import com.kizuna.agent.ui.theme.NeonCyan
import com.kizuna.agent.ui.theme.NeonEmerald
import com.kizuna.agent.ui.theme.NeonPillBadge
import com.kizuna.agent.ui.theme.NeonRose
import com.kizuna.agent.ui.theme.OledGlassFillElevated
import com.kizuna.agent.ui.theme.OledTextPrimary
import com.kizuna.agent.ui.theme.OledTextSecondary

/**
 * Shared 4-bucket frosted neon model picker sheet (Online / Offline / Uncensored Online / Uncensored Offline)
 * reused across Chat and Avatar screens so both stay perfectly consistent.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelSelectorSheet(
    modelCatalog: List<ChatModelChoice>,
    selectedModelId: String,
    onSelectModel: (ChatModelChoice) -> Unit,
    onOpenApiModels: () -> Unit,
    onDismiss: () -> Unit
) {
    val accent = LocalKizunaAccent.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val sections = listOf(
        ModelBucket.ONLINE to NeonCyan,
        ModelBucket.OFFLINE to NeonEmerald,
        ModelBucket.UNCENSORED_ONLINE to NeonRose,
        ModelBucket.UNCENSORED_OFFLINE to NeonAmber
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF0A0E14),
        contentColor = OledTextPrimary
    ) {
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
                        onDismiss()
                        onOpenApiModels()
                    },
                    modifier = Modifier
                        .height(40.dp)
                        .testTag("model_sheet_open_api_button")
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
                                val selected = choice.id == selectedModelId
                                FrostedNeonCard(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("model_choice_${choice.id}"),
                                    borderColor = if (selected) color else color.copy(alpha = 0.35f),
                                    fillColor = if (selected) color.copy(alpha = 0.16f) else OledGlassFillElevated,
                                    shape = RoundedCornerShape(14.dp),
                                    onClick = {
                                        onSelectModel(choice)
                                        onDismiss()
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
