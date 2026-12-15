package com.kizuna.agent.ui.screens

import android.graphics.Color as AndroidColor
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kizuna.agent.state.KizunaUiState
import com.kizuna.agent.state.NeonAccentPreset
import com.kizuna.agent.state.ReasoningEffort
import com.kizuna.agent.ui.theme.FrostedNeonCard
import com.kizuna.agent.ui.theme.KizunaOledBackdrop
import com.kizuna.agent.ui.theme.KizunaTopBar
import com.kizuna.agent.ui.theme.LocalKizunaAccent
import com.kizuna.agent.ui.theme.NeonAmber
import com.kizuna.agent.ui.theme.NeonPillBadge
import com.kizuna.agent.ui.theme.NeonRose
import com.kizuna.agent.ui.theme.OledDangerRed
import com.kizuna.agent.ui.theme.OledPureBlack
import com.kizuna.agent.ui.theme.OledTextPrimary
import com.kizuna.agent.ui.theme.OledTextSecondary
import java.util.Locale
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

private val contextWindowOptions = listOf(1024, 2048, 4096, 8192)

private val eccAgentDescriptions = mapOf(
    "planner" to "Breaks complex goals into staged plans before editing code.",
    "architect" to "Enforces clean module boundaries, MVVM, and data flow.",
    "tdd-guide" to "Drives test-first verification and edge-case assertions.",
    "code-reviewer" to "Flags bugs, regressions, and maintainability hazards.",
    "build-error-resolver" to "Isolates Gradle, Kotlin, C++, and Rust compile failures.",
    "security-reviewer" to "Checks secrets hygiene, vault rules, and unsafe inputs.",
    "AgentShield" to "Audits hooks, skills, configs, and prompts for leaks."
)

