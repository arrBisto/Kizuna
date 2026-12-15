package com.kizuna.agent.ui.wizard

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.R
import com.kizuna.agent.state.KizunaUiState
import com.kizuna.agent.ui.theme.FrostedNeonCard
import com.kizuna.agent.ui.theme.KizunaOledBackdrop
import com.kizuna.agent.ui.theme.LocalKizunaAccent
import com.kizuna.agent.ui.theme.NeonPillBadge
import com.kizuna.agent.ui.theme.OledPureBlack
import com.kizuna.agent.ui.theme.OledSuccessGreen
import com.kizuna.agent.ui.theme.OledTextPrimary
import com.kizuna.agent.ui.theme.OledTextSecondary

private data class SetupModuleOption(
    val id: String,
    val title: String,
    val detail: String,
    val weightLabel: String
)

private val defaultSetupModules = listOf(
    SetupModuleOption("assets", "Cheat Sheets, Foley & Grammars", "Seeds 9-domain RAG packs, breath PCM, and base GBNF schemas", "5%"),
    SetupModuleOption("debian", "Debian 12 ARM64 + Build Sandbox", "Extracts proot rootfs and snapshots isolated sandbox_jail/", "30%"),
    SetupModuleOption("toolchains", "Python, Node, Clang, GDB & MCP", "Installs dev compilers and morluto/rea MCP bridge", "55%"),
    SetupModuleOption("creative", "Blender CLI, Godot 4 & ECC", "Provisions headless 3D/game pipelines and skill packs", "75%"),
    SetupModuleOption("avatar_voice", "Starter Avatar & Kokoro Vectors", "Sets up /Download/Avatars/ & voice timbre weights", "90%"),
    SetupModuleOption("rag_index", "9-Domain NEON sdot Index", "Builds rag_vectors.bin and AST index for instant search", "100%")
)

