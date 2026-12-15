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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.kizuna.agent.state.KizunaUiState
import com.kizuna.agent.ui.theme.FrostedNeonCard
import com.kizuna.agent.ui.theme.KizunaOledBackdrop
import com.kizuna.agent.ui.theme.KizunaTopBar
import com.kizuna.agent.ui.theme.LocalKizunaAccent
import com.kizuna.agent.ui.theme.NeonPillBadge
import com.kizuna.agent.ui.theme.OledPureBlack
import com.kizuna.agent.ui.theme.OledTextPrimary
import com.kizuna.agent.ui.theme.OledTextSecondary

private data class RagDomain(val bit: Int, val label: String)

private val ragDomains = listOf(
    RagDomain(1 shl 0, "Self-Harness+ECC"),
    RagDomain(1 shl 1, "Godot"),
    RagDomain(1 shl 2, "Blender"),
    RagDomain(1 shl 3, "UI"),
    RagDomain(1 shl 4, "Code"),
    RagDomain(1 shl 5, "ASM"),
    RagDomain(1 shl 6, "Linux"),
    RagDomain(1 shl 7, "Math"),
    RagDomain(1 shl 8, "Vault")
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RagMemoryScreen(
    state: KizunaUiState,
    onSearchRag: (query: String, domainMask: Int) -> Unit,
    onHomeClick: () -> Unit
) {
    val accent = LocalKizunaAccent.current
    var query by remember { mutableStateOf("") }
    var domainMask by remember { mutableIntStateOf(0x1FF) }

    KizunaOledBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            KizunaTopBar(
                title = "MEMORY & RAG",
                subtitle = "${state.telemetry.ragChunks} CHUNKS • ${state.telemetry.gotchas} GOTCHAS",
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
                // Bitmask domain selector
                FrostedNeonCard(borderColor = accent.primary.copy(alpha = 0.52f)) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("9-Domain Bitmask Filter (NEON sdot + FTS5)", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Mask: 0x${domainMask.toString(16).uppercase()} — tap chips to include or exclude domains.",
                            style = MaterialTheme.typography.bodySmall,
                            color = OledTextSecondary
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ragDomains.forEach { domain ->
                                val active = (domainMask and domain.bit) != 0
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(if (active) accent.primary.copy(alpha = 0.22f) else Color(0x12FFFFFF))
                                        .border(1.dp, if (active) accent.primary else Color(0x2EFFFFFF), RoundedCornerShape(50))
                                        .clickable {
                                            domainMask = if (active) domainMask and domain.bit.inv() else domainMask or domain.bit
                                        }
                                        .padding(horizontal = 12.dp, vertical = 7.dp)
                                        .testTag("rag_domain_${domain.label.lowercase().replace('+', '_')}")
                                ) {
                                    Text(
                                        text = domain.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (active) accent.primary else OledTextSecondary
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        NeonTextField(query, { query = it }, "Search embeddings or exact symbols", "rag_search_input")
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = { onSearchRag(query.ifBlank { "ECC" }, if (domainMask == 0) 0x1FF else domainMask) },
                            colors = ButtonDefaults.buttonColors(containerColor = accent.primary, contentColor = OledPureBlack),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("rag_search_button")
                        ) {
                            Icon(Icons.Filled.Search, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Run Bitmask Search", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // Results card
                FrostedNeonCard(borderColor = accent.secondary.copy(alpha = 0.45f), fillColor = Color(0xE005080D)) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("Retrieved Context Hits", style = MaterialTheme.typography.titleMedium, color = accent.secondary)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = state.ragResultsJson.ifBlank { "[]" },
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = OledTextPrimary
                        )
                    }
                }

                // Structured memory blocks
                FrostedNeonCard(borderColor = accent.primary.copy(alpha = 0.38f)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        NeonPillBadge(text = "[CORE_BOND]", color = accent.primary)
                        Text(
                            "Hardware profile: ASUS ROG Phone 5s (arm64-v8a, Snapdragon 888+, 12GB LPDDR5, 144Hz OLED). Prefers concise bare-metal answers.",
                            style = MaterialTheme.typography.bodySmall,
                            color = OledTextPrimary
                        )
                        NeonPillBadge(text = "[SHARED_CULTURE]", color = accent.secondary)
                        Text(
                            "Cooldown-guarded inside jokes and recurring phrasing updated during Sleep & Self-Heal consolidation.",
                            style = MaterialTheme.typography.bodySmall,
                            color = OledTextSecondary
                        )
                        NeonPillBadge(text = "[UNIVERSAL_GOTCHAS]", color = accent.primary)
                        Text(
                            "High-impact build lessons distilled automatically (e.g., pin Filament 1.57.1 for compileSdk 36; keep native extensions in nativeLibraryDir).",
                            style = MaterialTheme.typography.bodySmall,
                            color = OledTextSecondary
                        )
                        NeonPillBadge(text = "GAME ASSET VAULT", color = accent.secondary)
                        Text(
                            "User-owned Blender rigs, GLB/VRM exports, Godot scenes, and PBR textures indexed locally for headless QA.",
                            style = MaterialTheme.typography.bodySmall,
                            color = OledTextSecondary
                        )
                    }
                }
            }
        }
    }
}