private enum class SettingsSection {
    THEME,
    OFFLINE_MODELS,
    ECC,
    VISUAL,
    ENGINE,
    PRIVACY,
    SOUL
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    state: KizunaUiState,
    onSelectPreset: (NeonAccentPreset) -> Unit,
    onCustomColorChange: (primaryArgb: Long, secondaryArgb: Long) -> Unit,
    onGlassOpacityChange: (Float) -> Unit,
    onGlowIntensityChange: (Float) -> Unit,
    onAuroraIntensityChange: (Float) -> Unit,
    onToggleGrid: () -> Unit,
    onToggleCompactChat: () -> Unit,
    onToggleModeBadges: () -> Unit,
    onReasoningChange: (ReasoningEffort) -> Unit,
    onContextWindowChange: (Int) -> Unit,
    onTemperatureChange: (Float) -> Unit,
    onMaxTokensChange: (Int) -> Unit,
    onGpuLayersChange: (Int) -> Unit,
    onUnfilteredChange: (Float) -> Unit,
    onToggleAutoFailover: () -> Unit,
    onToggleAllowUncensored: () -> Unit,
    onToggleAutoSpeak: () -> Unit,
    onToggleKeepAwake: () -> Unit,
    onToggleSandboxNetwork: () -> Unit,
    onSoulAxisChange: (String, Float) -> Unit,
    onResetSoul: () -> Unit,
    onResetAllSettings: () -> Unit,
    onTriggerSleep: () -> Unit,
    onLinkOfflineFolder: (Uri) -> Unit,
    onRescanOfflineFolder: () -> Unit,
    onClearOfflineFolder: () -> Unit,
    onSyncEccRepo: () -> Unit,
    onToggleEccAgent: (String) -> Unit,
    onAddEccToProjects: () -> Unit,
    onHomeClick: () -> Unit
) {
    val accent = LocalKizunaAccent.current
    var expandedSection by remember { mutableStateOf<SettingsSection?>(null) }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            onLinkOfflineFolder(uri)
            expandedSection = SettingsSection.OFFLINE_MODELS
        }
    }

    // Synchronize HSV wheel state from active accent color
    val initHsv = remember(accent.primary) {
        FloatArray(3).also { AndroidColor.colorToHSV(accent.primary.toArgb(), it) }
    }
    var hue by remember { mutableFloatStateOf(initHsv[0]) }
    var sat by remember { mutableFloatStateOf(initHsv[1]) }
    var brightness by remember { mutableFloatStateOf(initHsv[2].coerceAtLeast(0.4f)) }
    var secondaryOffsetDeg by remember { mutableFloatStateOf(42f) }

    LaunchedEffect(state.accentPreset, state.customPrimaryArgb) {
        val hsv = FloatArray(3)
        AndroidColor.colorToHSV(accent.primary.toArgb(), hsv)
        hue = hsv[0]
        sat = hsv[1]
        brightness = hsv[2].coerceAtLeast(0.35f)
    }

    fun emitCustomColor(h: Float, s: Float, v: Float, secShift: Float) {
        val primInt = AndroidColor.HSVToColor(floatArrayOf(h.coerceIn(0f, 360f), s.coerceIn(0f, 1f), v.coerceIn(0.25f, 1f)))
        val secHue = (h + secShift + 360f) % 360f
        val secInt = AndroidColor.HSVToColor(floatArrayOf(secHue, (s * 0.92f).coerceIn(0f, 1f), v.coerceIn(0.30f, 1f)))
        onCustomColorChange(primInt.toLong() and 0xFFFFFFFFL, secInt.toLong() and 0xFFFFFFFFL)
    }

    val hexPrimary = remember(accent.primary) {
        String.format(Locale.US, "#%06X", accent.primary.toArgb() and 0xFFFFFF)
    }
    val hexSecondary = remember(accent.secondary) {
        String.format(Locale.US, "#%06X", accent.secondary.toArgb() and 0xFFFFFF)
    }

    fun toggleSection(section: SettingsSection) {
        expandedSection = if (expandedSection == section) null else section
    }

    val eccEnabledCount = state.eccAgentsEnabled.count { it.value }
    val eccTotalCount = state.eccAgentsEnabled.size
    val offlineCount = state.discoveredOfflineModels.size

    KizunaOledBackdrop(showSubtleGrid = true) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            KizunaTopBar(
                title = "SETTINGS",
                subtitle = "TAP ANY SECTION TO EXPAND",
                onHomeClick = onHomeClick
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .widthIn(max = 620.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 1. Theme & Circular HSV Color Wheel
                SettingsDropdownSection(
                    icon = Icons.Rounded.Palette,
                    title = "Theme & Color Wheel",
                    subtitle = "Exact HSV neon accent, glow shift & presets",
                    badgeText = hexPrimary,
                    badgeColor = accent.primary,
                    swatchDotColor = accent.primary,
                    expanded = expandedSection == SettingsSection.THEME,
                    accent = accent.primary,
                    testTag = "settings_section_theme",
                    onToggle = { toggleSection(SettingsSection.THEME) }
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        HsvColorWheel(
                            hue = hue,
                            saturation = sat,
                            brightness = brightness,
                            modifier = Modifier
                                .size(220.dp)
                                .testTag("settings_color_wheel"),
                            onColorPicked = { newH, newS ->
                                hue = newH
                                sat = newS
                                emitCustomColor(newH, newS, brightness, secondaryOffsetDeg)
                            }
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(12.dp)),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxSize()
                                    .background(accent.primary),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    "PRIMARY $hexPrimary",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = OledPureBlack
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxSize()
                                    .background(accent.secondary),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    "GLOW $hexSecondary",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = OledPureBlack
                                )
                            }
                        }

                        SettingSlider(
                            label = "Color Brightness",
                            valueText = "${(brightness * 100).roundToInt()}%",
                            value = brightness,
                            range = 0.30f..1.0f,
                            accent = accent.primary,
                            testTag = "settings_color_brightness_slider",
                            onChange = {
                                brightness = it
                                emitCustomColor(hue, sat, it, secondaryOffsetDeg)
                            }
                        )
                        SettingSlider(
                            label = "Secondary Glow Shift",
                            valueText = "${secondaryOffsetDeg.roundToInt()}°",
                            value = secondaryOffsetDeg,
                            range = -120f..120f,
                            accent = accent.secondary,
                            testTag = "settings_color_secondary_slider",
                            onChange = {
                                secondaryOffsetDeg = it
                                emitCustomColor(hue, sat, brightness, it)
                            }
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            NeonAccentPreset.entries.forEach { preset ->
                                val selected = state.customPrimaryArgb == null && preset == state.accentPreset
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(if (selected) preset.primary.copy(alpha = 0.24f) else Color(0x14FFFFFF))
                                        .border(
                                            if (selected) 1.5.dp else 1.dp,
                                            preset.primary.copy(alpha = if (selected) 1f else 0.4f),
                                            RoundedCornerShape(50)
                                        )
                                        .clickable { onSelectPreset(preset) }
                                        .padding(horizontal = 11.dp, vertical = 7.dp)
                                        .testTag("theme_preset_${preset.name.lowercase()}"),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(11.dp)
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

                // 2. Offline AI Models Folder (SAF Auto-Connect)
                SettingsDropdownSection(
                    icon = Icons.Rounded.FolderOpen,
                    title = "Offline AI Models Folder",
                    subtitle = if (state.offlineModelsFolderUri != null) state.offlineModelsFolderLabel else "Link a folder of .gguf files to auto-connect",
                    badgeText = if (state.offlineModelsScanning) "SCAN…" else if (offlineCount > 0) "$offlineCount GGUF" else "Unlinked",
                    badgeColor = if (offlineCount > 0) accent.primary else NeonAmber,
                    expanded = expandedSection == SettingsSection.OFFLINE_MODELS,
                    accent = accent.primary,
                    testTag = "settings_section_offline_models",
                    onToggle = { toggleSection(SettingsSection.OFFLINE_MODELS) }
                ) {
                    Text(
                        text = "Pick your models folder once so Android grants persistent read permission. KIZUNA then auto-scans subfolders for .gguf models, sorts them into Offline vs Uncensored Offline, and auto-connects them inside Chat.",
                        style = MaterialTheme.typography.bodySmall,
                        color = OledTextSecondary
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0x2A000000))
                            .border(1.dp, accent.primary.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Linked Folder",
                                style = MaterialTheme.typography.labelSmall,
                                color = OledTextSecondary
                            )
                            Text(
                                text = state.offlineModelsFolderLabel,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (state.offlineModelsFolderUri != null) accent.primary else OledTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (state.offlineModelsScanning) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = accent.primary,
                                strokeWidth = 2.dp
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { folderPicker.launch(null) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accent.primary,
                                contentColor = OledPureBlack
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1.4f)
                                .heightIn(min = 48.dp)
                                .testTag("settings_link_offline_folder_button")
                        ) {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (state.offlineModelsFolderUri == null) "Link Folder" else "Change",
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                        OutlinedButton(
                            onClick = onRescanOfflineFolder,
                            enabled = state.offlineModelsFolderUri != null && !state.offlineModelsScanning,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("settings_rescan_offline_folder_button")
                        ) {
                            Icon(
                                Icons.Rounded.Refresh,
                                contentDescription = "Rescan folder",
                                tint = if (state.offlineModelsFolderUri != null) accent.primary else OledTextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                "Rescan",
                                color = if (state.offlineModelsFolderUri != null) accent.primary else OledTextSecondary,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1
                            )
                        }
                        if (state.offlineModelsFolderUri != null) {
                            OutlinedButton(
                                onClick = onClearOfflineFolder,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_clear_offline_folder_button")
                            ) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = "Clear linked folder",
                                    tint = OledDangerRed,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    if (state.discoveredOfflineModels.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "AUTO-CONNECTED MODELS (${state.discoveredOfflineModels.size})",
                                style = MaterialTheme.typography.labelSmall,
                                color = accent.primary
                            )
                            state.discoveredOfflineModels.forEach { model ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0x22000000))
                                        .border(
                                            1.dp,
                                            (if (model.isUncensored) NeonRose else accent.primary).copy(alpha = 0.28f),
                                            RoundedCornerShape(10.dp)
                                        )
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                        Text(
                                            text = model.displayName,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = OledTextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${formatFileSize(model.sizeBytes)} • ${model.fileName}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = OledTextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    NeonPillBadge(
                                        text = if (model.isUncensored) "UNCENSORED" else "OFFLINE",
                                        color = if (model.isUncensored) NeonRose else accent.primary
                                    )
                                }
                            }
                        }
                    }
                }

                // 3. ECC Repo (affaan-m/ECC)
                SettingsDropdownSection(
                    icon = Icons.Rounded.Hub,
                    title = "ECC Repo (affaan-m/ECC)",
                    subtitle = "Agents, lifecycle hooks & AgentShield security",
                    badgeText = "$eccEnabledCount/$eccTotalCount ON",
                    badgeColor = accent.secondary,
                    expanded = expandedSection == SettingsSection.ECC,
                    accent = accent.secondary,
                    testTag = "settings_section_ecc",
                    onToggle = { toggleSection(SettingsSection.ECC) }
                ) {
                    Text(
                        text = "Everything Claude Code (affaan-m/ECC) injects specialized agent playbooks into KIZUNA's prompt harness and syncs the repo into /opt/ecc.",
                        style = MaterialTheme.typography.bodySmall,
                        color = OledTextSecondary
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0x2A000000))
                            .border(1.dp, accent.secondary.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Status", style = MaterialTheme.typography.labelSmall, color = OledTextSecondary)
                            Text(
                                text = state.eccStatus,
                                style = MaterialTheme.typography.bodySmall,
                                color = accent.secondary
                            )
                        }
                        if (state.eccSyncBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = accent.secondary,
                                strokeWidth = 2.dp
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onSyncEccRepo,
                            enabled = !state.eccSyncBusy,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accent.secondary,
                                contentColor = OledPureBlack
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1.2f)
                                .heightIn(min = 48.dp)
                                .testTag("settings_sync_ecc_button")
                        ) {
                            Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (state.eccSyncBusy) "Syncing…" else "Sync /opt/ecc",
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                        OutlinedButton(
                            onClick = onAddEccToProjects,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("settings_add_ecc_projects_button")
                        ) {
                            Icon(
                                Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = accent.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Projects", color = accent.primary, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.eccAgentsEnabled.entries.forEach { (agentName, enabled) ->
                            SettingToggle(
                                title = agentName,
                                subtitle = eccAgentDescriptions[agentName] ?: "ECC harness agent module.",
                                checked = enabled,
                                accent = accent.secondary,
                                testTag = "ecc_agent_switch_${agentName.lowercase().replace('-', '_')}",
                                onToggle = { onToggleEccAgent(agentName) }
                            )
                        }
                    }
                }

                // 4. Frosted Glass & Visual Studio
                SettingsDropdownSection(
                    icon = Icons.Rounded.Tune,
                    title = "Glass & Visual Studio",
                    subtitle = "Opacity, neon glow, aurora, grid & display",
                    badgeText = "${(state.glassOpacity * 100).roundToInt()}%",
                    badgeColor = accent.primary,
                    expanded = expandedSection == SettingsSection.VISUAL,
                    accent = accent.primary,
                    testTag = "settings_section_visual",
                    onToggle = { toggleSection(SettingsSection.VISUAL) }
                ) {
                    SettingSlider(
                        label = "Frosted Glass Opacity",
                        valueText = "${(state.glassOpacity * 100).roundToInt()}%",
                        value = state.glassOpacity,
                        range = 0.28f..0.96f,
                        accent = accent.primary,
                        testTag = "settings_glass_opacity_slider",
                        onChange = onGlassOpacityChange
                    )
                    SettingSlider(
                        label = "Neon Border Glow",
                        valueText = "${(state.glowIntensity * 100).roundToInt()}%",
                        value = state.glowIntensity,
                        range = 0.25f..1.0f,
                        accent = accent.primary,
                        testTag = "settings_glow_slider",
                        onChange = onGlowIntensityChange
                    )
                    SettingSlider(
                        label = "Backdrop Aurora Intensity",
                        valueText = "${(state.auroraIntensity * 200).roundToInt()}%",
                        value = state.auroraIntensity,
                        range = 0f..0.50f,
                        accent = accent.secondary,
                        testTag = "settings_aurora_slider",
                        onChange = onAuroraIntensityChange
                    )

                    SettingToggle("Cyberpunk Grid Overlay", "Subtle glowing grid behind frosted cards.", state.showBackdropGrid, accent.primary, "settings_grid_switch") { onToggleGrid() }
                    SettingToggle("Compact Chat Mode", "Tighter bubbles and slightly smaller text for long logs.", state.compactChatMode, accent.primary, "settings_compact_chat_switch") { onToggleCompactChat() }
                    SettingToggle("Show Mode & Reasoning Badges", "Displays S1/S2, reasoning depth, and provider tag on messages.", state.showModeBadges, accent.primary, "settings_badges_switch") { onToggleModeBadges() }
                    SettingToggle("Keep Screen Awake", "Prevents display sleep while chatting or using the avatar.", state.keepScreenAwake, accent.primary, "settings_keep_awake_switch") { onToggleKeepAwake() }
                }

                // 5. AI & Inference Engine
                SettingsDropdownSection(
                    icon = Icons.Rounded.Memory,
                    title = "AI & Inference Engine",
                    subtitle = "Reasoning, context, GPU layers & auto-failover",
                    badgeText = "${state.reasoningEffort.shortTag} • ${state.contextWindow}",
                    badgeColor = accent.secondary,
                    expanded = expandedSection == SettingsSection.ENGINE,
                    accent = accent.secondary,
                    testTag = "settings_section_engine",
                    onToggle = { toggleSection(SettingsSection.ENGINE) }
                ) {
                    Text("Default Reasoning Depth", style = MaterialTheme.typography.labelMedium, color = accent.primary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ReasoningEffort.entries.forEach { eff ->
                            val selected = eff == state.reasoningEffort
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(if (selected) accent.primary.copy(alpha = 0.25f) else Color(0x18FFFFFF))
                                    .border(1.dp, if (selected) accent.primary else Color(0x33FFFFFF), RoundedCornerShape(50))
                                    .clickable { onReasoningChange(eff) }
                                    .padding(horizontal = 12.dp, vertical = 7.dp)
                            ) {
                                Text(eff.label, style = MaterialTheme.typography.labelSmall, color = if (selected) accent.primary else OledTextPrimary)
                            }
                        }
                    }

                    Text("Context Window (n_ctx)", style = MaterialTheme.typography.labelMedium, color = accent.primary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        contextWindowOptions.forEach { ctx ->
                            val selected = ctx == state.contextWindow
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(if (selected) accent.secondary.copy(alpha = 0.25f) else Color(0x18FFFFFF))
                                    .border(1.dp, if (selected) accent.secondary else Color(0x33FFFFFF), RoundedCornerShape(50))
                                    .clickable { onContextWindowChange(ctx) }
                                    .padding(horizontal = 12.dp, vertical = 7.dp)
                            ) {
                                Text("$ctx", style = MaterialTheme.typography.labelSmall, color = if (selected) accent.secondary else OledTextPrimary)
                            }
                        }
                    }

                    SettingSlider(
                        label = "Temperature (Creativity)",
                        valueText = String.format(Locale.US, "%.2f", state.temperature),
                        value = state.temperature,
                        range = 0f..1.5f,
                        accent = accent.primary,
                        testTag = "settings_temp_slider",
                        onChange = onTemperatureChange
                    )
                    SettingSlider(
                        label = "Max Output Tokens",
                        valueText = "${state.maxOutputTokens}",
                        value = state.maxOutputTokens.toFloat(),
                        range = 128f..2048f,
                        accent = accent.primary,
                        testTag = "settings_max_tokens_slider",
                        onChange = { onMaxTokensChange(((it / 64f).roundToInt() * 64).coerceIn(128, 2048)) }
                    )
                    SettingSlider(
                        label = "Adreno 660 GPU Layers",
                        valueText = "${state.gpuLayers} / 12",
                        value = state.gpuLayers.toFloat(),
                        range = 0f..12f,
                        steps = 11,
                        accent = accent.primary,
                        testTag = "settings_gpu_layers_slider",
                        onChange = { onGpuLayersChange(it.roundToInt()) }
                    )
                    SettingSlider(
                        label = "Unfiltered Tone Slider",
                        valueText = "${(state.unfilteredSlider * 100).roundToInt()}%",
                        value = state.unfilteredSlider,
                        range = 0f..1f,
                        accent = accent.secondary,
                        testTag = "settings_unfiltered_slider",
                        onChange = onUnfilteredChange
                    )

                    SettingToggle("Auto-Failover Online Models", "Automatically roll over when an API runs out or stops.", state.autoFailoverEnabled, accent.primary, "settings_failover_switch") { onToggleAutoFailover() }
                    SettingToggle("Show Uncensored Models", "Include Uncensored Online & Offline buckets in Chat picker.", state.allowUncensoredModels, accent.secondary, "settings_uncensored_switch") { onToggleAllowUncensored() }
                    SettingToggle("Auto-Speak Replies (TTS)", "Read replies aloud automatically with avatar lip-sync.", state.autoSpeakReplies, accent.primary, "settings_autospeak_switch") { onToggleAutoSpeak() }
                }

                // 6. Privacy, Self-Heal & Reset
                SettingsDropdownSection(
                    icon = Icons.Rounded.Security,
                    title = "Privacy, Self-Heal & Reset",
                    subtitle = "Sandbox network, Sleep & Self-Heal, resets",
                    badgeText = if (state.sandboxNetworkEnabled) "NET ON" else "ISOLATED",
                    badgeColor = if (state.sandboxNetworkEnabled) NeonAmber else accent.primary,
                    expanded = expandedSection == SettingsSection.PRIVACY,
                    accent = accent.secondary,
                    testTag = "settings_section_privacy",
                    onToggle = { toggleSection(SettingsSection.PRIVACY) }
                ) {
                    SettingToggle("Build Sandbox Network Access", "Keep OFF for isolated offline builds inside the jail.", state.sandboxNetworkEnabled, accent.secondary, "settings_sandbox_net_switch") { onToggleSandboxNetwork() }

                    Button(
                        onClick = onTriggerSleep,
                        colors = ButtonDefaults.buttonColors(containerColor = accent.secondary, contentColor = OledPureBlack),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("settings_sleep_button")
                    ) {
                        Icon(Icons.Filled.Bedtime, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Enter Sleep & Self-Heal", fontWeight = FontWeight.Bold)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onResetSoul,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("settings_reset_soul_button")
                        ) {
                            Text("Reset Soul", color = accent.primary, style = MaterialTheme.typography.labelSmall)
                        }
                        OutlinedButton(
                            onClick = onResetAllSettings,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("settings_reset_all_button")
                        ) {
                            Icon(Icons.Rounded.RestartAlt, contentDescription = null, tint = OledDangerRed, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Reset All", color = OledDangerRed, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

                // 7. 24-Axis Soul Matrix
                SettingsDropdownSection(
                    icon = Icons.Rounded.Psychology,
                    title = "24-Axis Soul Matrix",
                    subtitle = "Emotional & vocal tone baseline sliders",
                    badgeText = "${state.soulValues.size} AXES",
                    badgeColor = accent.primary,
                    expanded = expandedSection == SettingsSection.SOUL,
                    accent = accent.primary,
                    testTag = "settings_section_soul",
                    onToggle = { toggleSection(SettingsSection.SOUL) }
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.soulValues.entries.forEach { (axis, value) ->
                            SettingSlider(
                                label = axis,
                                valueText = "${(value * 100).roundToInt()}%",
                                value = value,
                                range = 0f..1f,
                                accent = accent.primary,
                                testTag = "soul_slider_${axis.lowercase()}",
                                onChange = { onSoulAxisChange(axis, it) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsDropdownSection(
    icon: ImageVector,
    title: String,
    subtitle: String,
    badgeText: String,
    badgeColor: Color,
    expanded: Boolean,
    accent: Color,
    testTag: String,
    swatchDotColor: Color? = null,
    onToggle: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    FrostedNeonCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
        borderColor = accent.copy(alpha = if (expanded) 0.72f else 0.36f),
        tintColor = accent,
        tintStrength = if (expanded) 0.14f else 0.08f
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 64.dp)
                    .clickable(onClick = onToggle)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(accent.copy(alpha = 0.18f))
                        .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(11.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = OledTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = OledTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (swatchDotColor != null) {
                        Box(
                            modifier = Modifier
                                .size(11.dp)
                                .clip(CircleShape)
                                .background(swatchDotColor)
                                .border(1.dp, Color.White.copy(alpha = 0.55f), CircleShape)
                        )
                    }
                    NeonPillBadge(text = badgeText, color = badgeColor)
                    Icon(
                        imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (expanded) "Collapse $title" else "Expand $title",
                        tint = if (expanded) accent else OledTextSecondary
                    )
                }
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    content = content
                )
            }
        }
    }
}

private fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "Unknown size"
    val gb = bytes / (1024.0 * 1024.0 * 1024.0)
    return if (gb >= 1.0) {
        String.format(Locale.US, "%.2f GB", gb)
    } else {
        val mb = bytes / (1024.0 * 1024.0)
        String.format(Locale.US, "%.0f MB", mb)
    }
}

@Composable
private fun HsvColorWheel(
    hue: Float,
    saturation: Float,
    brightness: Float,
    modifier: Modifier = Modifier,
    onColorPicked: (hue: Float, sat: Float) -> Unit
) {
    val sweepColors = remember {
        listOf(
            Color(0xFFFF0000),
            Color(0xFFFFFF00),
            Color(0xFF00FF00),
            Color(0xFF00FFFF),
            Color(0xFF0000FF),
            Color(0xFFFF00FF),
            Color(0xFFFF0000)
        )
    }

    fun pickFromOffset(offset: Offset, width: Float, height: Float) {
        val cx = width / 2f
        val cy = height / 2f
        val radius = minOf(cx, cy) - 10f
        if (radius <= 0f) return
        val dx = offset.x - cx
        val dy = offset.y - cy
        val dist = hypot(dx, dy).coerceAtMost(radius)
        val angleDeg = ((atan2(dy, dx) * 180.0 / PI).toFloat() + 360f) % 360f
        val sat = (dist / radius).coerceIn(0f, 1f)
        onColorPicked(angleDeg, sat)
    }

    Box(
        modifier = modifier
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    pickFromOffset(offset, size.width.toFloat(), size.height.toFloat())
                }
            }
            .pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    change.consume()
                    pickFromOffset(change.position, size.width.toFloat(), size.height.toFloat())
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val radius = minOf(cx, cy) - 10f
            val center = Offset(cx, cy)

            drawCircle(
                brush = Brush.sweepGradient(sweepColors, center = center),
                radius = radius,
                center = center
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White, Color.Transparent),
                    center = center,
                    radius = radius
                ),
                radius = radius,
                center = center
            )
            if (brightness < 0.99f) {
                drawCircle(
                    color = Color.Black.copy(alpha = (1f - brightness).coerceIn(0f, 0.72f)),
                    radius = radius,
                    center = center
                )
            }
            drawCircle(
                color = Color.White.copy(alpha = 0.35f),
                radius = radius,
                center = center,
                style = Stroke(width = 3f)
            )

            val rad = hue * PI / 180.0
            val tx = cx + (cos(rad) * radius * saturation).toFloat()
            val ty = cy + (sin(rad) * radius * saturation).toFloat()
            val picked = Color(AndroidColor.HSVToColor(floatArrayOf(hue, saturation, brightness)))
            drawCircle(color = Color.Black.copy(alpha = 0.7f), radius = 18f, center = Offset(tx, ty))
            drawCircle(color = picked, radius = 13f, center = Offset(tx, ty))
            drawCircle(color = Color.White, radius = 15f, center = Offset(tx, ty), style = Stroke(width = 3f))
        }
    }
}

@Composable
private fun SettingSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    accent: Color,
    testTag: String,
    steps: Int = 0,
    onChange: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = OledTextPrimary)
            Text(valueText, style = MaterialTheme.typography.labelSmall, color = accent)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            steps = steps,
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
private fun SettingToggle(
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
            .padding(horizontal = 12.dp, vertical = 9.dp),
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
