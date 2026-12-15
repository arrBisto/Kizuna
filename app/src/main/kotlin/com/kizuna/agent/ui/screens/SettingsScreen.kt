package com.kizuna.agent.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kizuna.agent.state.KizunaUiState
import com.kizuna.agent.state.NeonAccentPreset
import com.kizuna.agent.ui.theme.FrostedNeonCard
import com.kizuna.agent.ui.theme.KizunaOledBackdrop
import com.kizuna.agent.ui.theme.KizunaTopBar
import com.kizuna.agent.ui.theme.LocalKizunaAccent
import com.kizuna.agent.ui.theme.OledPureBlack
import com.kizuna.agent.ui.theme.OledTextPrimary
import com.kizuna.agent.ui.theme.OledTextSecondary
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    state: KizunaUiState,
    onSelectPreset: (NeonAccentPreset) -> Unit,
    onGpuLayersChange: (Int) -> Unit,
    onUnfilteredChange: (Float) -> Unit,
    onSoulAxisChange: (String, Float) -> Unit,
    onTriggerSleep: () -> Unit,
    onHomeClick: () -> Unit
) {
    val accent = LocalKizunaAccent.current

    KizunaOledBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            KizunaTopBar(
                title = "SETTINGS",
                subtitle = "THEME • ENGINE • 24-AXIS SOUL",
                onHomeClick = onHomeClick
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .widthIn(max = 620.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Live Dynamic Neon Theme Picker
                FrostedNeonCard(borderColor = accent.primary.copy(alpha = 0.6f)) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("Dynamic Neon Accent", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Updates every frosted glass border, icon glow, and indicator immediately.",
                            style = MaterialTheme.typography.bodySmall,
                            color = OledTextSecondary
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            NeonAccentPreset.entries.forEach { preset ->
                                val selected = preset == state.accentPreset
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(if (selected) preset.primary.copy(alpha = 0.22f) else Color(0x14FFFFFF))
                                        .border(if (selected) 1.5.dp else 1.dp, preset.primary.copy(alpha = if (selected) 1f else 0.4f), RoundedCornerShape(50))
                                        .clickable { onSelectPreset(preset) }
                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                        .testTag("theme_preset_${preset.name.lowercase()}"),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(preset.primary)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = preset.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) preset.primary else OledTextPrimary
                                    )
                                }
                            }
                        }
                    }
                }

                // Engine Hardware Controls (every setting has a 1-line plain-English description)
                FrostedNeonCard(borderColor = accent.primary.copy(alpha = 0.48f)) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Hybrid Engine Controls", style = MaterialTheme.typography.titleMedium)

                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Adreno 660 GPU Layers", style = MaterialTheme.typography.bodyMedium)
                                Text("${state.gpuLayers} / 12", style = MaterialTheme.typography.labelMedium, color = accent.primary)
                            }
                            Text(
                                "Controls how many LLM layers offload to Vulkan prefill on the GPU.",
                                style = MaterialTheme.typography.bodySmall,
                                color = OledTextSecondary
                            )
                            Slider(
                                value = state.gpuLayers.toFloat(),
                                onValueChange = { onGpuLayersChange(it.roundToInt()) },
                                valueRange = 0f..12f,
                                steps = 11,
                                modifier = Modifier.testTag("settings_gpu_layers_slider"),
                                colors = SliderDefaults.colors(
                                    thumbColor = accent.primary,
                                    activeTrackColor = accent.primary,
                                    inactiveTrackColor = Color(0x28FFFFFF)
                                )
                            )
                        }

                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Unfiltered Tone Slider", style = MaterialTheme.typography.bodyMedium)
                                Text("${(state.unfilteredSlider * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium, color = accent.secondary)
                            }
                            Text(
                                "Shifts KIZUNA between formal precision and blunt, unpolished banter.",
                                style = MaterialTheme.typography.bodySmall,
                                color = OledTextSecondary
                            )
                            Slider(
                                value = state.unfilteredSlider,
                                onValueChange = onUnfilteredChange,
                                valueRange = 0f..1f,
                                modifier = Modifier.testTag("settings_unfiltered_slider"),
                                colors = SliderDefaults.colors(
                                    thumbColor = accent.secondary,
                                    activeTrackColor = accent.secondary,
                                    inactiveTrackColor = Color(0x28FFFFFF)
                                )
                            )
                        }
                    }
                }

                // Sleep & Self-Heal trigger
                FrostedNeonCard(borderColor = accent.secondary.copy(alpha = 0.52f)) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("Sleep & Self-Heal Ritual", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Consolidates chat memory, rebuilds RAG indexes, cleans temp files, and saves a crash-recovery snapshot.",
                            style = MaterialTheme.typography.bodySmall,
                            color = OledTextSecondary
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = onTriggerSleep,
                            colors = ButtonDefaults.buttonColors(containerColor = accent.secondary, contentColor = OledPureBlack),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("settings_sleep_button")
                        ) {
                            Icon(Icons.Filled.Bedtime, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Enter Sleep & Self-Heal", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // 24-Axis Soul Matrix Sliders
                FrostedNeonCard(borderColor = accent.primary.copy(alpha = 0.45f)) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("24-Axis Soul Matrix", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Tunes emotional baselines and vocal personality traits with natural inertia decay.",
                            style = MaterialTheme.typography.bodySmall,
                            color = OledTextSecondary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        state.soulValues.entries.forEach { (axis, value) ->
                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(axis, style = MaterialTheme.typography.labelMedium, color = OledTextPrimary)
                                    Text("${(value * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall, color = accent.primary)
                                }
                                Slider(
                                    value = value,
                                    onValueChange = { onSoulAxisChange(axis, it) },
                                    valueRange = 0f..1f,
                                    modifier = Modifier.testTag("soul_slider_${axis.lowercase()}"),
                                    colors = SliderDefaults.colors(
                                        thumbColor = accent.primary,
                                        activeTrackColor = accent.primary,
                                        inactiveTrackColor = Color(0x22FFFFFF)
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
