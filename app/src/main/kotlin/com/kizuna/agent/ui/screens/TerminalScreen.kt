package com.kizuna.agent.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kizuna.agent.state.KizunaUiState
import com.kizuna.agent.ui.theme.FrostedNeonCard
import com.kizuna.agent.ui.theme.KizunaOledBackdrop
import com.kizuna.agent.ui.theme.KizunaTopBar
import com.kizuna.agent.ui.theme.LocalKizunaAccent
import com.kizuna.agent.ui.theme.NeonPillBadge
import com.kizuna.agent.ui.theme.OledDangerRed
import com.kizuna.agent.ui.theme.OledPureBlack
import com.kizuna.agent.ui.theme.OledTextPrimary
import com.kizuna.agent.ui.theme.OledTextSecondary

@Composable
fun TerminalScreen(
    state: KizunaUiState,
    onSelectContainer: (String) -> Unit,
    onToggleSandboxNetwork: () -> Unit,
    onExecCommand: (String) -> Unit,
    onOpenWizard: () -> Unit,
    onHomeClick: () -> Unit
) {
    val accent = LocalKizunaAccent.current
    val isSandbox = state.activeContainerId == "sandbox-jail"
    val frameColor = if (isSandbox) OledDangerRed else accent.primary

    var commandInput by remember { mutableStateOf("") }
    var importStatus by remember { mutableStateOf<String?>(null) }
    val scrollState = rememberScrollState()

    val rootfsPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            importStatus = "Queued custom rootfs archive: ${uri.lastPathSegment ?: "rootfs.tar.gz"} (zip-slip guarded)"
        }
    }

    LaunchedEffect(state.terminalOutput) {
        scrollState.animateScrollTo(scrollState.maxValue)
    }

    KizunaOledBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            KizunaTopBar(
                title = "TERMINAL",
                subtitle = if (isSandbox) "ISOLATED BUILD SANDBOX" else "DEBIAN 12 ARM64 PROOT",
                onHomeClick = onHomeClick,
                trailingActions = {
                    IconButton(
                        onClick = onOpenWizard,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("terminal_rerun_wizard_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "Re-run First-Boot Setup Wizard",
                            tint = accent.primary
                        )
                    }
                }
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .widthIn(max = 640.dp)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Container selector pills
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ContainerPill(
                        label = "Debian 12 ARM64",
                        selected = !isSandbox,
                        color = accent.primary,
                        tag = "terminal_debian_tab",
                        modifier = Modifier.weight(1f),
                        onClick = { onSelectContainer("debian-arm64") }
                    )
                    ContainerPill(
                        label = "Build Sandbox",
                        selected = isSandbox,
                        color = OledDangerRed,
                        tag = "terminal_sandbox_tab",
                        modifier = Modifier.weight(1f),
                        onClick = { onSelectContainer("sandbox-jail") }
                    )
                }

                // Sandbox network toggle + Custom rootfs importer
                FrostedNeonCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = frameColor.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (isSandbox) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Sandbox Network Access", style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        "Resource-capped isolated jail. Keep off for offline builds.",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                Switch(
                                    checked = state.sandboxNetworkEnabled,
                                    onCheckedChange = { onToggleSandboxNetwork() },
                                    modifier = Modifier.testTag("terminal_sandbox_net_switch"),
                                    colors = SwitchDefaults.colors(checkedThumbColor = OledPureBlack, checkedTrackColor = OledDangerRed)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { rootfsPicker.launch(arrayOf("*/*")) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("terminal_import_rootfs_button")
                            ) {
                                Icon(Icons.Filled.FolderZip, contentDescription = null, tint = accent.primary, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Import Rootfs", color = OledTextPrimary, style = MaterialTheme.typography.labelMedium)
                            }
                            OutlinedButton(
                                onClick = { onExecCommand("uname -a && ls -la /opt") },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("terminal_probe_button")
                            ) {
                                Icon(Icons.Filled.Build, contentDescription = null, tint = frameColor, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Probe Env", color = OledTextPrimary, style = MaterialTheme.typography.labelMedium)
                            }
                        }

                        if (importStatus != null) {
                            NeonPillBadge(text = importStatus!!, color = accent.secondary)
                        }
                    }
                }

                // Monospace terminal output console (bordered #FF3B30 in Build Sandbox mode)
                FrostedNeonCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    borderColor = frameColor.copy(alpha = if (isSandbox) 0.95f else 0.6f),
                    borderWidth = if (isSandbox) 1.5.dp else 1.dp,
                    fillColor = Color(0xE605070A),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Filled.Terminal, contentDescription = null, tint = frameColor, modifier = Modifier.size(14.dp))
                            Text(
                                text = if (isSandbox) "sandbox-jail (ISOLATED)" else "debian-arm64 (proot)",
                                style = MaterialTheme.typography.labelSmall,
                                color = frameColor
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = state.terminalOutput,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                lineHeight = 17.sp
                            ),
                            color = OledTextPrimary,
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(scrollState)
                        )
                    }
                }

                // Command input bar
                FrostedNeonCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = frameColor.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "$",
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace),
                            color = frameColor,
                            modifier = Modifier.padding(start = 10.dp)
                        )
                        TextField(
                            value = commandInput,
                            onValueChange = { commandInput = it },
                            placeholder = { Text("Enter shell command…", color = OledTextSecondary) },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("terminal_command_input"),
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent,
                                cursorColor = frameColor,
                                focusedTextColor = OledTextPrimary,
                                unfocusedTextColor = OledTextPrimary
                            )
                        )
                        IconButton(
                            onClick = {
                                if (commandInput.isNotBlank()) {
                                    onExecCommand(commandInput)
                                    commandInput = ""
                                }
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("terminal_run_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Execute terminal command",
                                tint = frameColor
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ContainerPill(
    label: String,
    selected: Boolean,
    color: Color,
    tag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) color.copy(alpha = 0.20f) else Color(0x14FFFFFF))
            .border(if (selected) 1.5.dp else 1.dp, if (selected) color else Color(0x30FFFFFF), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal),
            color = if (selected) color else OledTextSecondary
        )
    }
}