@Composable
fun FirstBootWizardScreen(
    state: KizunaUiState,
    onStartSetup: () -> Unit,
    onSkipToLauncher: () -> Unit
) {
    val context = LocalContext.current
    val accent = LocalKizunaAccent.current

    var hasMic by remember { mutableStateOf(false) }
    var hasCamera by remember { mutableStateOf(false) }
    var hasNotifications by remember { mutableStateOf(Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) }
    var hasAllFiles by remember { mutableStateOf(Environment.isExternalStorageManager()) }
    var modulesExpanded by remember { mutableStateOf(false) }

    val selectedModules = remember {
        mutableStateMapOf<String, Boolean>().apply {
            defaultSetupModules.forEach { put(it.id, true) }
        }
    }

    fun refreshPermStatus() {
        hasMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        hasCamera = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        hasNotifications = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        hasAllFiles = Environment.isExternalStorageManager()
    }

    LaunchedEffect(Unit) { refreshPermStatus() }

    val runtimePermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        refreshPermStatus()
        onStartSetup()
    }

    val allFilesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        refreshPermStatus()
        val req = buildList {
            add(Manifest.permission.RECORD_AUDIO)
            add(Manifest.permission.CAMERA)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        runtimePermLauncher.launch(req.toTypedArray())
    }

    val progressAnim by animateFloatAsState(
        targetValue = (state.wizardPercent / 100f).coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 220f),
        label = "wizard_progress"
    )

    val etaLabel = when {
        state.wizardPercent >= 100 -> "Complete"
        !state.wizardRunning -> "Est. ~2 min (depends on network)"
        state.wizardPercent < 30 -> "ETA ~1m 45s"
        state.wizardPercent < 60 -> "ETA ~1m 05s"
        state.wizardPercent < 85 -> "ETA ~30s"
        else -> "ETA ~8s"
    }

    KizunaOledBackdrop(ambientIntensity = 0.22f) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .widthIn(max = 560.dp)
                .align(Alignment.TopCenter),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(6.dp))

            // Hero avatar portrait framed in neon halo
            Box(
                modifier = Modifier
                    .size(136.dp)
                    .clip(CircleShape)
                    .border(
                        width = 2.dp,
                        brush = Brush.sweepGradient(
                            colors = listOf(accent.primary, accent.secondary, accent.primary)
                        ),
                        shape = CircleShape
                    )
                    .padding(4.dp)
                    .clip(CircleShape)
                    .background(OledPureBlack)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_kizuna_bust),
                    contentDescription = "KIZUNA companion portrait",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            NeonPillBadge(
                text = if (state.telemetry.nativeLoaded) "NATIVE ARM64 READY" else "FIRST-BOOT SETUP v3.2",
                color = accent.primary
            )

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = "KIZUNA",
                style = MaterialTheme.typography.displaySmall.copy(letterSpacing = 6.sp),
                color = OledTextPrimary
            )
            Text(
                text = "Autonomous companion workspace & bare-metal dev suite",
                style = MaterialTheme.typography.bodySmall,
                color = OledTextSecondary,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(20.dp))

            // Progress & Telemetry Card
            FrostedNeonCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = accent.primary.copy(alpha = if (state.wizardRunning) 0.9f else 0.45f)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = state.wizardStage,
                            style = MaterialTheme.typography.titleMedium,
                            color = OledTextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${state.wizardPercent}%",
                            style = MaterialTheme.typography.labelMedium.copy(fontSize = 14.sp),
                            color = accent.primary
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = state.wizardDetail,
                        style = MaterialTheme.typography.bodySmall,
                        color = OledTextSecondary
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    LinearProgressIndicator(
                        progress = { progressAnim },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(50)),
                        color = accent.primary,
                        trackColor = Color(0x22FFFFFF)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Cores 0–3 Background Provisioning",
                            style = MaterialTheme.typography.labelSmall,
                            color = OledTextSecondary
                        )
                        Text(
                            text = etaLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = accent.primary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Permission readiness chips
            FrostedNeonCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = accent.secondary.copy(alpha = 0.42f)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Device Permissions",
                        style = MaterialTheme.typography.titleMedium,
                        color = OledTextPrimary
                    )
                    PermissionRow(Icons.Filled.FolderOpen, "All Files Access", "Scan /Download/ for models & avatars", hasAllFiles)
                    PermissionRow(Icons.Filled.Mic, "Microphone", "Duplex voice & Silero VAD barge-in", hasMic)
                    PermissionRow(Icons.Filled.PhotoCamera, "Camera", "Zero-copy Eyes vision frames", hasCamera)
                    PermissionRow(Icons.Filled.Notifications, "Notifications", "Persistent foreground HUD & alerts", hasNotifications)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                runCatching {
                                    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                                }
                            }
                            .padding(vertical = 6.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AccessibilityNew,
                            contentDescription = "Accessibility Service",
                            tint = accent.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Accessibility Hands (Optional)", style = MaterialTheme.typography.bodyMedium)
                            Text("Tap to enable optional UI automation service", style = MaterialTheme.typography.bodySmall)
                        }
                        Text("Open", style = MaterialTheme.typography.labelMedium, color = accent.primary)
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Collapsible Setup Modules checklist
            FrostedNeonCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = Color(0x33FFFFFF),
                onClick = { modulesExpanded = !modulesExpanded }
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Setup Modules (6/6 Selected)", style = MaterialTheme.typography.titleMedium)
                            Text("Tap to inspect automated Debian & RAG pipeline", style = MaterialTheme.typography.bodySmall)
                        }
                        Icon(
                            imageVector = if (modulesExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = "Toggle setup modules list",
                            tint = accent.primary
                        )
                    }

                    AnimatedVisibility(visible = modulesExpanded) {
                        Column(
                            modifier = Modifier.padding(top = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            defaultSetupModules.forEach { mod ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            selectedModules[mod.id] = !(selectedModules[mod.id] ?: true)
                                        }
                                        .padding(vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = selectedModules[mod.id] ?: true,
                                        onCheckedChange = { selectedModules[mod.id] = it },
                                        colors = CheckboxDefaults.colors(
                                            checkedColor = accent.primary,
                                            checkmarkColor = OledPureBlack,
                                            uncheckedColor = OledTextSecondary
                                        )
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(mod.title, style = MaterialTheme.typography.bodyMedium)
                                        Text(mod.detail, style = MaterialTheme.typography.bodySmall)
                                    }
                                    Text(mod.weightLabel, style = MaterialTheme.typography.labelSmall, color = accent.primary)
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Button(
                onClick = {
                    if (!Environment.isExternalStorageManager()) {
                        val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                            data = Uri.parse("package:${context.packageName}")
                        }
                        runCatching { allFilesLauncher.launch(intent) }
                            .onFailure {
                                val fallback = buildList {
                                    add(Manifest.permission.RECORD_AUDIO)
                                    add(Manifest.permission.CAMERA)
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        add(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                }
                                runtimePermLauncher.launch(fallback.toTypedArray())
                            }
                    } else {
                        val req = buildList {
                            add(Manifest.permission.RECORD_AUDIO)
                            add(Manifest.permission.CAMERA)
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                add(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }
                        runtimePermLauncher.launch(req.toTypedArray())
                    }
                },
                enabled = !state.wizardRunning,
                colors = ButtonDefaults.buttonColors(
                    containerColor = accent.primary,
                    contentColor = OledPureBlack
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("wizard_start_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.RocketLaunch,
                    contentDescription = "Start setup",
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (state.wizardRunning) "Provisioning Workspace…" else "Grant Permissions & Auto-Setup KIZUNA",
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            TextButton(
                onClick = onSkipToLauncher,
                modifier = Modifier.testTag("wizard_skip_button")
            ) {
                Text(
                    text = if (state.setupComplete) "Return to Launcher" else "Continue to Launcher Now",
                    color = OledTextSecondary,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

@Composable
private fun PermissionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    granted: Boolean
) {
    val accent = LocalKizunaAccent.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = if (granted) OledSuccessGreen else accent.primary.copy(alpha = 0.7f),
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall)
        }
        if (granted) {
            Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = "Granted",
                tint = OledSuccessGreen,
                modifier = Modifier.size(18.dp)
            )
        } else {
            Text("Pending", style = MaterialTheme.typography.labelSmall, color = accent.primary)
        }
    }
}
