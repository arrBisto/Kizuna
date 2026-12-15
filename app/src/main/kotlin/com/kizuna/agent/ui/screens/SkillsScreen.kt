package com.kizuna.agent.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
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

private val skillDescriptions = mapOf(
    "ECC Eval-First Loop" to "Enforces hypothesis → compile/test → critique cycle during System 2 tasks.",
    "ECC Code & Security Review" to "Checks bounds, secrets hygiene, and thread safety before finishing edits.",
    "ECC AgentShield Scanner" to "Audits hooks, skills, configs, and prompts for secrets, leaks, or unsafe permissions.",
    "ECC Build-Error Resolver" to "Diagnoses Gradle, Kotlin, C++, and Rust compile failures with minimal surgical fixes.",
    "Blender Rig & GLB Export QA" to "Validates bone orientation, mesh normals, and ARKit shape-key naming.",
    "Godot 4 Headless Scene Check" to "Runs headless CLI verification for broken resource paths and GDScript errors.",
    "SELF_HARNESS AST Re-Indexer" to "Incrementally indexes local Kotlin/C++/Rust symbols into RAG memory.",
    "Build Artifact ELF Diagnostics" to "Inspects compiled .so headers, dependencies, and section entropy read-only."
)

@Composable
fun SkillsScreen(
    state: KizunaUiState,
    onToggleSkill: (String) -> Unit,
    onHomeClick: () -> Unit
) {
    val accent = LocalKizunaAccent.current
    val entries = state.skillToggles.entries.toList()
    val activeCount = entries.count { it.value }

    KizunaOledBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            KizunaTopBar(
                title = "SKILLS",
                subtitle = "$activeCount/${entries.size} PLAYBOOKS ENABLED",
                onHomeClick = onHomeClick
            )

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .widthIn(max = 600.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    FrostedNeonCard(borderColor = accent.primary.copy(alpha = 0.45f)) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            NeonPillBadge(text = "ECC • BLENDER • GODOT • QA", color = accent.primary)
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Toggle JIT-loaded playbooks. Enabled skills inject structured guidance and GBNF validation only when a prompt matches.",
                                style = MaterialTheme.typography.bodySmall,
                                color = OledTextSecondary
                            )
                        }
                    }
                }

                items(entries, key = { it.key }) { (name, enabled) ->
                    FrostedNeonCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("skill_card_${name.lowercase().replace(' ', '_')}"),
                        borderColor = if (enabled) accent.primary.copy(alpha = 0.62f) else Color(0x28FFFFFF)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = if (enabled) accent.primary else OledTextSecondary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (enabled) OledTextPrimary else OledTextSecondary
                                )
                                Text(
                                    text = skillDescriptions[name] ?: "Playbook workflow module",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = OledTextSecondary
                                )
                            }
                            Switch(
                                checked = enabled,
                                onCheckedChange = { onToggleSkill(name) },
                                modifier = Modifier.testTag("skill_switch_${name.lowercase().replace(' ', '_')}"),
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = OledPureBlack,
                                    checkedTrackColor = accent.primary
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}
