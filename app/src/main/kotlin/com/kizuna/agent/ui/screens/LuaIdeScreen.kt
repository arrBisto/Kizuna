package com.kizuna.agent.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kizuna.agent.harness.AgentPlugin
import com.kizuna.agent.state.KizunaUiState
import com.kizuna.agent.ui.theme.FrostedNeonCard
import com.kizuna.agent.ui.theme.KizunaOledBackdrop
import com.kizuna.agent.ui.theme.KizunaTopBar
import com.kizuna.agent.ui.theme.LocalKizunaAccent
import com.kizuna.agent.ui.theme.NeonPillBadge
import com.kizuna.agent.ui.theme.OledPureBlack
import com.kizuna.agent.ui.theme.OledTextPrimary
import com.kizuna.agent.ui.theme.OledTextSecondary

private const val DEFAULT_LUA_SNIPPET = """-- Sandboxed Lua 5.4 VM (kizuna.* Host API)
-- Raw secrets are never exposed; use vault:// aliases.
local t = kizuna.telemetry()
return "Active archetype: " .. tostring(t.archetype or "Cold Operator")
"""

@Composable
fun LuaIdeScreen(
    state: KizunaUiState,
    plugins: List<AgentPlugin>,
    onEvalLua: (String) -> Unit,
    onTogglePlugin: (String) -> Unit,
    onHomeClick: () -> Unit
) {
    val accent = LocalKizunaAccent.current
    var script by remember { mutableStateOf(DEFAULT_LUA_SNIPPET) }

    KizunaOledBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            KizunaTopBar(
                title = "PLUGINS & LUA",
                subtitle = "LUA 5.4 + NATIVE EXTENSIONS",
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
                // Lua 5.4 Editor
                FrostedNeonCard(borderColor = accent.primary.copy(alpha = 0.6f)) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Lua 5.4 Sandbox Editor", style = MaterialTheme.typography.titleMedium)
                            NeonPillBadge(text = "BROKERED HTTP ONLY", color = accent.secondary)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = script,
                            onValueChange = { script = it },
                            textStyle = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace,
                                color = OledTextPrimary
                            ),
                            minLines = 5,
                            maxLines = 9,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("lua_editor_input"),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = accent.primary,
                                unfocusedBorderColor = Color(0x33FFFFFF),
                                cursorColor = accent.primary
                            )
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = { onEvalLua(script) },
                            colors = ButtonDefaults.buttonColors(containerColor = accent.primary, contentColor = OledPureBlack),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("lua_run_button")
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Run Script", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // Output console
                FrostedNeonCard(borderColor = accent.secondary.copy(alpha = 0.45f), fillColor = Color(0xE005070B)) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("VM Output", style = MaterialTheme.typography.labelSmall, color = accent.secondary)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = state.luaOutput,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = OledTextPrimary
                        )
                    }
                }

                // Bundled Native Extension Slot (SELinux nativeLibraryDir)
                FrostedNeonCard(borderColor = accent.primary.copy(alpha = 0.42f)) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("Bundled Native Extensions (libkizuna_ext_*.so)", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Scanned read-only from nativeLibraryDir with zero raw Vault access.",
                            style = MaterialTheme.typography.bodySmall,
                            color = OledTextSecondary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = state.extensionsJson.ifBlank { "[]" },
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = accent.primary
                        )
                    }
                }

                // Microkernel Plugin Toggles
                Text("Microkernel Plugins", style = MaterialTheme.typography.titleMedium, color = OledTextPrimary)
                plugins.forEach { plugin ->
                    FrostedNeonCard(borderColor = if (plugin.enabled) accent.primary.copy(alpha = 0.5f) else Color(0x24FFFFFF)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(plugin.displayName, style = MaterialTheme.typography.bodyMedium)
                                Text(plugin.description, style = MaterialTheme.typography.bodySmall, color = OledTextSecondary)
                            }
                            Switch(
                                checked = plugin.enabled,
                                onCheckedChange = { onTogglePlugin(plugin.id) },
                                modifier = Modifier.testTag("plugin_switch_${plugin.id}"),
                                colors = SwitchDefaults.colors(checkedThumbColor = OledPureBlack, checkedTrackColor = accent.primary)
                            )
                        }
                    }
                }
            }
        }
    }
}
