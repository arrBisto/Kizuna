package com.kizuna.agent.ui.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.Biotech
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.DataObject
import androidx.compose.material.icons.rounded.DeviceThermostat
import androidx.compose.material.icons.rounded.FolderSpecial
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Healing
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.kizuna.agent.state.KizunaRoute
import com.kizuna.agent.state.KizunaUiState
import com.kizuna.agent.ui.theme.FrostedNeonCard
import com.kizuna.agent.ui.theme.KizunaDisplayFont
import com.kizuna.agent.ui.theme.KizunaOledBackdrop
import com.kizuna.agent.ui.theme.LocalKizunaAccent
import com.kizuna.agent.ui.theme.NeonAmber
import com.kizuna.agent.ui.theme.NeonBlue
import com.kizuna.agent.ui.theme.NeonCrimson
import com.kizuna.agent.ui.theme.NeonCyan
import com.kizuna.agent.ui.theme.NeonEmerald
import com.kizuna.agent.ui.theme.NeonGold
import com.kizuna.agent.ui.theme.NeonIndigo
import com.kizuna.agent.ui.theme.NeonLime
import com.kizuna.agent.ui.theme.NeonMagenta
import com.kizuna.agent.ui.theme.NeonOrange
import com.kizuna.agent.ui.theme.NeonPillBadge
import com.kizuna.agent.ui.theme.NeonRose
import com.kizuna.agent.ui.theme.NeonSky
import com.kizuna.agent.ui.theme.NeonTeal
import com.kizuna.agent.ui.theme.NeonViolet
import com.kizuna.agent.ui.theme.OledDangerRed
import com.kizuna.agent.ui.theme.OledSuccessGreen
import com.kizuna.agent.ui.theme.OledTextPrimary
import com.kizuna.agent.ui.theme.OledTextSecondary

private data class LauncherTile(
    val route: KizunaRoute,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val tint: Color,
    val tag: String
)

private val launcherTiles = listOf(
    LauncherTile(KizunaRoute.CHAT, "Chat", "S1/S2 Hybrid Brain", Icons.Rounded.Forum, NeonCyan, "launcher_tab_chat"),
    LauncherTile(KizunaRoute.AVATAR, "Avatar", "3D VRM After-Hours", Icons.Rounded.ViewInAr, NeonEmerald, "launcher_tab_avatar"),
    LauncherTile(KizunaRoute.BOTS_SWARM, "Swarm", "1→2→3→4 Agents", Icons.Rounded.Hub, NeonViolet, "launcher_tab_swarm"),
    LauncherTile(KizunaRoute.BOT_CREATOR, "Bot Studio", "Build Custom Bots", Icons.Rounded.SmartToy, NeonOrange, "launcher_tab_bot_creator"),
    LauncherTile(KizunaRoute.PROJECTS, "Projects", "Local & GitHub Repos", Icons.Rounded.FolderSpecial, NeonGold, "launcher_tab_projects"),
    LauncherTile(KizunaRoute.TERMINAL, "Terminal", "Debian & Sandbox", Icons.Rounded.Terminal, NeonCrimson, "launcher_tab_terminal"),
    LauncherTile(KizunaRoute.SKILLS, "Skills", "ECC & Rig Playbooks", Icons.Rounded.AutoAwesome, NeonAmber, "launcher_tab_skills"),
    LauncherTile(KizunaRoute.LUA_PLUGINS, "Plugins", "Lua 5.4 & Native Ext", Icons.Rounded.DataObject, NeonMagenta, "launcher_tab_plugins"),
    LauncherTile(KizunaRoute.RAG_MEMORY, "Memory", "9-Domain sdot RAG", Icons.Rounded.Psychology, NeonTeal, "launcher_tab_memory"),
    LauncherTile(KizunaRoute.VAULT_GITHUB, "Vault", "TEE & GitHub Sync", Icons.Rounded.Shield, NeonLime, "launcher_tab_vault"),
    LauncherTile(KizunaRoute.API_MODELS, "API Models", "Tokens & Auto-Failover", Icons.Rounded.CloudQueue, NeonIndigo, "launcher_tab_api_models"),
    LauncherTile(KizunaRoute.REA_CRAFT, "REA & Craft", "MCP & SSIM Visual QA", Icons.Rounded.Compare, NeonRose, "launcher_tab_rea_craft"),
    LauncherTile(KizunaRoute.SENSES_LAB, "Lab", "Math, ELF & Net", Icons.Rounded.Biotech, NeonBlue, "launcher_tab_lab"),
    LauncherTile(KizunaRoute.SETTINGS, "Settings", "Soul Matrix & Theme", Icons.Rounded.Tune, NeonSky, "launcher_tab_settings")
)

