package com.kizuna.agent.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DeviceThermostat
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kizuna.agent.state.KizunaRoute
import com.kizuna.agent.state.KizunaUiState
import com.kizuna.agent.ui.theme.FrostedNeonCard
import com.kizuna.agent.ui.theme.KizunaOledBackdrop
import com.kizuna.agent.ui.theme.LocalKizunaAccent
import com.kizuna.agent.ui.theme.NeonPillBadge
import com.kizuna.agent.ui.theme.OledDangerRed
import com.kizuna.agent.ui.theme.OledSuccessGreen
import com.kizuna.agent.ui.theme.OledTextPrimary
import com.kizuna.agent.ui.theme.OledTextSecondary

private data class LauncherTile(
    val route: KizunaRoute,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val tag: String
)

private val launcherTiles = listOf(
    LauncherTile(KizunaRoute.CHAT, "Chat", "S1/S2 Hybrid Brain", Icons.AutoMirrored.Filled.Chat, "launcher_tab_chat"),
    LauncherTile(KizunaRoute.AVATAR, "Avatar", "3D VRM After-Hours", Icons.Filled.Face, "launcher_tab_avatar"),
    LauncherTile(KizunaRoute.BOTS_SWARM, "Swarm", "1→2→3→4 Agents", Icons.Filled.Hub, "launcher_tab_swarm"),
    LauncherTile(KizunaRoute.TERMINAL, "Terminal", "Debian & Sandbox", Icons.Filled.Terminal, "launcher_tab_terminal"),
    LauncherTile(KizunaRoute.SKILLS, "Skills", "ECC & Rig Playbooks", Icons.Filled.AutoAwesome, "launcher_tab_skills"),
    LauncherTile(KizunaRoute.LUA_PLUGINS, "Plugins", "Lua 5.4 & Native Ext", Icons.Filled.Code, "launcher_tab_plugins"),
    LauncherTile(KizunaRoute.RAG_MEMORY, "Memory", "9-Domain sdot RAG", Icons.Filled.Psychology, "launcher_tab_memory"),
    LauncherTile(KizunaRoute.VAULT_GITHUB, "Vault", "TEE & GitHub Sync", Icons.Filled.Security, "launcher_tab_vault"),
    LauncherTile(KizunaRoute.SENSES_LAB, "Lab", "Math, ELF & Net", Icons.Filled.Science, "launcher_tab_lab"),
    LauncherTile(KizunaRoute.SETTINGS, "Settings", "Soul Matrix & Theme", Icons.Filled.Settings, "launcher_tab_settings")
)

@Composable
fun LauncherGrid(
    state: KizunaUiState,
    onNavigate: (KizunaRoute) -> Unit,
    onSleepClick: () -> Unit
) {
    val accent = LocalKizunaAccent.current
    val tel = state.telemetry
    val tempColor = if (tel.socTempC >= 43f) OledDangerRed else accent.primary

    KizunaOledBackdrop(ambientIntensity = 0.18f) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .widthIn(max = 600.dp)
                .align(Alignment.TopCenter)
        ) {
            // Top Brand Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "KIZUNA",
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontSize = 24.sp,
                            letterSpacing = 5.sp
                        ),
                        color = OledTextPrimary
                    )
                    Text(
                        text = "${tel.archetype} • ${tel.mood}",
                        style = MaterialTheme.typography.labelSmall,
                        color = accent.primary
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    NeonPillBadge(
                        text = if (tel.nativeLoaded) "ARM64 NATIVE" else "PREVIEW BRIDGE",
                        color = if (tel.nativeLoaded) OledSuccessGreen else accent.secondary
                    )
                    IconButton(
                        onClick = onSleepClick,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("launcher_sleep_button")
                            .clip(CircleShape)
                            .background(accent.secondary.copy(alpha = 0.14f))
                            .border(1.dp, accent.secondary.copy(alpha = 0.55f), CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Bedtime,
                            contentDescription = "Start Sleep & Self-Heal",
                            tint = accent.secondary
                        )
                    }
                }
            }

            // Live Hardware Telemetry Bar
            FrostedNeonCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = accent.primary.copy(alpha = 0.38f),
                shape = RoundedCornerShape(14.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TelemetryChip(
                        icon = Icons.Filled.DeviceThermostat,
                        value = "${tel.socTempC.toInt()}°C",
                        tint = tempColor
                    )
                    TelemetryChip(
                        icon = Icons.Filled.Memory,
                        value = "${tel.rssMb}MB",
                        tint = accent.primary
                    )
                    TelemetryChip(
                        icon = if (tel.charging) Icons.Filled.BatteryChargingFull else Icons.Filled.BatteryStd,
                        value = "${tel.batteryPct}%",
                        tint = if (tel.batteryPct <= 20) OledDangerRed else OledSuccessGreen
                    )
                    Text(
                        text = "C4-7:${tel.perfThreads} BG:${tel.bgThreads}",
                        style = MaterialTheme.typography.labelSmall,
                        color = OledTextSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Symmetrical 2x5 (10-tab) Frosted Neon Grid
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                items(launcherTiles, key = { it.route.name }) { tile ->
                    FrostedNeonCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1.48f)
                            .testTag(tile.tag),
                        borderColor = accent.primary.copy(alpha = 0.56f),
                        onClick = { onNavigate(tile.route) }
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        Brush.linearGradient(
                                            listOf(
                                                accent.primary.copy(alpha = 0.22f),
                                                accent.secondary.copy(alpha = 0.10f)
                                            )
                                        )
                                    )
                                    .border(
                                        1.dp,
                                        accent.primary.copy(alpha = 0.5f),
                                        RoundedCornerShape(12.dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = tile.icon,
                                    contentDescription = tile.title,
                                    tint = accent.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }

                            Column {
                                Text(
                                    text = tile.title,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = OledTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = tile.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = OledTextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

@Composable
private fun TelemetryChip(
    icon: ImageVector,
    value: String,
    tint: androidx.compose.ui.graphics.Color
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = OledTextPrimary
        )
    }
}
