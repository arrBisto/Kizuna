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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.kizuna.agent.state.KizunaUiState
import com.kizuna.agent.ui.theme.FrostedNeonCard
import com.kizuna.agent.ui.theme.KizunaOledBackdrop
import com.kizuna.agent.ui.theme.KizunaTopBar
import com.kizuna.agent.ui.theme.LocalKizunaAccent
import com.kizuna.agent.ui.theme.NeonPillBadge
import com.kizuna.agent.ui.theme.OledPureBlack
import com.kizuna.agent.ui.theme.OledTextPrimary
import com.kizuna.agent.ui.theme.OledTextSecondary

@Composable
fun LabScreen(
    state: KizunaUiState,
    onRunMath: (String) -> Unit,
    onRunElf: (String) -> Unit,
    onRunHex: (String) -> Unit,
    onRunNet: () -> Unit,
    onToggleMic: () -> Unit,
    onHomeClick: () -> Unit
) {
    val accent = LocalKizunaAccent.current
    var mathExpr by remember { mutableStateOf("sin(pi / 4) * 144 + sqrt(81)") }
    var binaryPath by remember { mutableStateOf("/system/lib64/libc.so") }

    KizunaOledBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            KizunaTopBar(
                title = "SENSES & LAB",
                subtitle = "MATH • ELF/HEX • NET • SENSORS",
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
                // Eyes/Ears live status
                FrostedNeonCard(borderColor = accent.primary.copy(alpha = 0.45f)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Eyes & Ears Live Status", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Duplex Mic: ${if (state.duplexMicLocked) "LIVE (AEC+NS)" else "Standby"} • Vision: 512×512 zero-copy ready",
                                style = MaterialTheme.typography.bodySmall,
                                color = OledTextSecondary
                            )
                        }
                        OutlinedButton(
                            onClick = onToggleMic,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("lab_toggle_mic_button")
                        ) {
                            Text(if (state.duplexMicLocked) "Mute" else "Arm Mic", color = accent.primary)
                        }
                    }
                }

                // Math & Physics Evaluator
                FrostedNeonCard(borderColor = accent.primary.copy(alpha = 0.55f)) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        NeonPillBadge(text = "Z3 / EXPRTK / EIGEN3", color = accent.primary)
                        NeonTextField(mathExpr, { mathExpr = it }, "Math expression", "lab_math_input")
                        Button(
                            onClick = { onRunMath(mathExpr) },
                            colors = ButtonDefaults.buttonColors(containerColor = accent.primary, contentColor = OledPureBlack),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("lab_eval_math_button")
                        ) {
                            Text("Evaluate Expression", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // Read-Only ELF / Hex Inspector
                FrostedNeonCard(borderColor = accent.secondary.copy(alpha = 0.52f)) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        NeonPillBadge(text = "READ-ONLY ELF / DWARF / HEX", color = accent.secondary)
                        NeonTextField(binaryPath, { binaryPath = it }, "Target binary path", "lab_elf_path_input")
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onRunElf(binaryPath) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("lab_inspect_elf_button")
                            ) {
                                Text("Inspect ELF", color = OledTextPrimary)
                            }
                            OutlinedButton(
                                onClick = { onRunHex(binaryPath) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("lab_hex_dump_button")
                            ) {
                                Text("Hex Dump", color = OledTextPrimary)
                            }
                        }
                    }
                }

                // Network / USB-OTG Diagnostics
                OutlinedButton(
                    onClick = onRunNet,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("lab_net_diag_button")
                ) {
                    Text("Scan Network & USB-OTG Interfaces", color = accent.primary)
                }

                // Output panel
                FrostedNeonCard(borderColor = accent.primary.copy(alpha = 0.45f), fillColor = Color(0xE605080D)) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("Diagnostic Output", style = MaterialTheme.typography.labelSmall, color = accent.primary)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = state.labOutput,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = OledTextPrimary
                        )
                    }
                }
            }
        }
    }
}