@Composable
fun LauncherGrid(
    state: KizunaUiState,
    onNavigate: (KizunaRoute) -> Unit,
    onSleepClick: () -> Unit
) {
    val accent = LocalKizunaAccent.current
    val tel = state.telemetry
    val tempColor = if (tel.socTempC >= 43f) OledDangerRed else NeonEmerald

    KizunaOledBackdrop(ambientIntensity = 0.28f, showSubtleGrid = true) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp)
                .widthIn(max = 620.dp)
                .align(Alignment.TopCenter)
        ) {
            Spacer(modifier = Modifier.height(10.dp))

            // Cinematic Hero Companion Header Card
            FrostedNeonCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 128.dp),
                borderColor = NeonEmerald.copy(alpha = 0.72f),
                tintColor = NeonEmerald,
                tintStrength = 0.16f,
                shape = RoundedCornerShape(22.dp),
                onClick = { onNavigate(KizunaRoute.AVATAR) }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 128.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 16.dp, top = 14.dp, bottom = 14.dp, end = 6.dp),
                        verticalArrangement = Arrangement.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "KIZUNA",
                                style = MaterialTheme.typography.displaySmall.copy(
                                    fontFamily = KizunaDisplayFont,
                                    fontSize = 22.sp,
                                    letterSpacing = 4.sp,
                                    shadow = Shadow(
                                        color = NeonEmerald.copy(alpha = 0.7f),
                                        offset = Offset.Zero,
                                        blurRadius = 18f
                                    )
                                ),
                                color = OledTextPrimary,
                                maxLines = 1
                            )
                            // Sleek beveled emerald Self-Heal pill
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(50))
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(
                                                NeonEmerald.copy(alpha = 0.28f),
                                                NeonTeal.copy(alpha = 0.14f)
                                            )
                                        )
                                    )
                                    .border(
                                        width = 1.dp,
                                        brush = Brush.horizontalGradient(
                                            listOf(
                                                NeonEmerald.copy(alpha = 0.90f),
                                                Color.White.copy(alpha = 0.45f),
                                                NeonTeal.copy(alpha = 0.75f)
                                            )
                                        ),
                                        shape = RoundedCornerShape(50)
                                    )
                                    .clickable(onClick = onSleepClick)
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                                    .testTag("launcher_sleep_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Healing,
                                        contentDescription = "Start Self-Heal & Sleep Consolidation",
                                        tint = NeonEmerald,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = "HEAL",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 1.sp
                                        ),
                                        color = OledTextPrimary,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "${tel.archetype}  •  ${tel.mood}",
                            style = MaterialTheme.typography.bodySmall,
                            color = NeonEmerald.copy(alpha = 0.92f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        NeonPillBadge(
                            text = if (tel.nativeLoaded) "ARM64 NATIVE" else "PREVIEW BRIDGE",
                            color = if (tel.nativeLoaded) OledSuccessGreen else accent.primary
                        )
                    }

                    // User's custom anime portrait floating inside hero frosted card
                    Box(
                        modifier = Modifier
                            .width(108.dp)
                            .height(126.dp)
                            .padding(end = 6.dp, top = 4.dp),
                        contentAlignment = Alignment.BottomEnd
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_kizuna_bust),
                            contentDescription = "KIZUNA avatar preview",
                            contentScale = ContentScale.Crop,
                            alignment = Alignment.TopCenter,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Frosted Glass Live Telemetry Strip
            FrostedNeonCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = accent.primary.copy(alpha = 0.50f),
                tintColor = accent.primary,
                tintStrength = 0.11f,
                shape = RoundedCornerShape(14.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TelemetryChip(
                        icon = Icons.Rounded.DeviceThermostat,
                        value = "${tel.socTempC.toInt()}°C",
                        tint = tempColor
                    )
                    TelemetryChip(
                        icon = Icons.Rounded.Memory,
                        value = "${tel.rssMb}MB",
                        tint = NeonCyan
                    )
                    TelemetryChip(
                        icon = if (tel.charging) Icons.Rounded.BatteryChargingFull else Icons.Rounded.BatteryStd,
                        value = "${tel.batteryPct}%",
                        tint = if (tel.batteryPct <= 20) OledDangerRed else NeonEmerald
                    )
                    Text(
                        text = "C4-7:${tel.perfThreads} BG:${tel.bgThreads}",
                        style = MaterialTheme.typography.labelSmall,
                        color = OledTextSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Symmetrical 2x7 (14-tab) HD Multi-Tinted Frosted Neon Glass Grid
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                itemsIndexed(launcherTiles, key = { _, item -> item.route.name }) { index, tile ->
                    val reveal = remember { Animatable(0f) }
                    LaunchedEffect(tile.route) {
                        reveal.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(
                                durationMillis = 320,
                                delayMillis = index * 32,
                                easing = FastOutSlowInEasing
                            )
                        )
                    }

                    FrostedNeonCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1.56f)
                            .graphicsLayer {
                                alpha = reveal.value
                                translationY = (1f - reveal.value) * 18f
                            }
                            .testTag(tile.tag),
                        borderColor = tile.tint.copy(alpha = 0.80f),
                        tintColor = tile.tint,
                        tintStrength = 0.20f,
                        shape = RoundedCornerShape(20.dp),
                        borderWidth = 1.25.dp,
                        onClick = { onNavigate(tile.route) }
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                // Glowing frosted icon squircle
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(
                                            Brush.linearGradient(
                                                listOf(
                                                    tile.tint.copy(alpha = 0.34f),
                                                    tile.tint.copy(alpha = 0.12f)
                                                )
                                            )
                                        )
                                        .border(
                                            1.dp,
                                            Brush.linearGradient(
                                                listOf(
                                                    Color.White.copy(alpha = 0.45f),
                                                    tile.tint.copy(alpha = 0.85f)
                                                )
                                            ),
                                            RoundedCornerShape(14.dp)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = tile.icon,
                                        contentDescription = tile.title,
                                        tint = tile.tint,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }

                                // Tiny glowing status dot in top-right corner
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(tile.tint.copy(alpha = 0.88f))
                                )
                            }

                            Column {
                                Text(
                                    text = tile.title,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        shadow = Shadow(
                                            color = tile.tint.copy(alpha = 0.45f),
                                            offset = Offset.Zero,
                                            blurRadius = 10f
                                        )
                                    ),
                                    color = OledTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = tile.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = tile.tint.copy(alpha = 0.85f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TelemetryChip(
    icon: ImageVector,
    value: String,
    tint: Color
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
