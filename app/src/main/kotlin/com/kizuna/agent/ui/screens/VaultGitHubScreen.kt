package com.kizuna.agent.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.kizuna.agent.state.KizunaUiState
import com.kizuna.agent.ui.theme.FrostedNeonCard
import com.kizuna.agent.ui.theme.KizunaOledBackdrop
import com.kizuna.agent.ui.theme.KizunaTopBar
import com.kizuna.agent.ui.theme.LocalKizunaAccent
import com.kizuna.agent.ui.theme.NeonPillBadge
import com.kizuna.agent.ui.theme.OledPureBlack
import com.kizuna.agent.ui.theme.OledSuccessGreen
import com.kizuna.agent.ui.theme.OledTextPrimary
import com.kizuna.agent.ui.theme.OledTextSecondary

@Composable
fun VaultGitHubScreen(
    state: KizunaUiState,
    onStoreSecret: (alias: String, secret: String, hostPin: String) -> Unit,
    onStartGitHubOAuth: (clientId: String) -> Unit,
    onHomeClick: () -> Unit
) {
    val accent = LocalKizunaAccent.current
    var alias by remember { mutableStateOf("") }
    var secret by remember { mutableStateOf("") }
    var hostPin by remember { mutableStateOf("api.openai.com") }
    var clientId by remember { mutableStateOf("") }

    KizunaOledBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            KizunaTopBar(
                title = "VAULT & GITHUB",
                subtitle = "KEYSTORE TEE • ZERO RAW EXPOSURE",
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
                // Blind libsodium XChaCha20-Poly1305 Vault
                FrostedNeonCard(borderColor = accent.primary.copy(alpha = 0.6f)) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        NeonPillBadge(text = "XChaCha20-Poly1305 • ALIAS ONLY", color = OledSuccessGreen)
                        Text("Blind Secret Alias Manager", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Secrets are encrypted under Android Keystore TEE. Neither the LLM, Lua plugins, nor native extensions can ever read raw values.",
                            style = MaterialTheme.typography.bodySmall,
                            color = OledTextSecondary
                        )
                        NeonTextField(alias, { alias = it }, "Alias (e.g. openai_key)", "vault_alias_input")
                        OutlinedTextField(
                            value = secret,
                            onValueChange = { secret = it },
                            label = { Text("Secret value (write-only)") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("vault_secret_input"),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = accent.primary,
                                unfocusedBorderColor = Color(0x38FFFFFF),
                                focusedLabelColor = accent.primary,
                                unfocusedLabelColor = OledTextSecondary,
                                focusedTextColor = OledTextPrimary,
                                unfocusedTextColor = OledTextPrimary
                            )
                        )
                        NeonTextField(hostPin, { hostPin = it }, "Optional HTTPS Host Pin", "vault_hostpin_input")
                        Button(
                            onClick = {
                                if (alias.isNotBlank() && secret.isNotBlank()) {
                                    onStoreSecret(alias, secret, hostPin)
                                    secret = "" // immediately wipe field in UI
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = accent.primary, contentColor = OledPureBlack),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("vault_store_button")
                        ) {
                            Icon(Icons.Filled.Lock, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Encrypt & Store Alias", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // Registered aliases (NEVER values)
                FrostedNeonCard(borderColor = accent.secondary.copy(alpha = 0.45f), fillColor = Color(0xE005080D)) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("Stored Vault Aliases (Names Only)", style = MaterialTheme.typography.titleMedium, color = accent.secondary)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = state.vaultAliasesJson.ifBlank { "[]" },
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = OledTextPrimary
                        )
                    }
                }

                // GitHub OAuth Device Flow + Ghost Worktrees
                FrostedNeonCard(borderColor = accent.primary.copy(alpha = 0.52f)) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("GitHub OAuth Device Flow & Ghost Worktrees", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Sign in with GitHub Email/2FA device code to auto-bind verified commit email and enable ai-auto-save snapshots.",
                            style = MaterialTheme.typography.bodySmall,
                            color = OledTextSecondary
                        )
                        NeonTextField(clientId, { clientId = it }, "GitHub OAuth App Client ID", "github_client_id_input")
                        Button(
                            onClick = { onStartGitHubOAuth(clientId) },
                            colors = ButtonDefaults.buttonColors(containerColor = accent.secondary, contentColor = OledPureBlack),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("github_oauth_button")
                        ) {
                            Icon(Icons.Filled.CloudSync, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Start Device Flow Login", fontWeight = FontWeight.Bold)
                        }
                        Text(
                            text = state.githubStatus,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = accent.primary
                        )
                    }
                }
            }
        }
    }
}
