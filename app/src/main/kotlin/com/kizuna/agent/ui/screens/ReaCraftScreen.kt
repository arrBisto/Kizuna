package com.kizuna.agent.ui.screens

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kizuna.agent.state.KizunaUiState
import com.kizuna.agent.ui.theme.FrostedNeonCard
import com.kizuna.agent.ui.theme.KizunaDisplayFont
import com.kizuna.agent.ui.theme.KizunaOledBackdrop
import com.kizuna.agent.ui.theme.KizunaTopBar
import com.kizuna.agent.ui.theme.NeonAmber
import com.kizuna.agent.ui.theme.NeonCyan
import com.kizuna.agent.ui.theme.NeonEmerald
import com.kizuna.agent.ui.theme.NeonPillBadge
import com.kizuna.agent.ui.theme.NeonRose
import com.kizuna.agent.ui.theme.OledDangerRed
import com.kizuna.agent.ui.theme.OledPureBlack
import com.kizuna.agent.ui.theme.OledTextPrimary
import com.kizuna.agent.ui.theme.OledTextSecondary
import java.util.Locale

@Composable
fun ReaCraftScreen(
    state: KizunaUiState,
    onRunElf: (String) -> Unit,
    onRunHex: (String) -> Unit,
    onRunMcpCheck: (String) -> Unit,
    onCompareImages: (Uri, Uri, String, String) -> Unit,
    onOpenLab: () -> Unit,
    onHomeClick: () -> Unit
) {
    val context = LocalContext.current
    var binaryPath by remember { mutableStateOf("/system/lib64/libc.so") }
    var mcpCmd by remember { mutableStateOf("ls -la /opt/rea") }
    var refUri by remember { mutableStateOf<Uri?>(null) }
    var refName by remember { mutableStateOf("Select reference") }
    var candUri by remember { mutableStateOf<Uri?>(null) }
    var candName by remember { mutableStateOf("Select candidate") }

    fun queryName(uri: Uri): String {
        var name = uri.lastPathSegment ?: "image"
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) name = c.getString(idx) ?: name
                }
            }
        }
        return name
    }

    val refPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            refUri = uri
            refName = queryName(uri)
        }
    }
    val candPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            candUri = uri
            candName = queryName(uri)
        }
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = NeonRose,
        unfocusedBorderColor = NeonRose.copy(alpha = 0.35f),
        focusedLabelColor = NeonRose,
        unfocusedLabelColor = OledTextSecondary,
        focusedTextColor = OledTextPrimary,
        unfocusedTextColor = OledTextPrimary,
        cursorColor = NeonRose,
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
                title = "REA & CRAFT",
                subtitle = "MCP BRIDGE • SSIM VISUAL QA • ELF/HEX",
                onHomeClick = onHomeClick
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
                // Craft Anything — Visual QA (SSIM / MSE / PSNR)
                item {
                    FrostedNeonCard(
                        modifier = Modifier.fillMaxWidth(),
                        borderColor = NeonRose.copy(alpha = 0.78f),
                        tintColor = NeonRose,
                        tintStrength = 0.16f,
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
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Compare,
                                        contentDescription = "Craft Anything Visual QA",
                                        tint = NeonRose,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Text(
                                        text = "CRAFT ANYTHING QA",
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontFamily = KizunaDisplayFont,
                                            letterSpacing = 1.6.sp
                                        ),
                                        color = OledTextPrimary
                                    )
                                }
                                NeonPillBadge(text = "SSIM / PSNR", color = NeonRose)
                            }
                            Text(
                                text = "Compare two frames with windowed 8×8 luma SSIM, MSE & PSNR — mirrors the Rust core inspector.",
                                style = MaterialTheme.typography.bodySmall,
                                color = OledTextSecondary
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ImageSlotButton(
                                    title = "Reference",
                                    subtitle = refName,
                                    selected = refUri != null,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("craft_pick_ref_button"),
                                    onClick = {
                                        refPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                    }
                                )
                                ImageSlotButton(
                                    title = "Candidate",
                                    subtitle = candName,
                                    selected = candUri != null,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("craft_pick_cand_button"),
                                    onClick = {
                                        candPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                    }
                                )
                            }

                            Button(
                                onClick = {
                                    val a = refUri
                                    val b = candUri
                                    if (a != null && b != null) {
                                        onCompareImages(a, b, refName, candName)
                                    }
                                },
                                enabled = refUri != null && candUri != null && !state.craftQaBusy,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = NeonRose,
                                    contentColor = OledPureBlack,
                                    disabledContainerColor = NeonRose.copy(alpha = 0.25f),
                                    disabledContentColor = OledTextSecondary
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("craft_run_ssim_button")
                            ) {
                                if (state.craftQaBusy) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = OledPureBlack)
                                } else {
                                    Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(19.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "COMPARE VISUAL FIDELITY",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                                    )
                                }
                            }

                            state.craftQaResult?.let { res ->
                                val badgeColor = when {
                                    res.ssim >= 0.85 -> NeonEmerald
                                    res.ssim >= 0.65 -> NeonAmber
                                    else -> OledDangerRed
                                }
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color(0x55000000))
                                        .border(1.dp, badgeColor.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        NeonPillBadge(text = res.verdict, color = badgeColor)
                                        Text(
                                            text = "${res.width}×${res.height}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = OledTextSecondary
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        QaMetric("SSIM", String.format(Locale.US, "%.4f", res.ssim), badgeColor)
                                        QaMetric("PSNR", String.format(Locale.US, "%.1f dB", res.psnrDb), NeonCyan)
                                        QaMetric("MSE", String.format(Locale.US, "%.2f", res.mse), NeonRose)
                                    }
                                }
                            }
                        }
                    }
                }

                // REA — Reverse Engineering Assistant & MCP Bridge
                item {
                    FrostedNeonCard(
                        modifier = Modifier.fillMaxWidth(),
                        borderColor = NeonCyan.copy(alpha = 0.68f),
                        tintColor = NeonCyan,
                        tintStrength = 0.14f,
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
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Rounded.Memory, contentDescription = "REA MCP Bridge", tint = NeonCyan, modifier = Modifier.size(22.dp))
                                    Text(
                                        text = "REA & MCP BRIDGE",
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontFamily = KizunaDisplayFont,
                                            letterSpacing = 1.6.sp
                                        ),
                                        color = OledTextPrimary
                                    )
                                }
                                NeonPillBadge(text = "READ-ONLY", color = NeonCyan)
                            }
                            Text(
                                text = "JSON-RPC 2.0 stdio bridge for /opt/rea, Blender & Godot MCP plus safe read-only ELF/Hex inspection.",
                                style = MaterialTheme.typography.bodySmall,
                                color = OledTextSecondary
                            )

                            OutlinedTextField(
                                value = mcpCmd,
                                onValueChange = { mcpCmd = it },
                                label = { Text("REA / MCP Probe Command") },
                                singleLine = true,
                                colors = fieldColors,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("rea_mcp_cmd_input")
                            )

                            OutlinedButton(
                                onClick = { onRunMcpCheck(mcpCmd) },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("rea_mcp_check_button")
                            ) {
                                Icon(Icons.Rounded.Terminal, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Check /opt/rea MCP Bridge", color = NeonCyan)
                            }

                            OutlinedTextField(
                                value = binaryPath,
                                onValueChange = { binaryPath = it },
                                label = { Text("Target ELF / Shared Library Path") },
                                singleLine = true,
                                colors = fieldColors,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("rea_elf_path_input")
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { onRunElf(binaryPath) },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("rea_inspect_elf_button")
                                ) {
                                    Text("Inspect ELF", color = OledTextPrimary)
                                }
                                OutlinedButton(
                                    onClick = { onRunHex(binaryPath) },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("rea_hex_dump_button")
                                ) {
                                    Text("Hex Dump", color = OledTextPrimary)
                                }
                            }

                            OutlinedButton(
                                onClick = onOpenLab,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("rea_open_lab_button")
                            ) {
                                Text("Open Full Lab Tool (Math, Sensors & Net)", color = NeonEmerald)
                            }
                        }
                    }
                }

                // Output console
                item {
                    FrostedNeonCard(
                        modifier = Modifier.fillMaxWidth(),
                        borderColor = NeonRose.copy(alpha = 0.45f),
                        fillColor = Color(0xE605080D),
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text("REA & Craft Output", style = MaterialTheme.typography.labelSmall, color = NeonRose)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = state.reaOutput,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                color = OledTextPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ImageSlotButton(
    title: String,
    subtitle: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .height(68.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) NeonRose.copy(alpha = 0.20f) else Color(0x33000000))
            .border(1.dp, if (selected) NeonRose else NeonRose.copy(alpha = 0.38f), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Rounded.Image, contentDescription = title, tint = NeonRose, modifier = Modifier.size(16.dp))
            Text(title, style = MaterialTheme.typography.labelMedium, color = OledTextPrimary)
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) NeonEmerald else OledTextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun QaMetric(label: String, value: String, color: Color) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = OledTextSecondary)
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            ),
            color = color
        )
    }
}
