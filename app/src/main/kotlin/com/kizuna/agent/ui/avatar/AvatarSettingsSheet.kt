package com.kizuna.agent.ui.avatar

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kizuna.agent.state.KizunaUiState
import com.kizuna.agent.ui.theme.FrostedNeonCard
import com.kizuna.agent.ui.theme.LocalKizunaAccent
import com.kizuna.agent.ui.theme.NeonEmerald
import com.kizuna.agent.ui.theme.NeonPillBadge
import com.kizuna.agent.ui.theme.NeonRose
import com.kizuna.agent.ui.theme.OledDangerRed
import com.kizuna.agent.ui.theme.OledPureBlack
import com.kizuna.agent.ui.theme.OledTextPrimary
import com.kizuna.agent.ui.theme.OledTextSecondary
import java.util.Locale
import kotlin.math.roundToInt

private val personalityOptions = listOf(
    "Cold Operator",
    "Playful Tease",
    "After-Hours",
    "Witty Ally",
    "Bold Direct",
    "Warm & Caring",
    "Sarcastic",
    "Fierce Loyal"
)

private val avatarTraitAxes = listOf(
    "Flirt", "Sass", "Playfulness", "Boldness", "Dominance",
    "DarkHumor", "Sarcasm", "Empathy", "Loyalty", "Desire"
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AvatarSettingsSheet(
    state: KizunaUiState,
    useIconPortrait: Boolean,
    hasLoadedModel: Boolean,
    onToggleViewMode: (Boolean) -> Unit,
    onPickModel: () -> Unit,
    onClearModel: () -> Unit,
    onSelectPersonality: (String) -> Unit,
    onToggleNsfwMode: () -> Unit,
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
    onTestLipSync: () -> Unit,
    onStopLipSync: () -> Unit,
    onDismiss: () -> Unit
) {
    val accent = LocalKizunaAccent.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val modeColor = if (state.avatarNsfwMode) NeonRose else NeonEmerald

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
                Column {
                    Text(
                        text = "AVATAR SETTINGS",
                        style = MaterialTheme.typography.headlineSmall,
                        color = NeonEmerald
                    )
                    Text(
                        text = "Framing, personality, voice & stage visuals",
                        style = MaterialTheme.typography.bodySmall,
                        color = OledTextSecondary
                    )
                }
                NeonPillBadge(
                    text = if (state.avatarNsfwMode) "NSFW ON" else "STANDARD",
                    color = modeColor
                )
            }

            // Stage framing & 3D model
            FrostedNeonCard(borderColor = NeonEmerald.copy(alpha = 0.4f)) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Framing & 3D Rig", style = MaterialTheme.typography.titleMedium)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SheetChip("Icon Portrait", useIconPortrait && !hasLoadedModel, NeonEmerald, Modifier.weight(1f).testTag("avatar_setting_icon_mode")) {
                            onToggleViewMode(true)
                        }
                        SheetChip("Full Body", !useIconPortrait && !hasLoadedModel, accent.primary, Modifier.weight(1f).testTag("avatar_setting_full_mode")) {
                            onToggleViewMode(false)
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onPickModel,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("avatar_setting_load_3d")
                        ) {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = NeonEmerald, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Load VRM / GLB", color = NeonEmerald, style = MaterialTheme.typography.labelSmall)
                        }
                        if (hasLoadedModel) {
                            OutlinedButton(
                                onClick = onClearModel,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.heightIn(min = 48.dp).testTag("avatar_setting_clear_3d")
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Clear 3D model", tint = OledDangerRed, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            // Full-range / NSFW mode & personalities
            FrostedNeonCard(
                borderColor = modeColor.copy(alpha = 0.55f),
                tintColor = modeColor,
                tintStrength = 0.12f
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Emotions & Personality", style = MaterialTheme.typography.titleMedium)
                    SheetToggle(
                        title = "NSFW / Full-Range Mode",
                        subtitle = "Unlocks the expanded emotion chips and personality range.",
                        checked = state.avatarNsfwMode,
                        accent = NeonRose,
                        testTag = "avatar_setting_nsfw_switch",
                        onToggle = onToggleNsfwMode
                    )
                    SheetSlider(
                        label = "Expression Intensity",
                        valueText = "${(state.unfilteredSlider * 100).roundToInt()}%",
                        value = state.unfilteredSlider,
                        range = 0f..1f,
                        accent = modeColor,
                        testTag = "avatar_setting_unfiltered_slider",
                        onChange = onUnfilteredChange
                    )
                    Text("Personality Archetype", style = MaterialTheme.typography.labelMedium, color = accent.primary)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        personalityOptions.forEach { preset ->
                            SheetChip(
                                label = preset,
                                selected = preset == state.avatarPersonality,
                                color = modeColor,
                                modifier = Modifier.testTag("avatar_personality_${preset.lowercase().replace(' ', '_').replace("&", "and")}"),
                                onClick = { onSelectPersonality(preset) }
                            )
                        }
                    }
                }
            }

            // Voice & lip-sync controls
            FrostedNeonCard(borderColor = accent.primary.copy(alpha = 0.4f)) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Voice & Lip-Sync", style = MaterialTheme.typography.titleMedium)
                    SheetToggle(
                        title = "Auto-Speak Replies",
                        subtitle = "Read chat replies aloud automatically with lip-sync.",
                        checked = state.autoSpeakReplies,
                        accent = NeonEmerald,
                        testTag = "avatar_setting_autospeak_switch",
                        onToggle = onToggleAutoSpeak
                    )
                    SheetSlider(
                        label = "Voice Pitch",
                        valueText = String.format(Locale.US, "%.2fx", state.avatarVoicePitch),
                        value = state.avatarVoicePitch,
                        range = 0.6f..1.5f,
                        accent = NeonEmerald,
                        testTag = "avatar_setting_pitch_slider",
                        onChange = onVoicePitchChange
                    )
                    SheetSlider(
                        label = "Voice Speed",
                        valueText = String.format(Locale.US, "%.2fx", state.avatarVoiceRate),
                        value = state.avatarVoiceRate,
                        range = 0.6f..1.5f,
                        accent = accent.primary,
                        testTag = "avatar_setting_rate_slider",
                        onChange = onVoiceRateChange
                    )
                    SheetSlider(
                        label = "Lip-Sync Sensitivity",
                        valueText = "${(state.avatarLipSyncSensitivity * 100).roundToInt()}%",
                        value = state.avatarLipSyncSensitivity,
                        range = 0.4f..2.0f,
                        accent = NeonEmerald,
                        testTag = "avatar_setting_lipsync_slider",
                        onChange = onLipSyncSensitivityChange
                    )
                    Button(
                        onClick = { if (state.avatarSpeaking) onStopLipSync() else onTestLipSync() },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (state.avatarSpeaking) OledDangerRed else NeonEmerald,
                            contentColor = OledPureBlack
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("avatar_setting_test_voice")
                    ) {
                        Icon(if (state.avatarSpeaking) Icons.Rounded.Stop else Icons.Rounded.RecordVoiceOver, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (state.avatarSpeaking) "Stop Voice Preview" else "Test Voice & Lip-Sync", fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Stage visuals
            FrostedNeonCard(borderColor = accent.secondary.copy(alpha = 0.4f)) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Stage Visuals", style = MaterialTheme.typography.titleMedium)
                    SheetToggle("Aurora & Halo Ring", "Animated ring reacting to speaking volume.", state.avatarShowHalo, NeonEmerald, "avatar_setting_halo_switch", onToggleShowHalo)
                    SheetToggle("Audio Equalizer Bars", "Live bars above the voice dock.", state.avatarShowEqualizer, accent.primary, "avatar_setting_eq_switch", onToggleShowEqualizer)
                    SheetToggle("Breathing Motion", "Gentle idle floating and breathing animation.", state.avatarBreathingEnabled, NeonEmerald, "avatar_setting_breath_switch", onToggleBreathing)
                    SheetToggle("Keep Screen Awake", "Stay lit during voice conversations.", state.keepScreenAwake, accent.secondary, "avatar_setting_awake_switch", onToggleKeepAwake)
                }
            }

            // Soul Matrix trait tuning
            FrostedNeonCard(borderColor = modeColor.copy(alpha = 0.4f)) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("Trait Tuning (Soul Matrix)", style = MaterialTheme.typography.titleMedium)
                    avatarTraitAxes.forEach { key ->
                        val v = state.soulValues[key] ?: 0.5f
                        SheetSlider(
                            label = key,
                            valueText = "${(v * 100).roundToInt()}%",
                            value = v,
                            range = 0f..1f,
                            accent = modeColor,
                            testTag = "avatar_soul_${key.lowercase()}",
                            onChange = { onSoulAxisChange(key, it) }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

@Composable
private fun SheetChip(
    label: String,
    selected: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .heightIn(min = 38.dp)
            .clip(RoundedCornerShape(50))
            .background(if (selected) color.copy(alpha = 0.24f) else Color(0x18FFFFFF))
            .border(1.dp, if (selected) color else Color(0x30FFFFFF), RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal),
            color = if (selected) color else OledTextPrimary,
            maxLines = 1
        )
    }
}

@Composable
private fun SheetSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    accent: Color,
    testTag: String,
    onChange: (Float) -> Unit
) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = OledTextPrimary)
            Text(valueText, style = MaterialTheme.typography.labelSmall, color = accent)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            modifier = Modifier.testTag(testTag),
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = Color(0x28FFFFFF)
            )
        )
    }
}

@Composable
private fun SheetToggle(
    title: String,
    subtitle: String,
    checked: Boolean,
    accent: Color,
    testTag: String,
    onToggle: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0x26000000))
            .clickable(onClick = onToggle)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = OledTextPrimary)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = OledTextSecondary)
        }
        Switch(
            checked = checked,
            onCheckedChange = { onToggle() },
            colors = SwitchDefaults.colors(
                checkedThumbColor = OledPureBlack,
                checkedTrackColor = accent,
                uncheckedThumbColor = OledTextPrimary,
                uncheckedTrackColor = Color(0x33FFFFFF)
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}
