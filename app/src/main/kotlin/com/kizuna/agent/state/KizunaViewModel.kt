package com.kizuna.agent.state

import android.app.Application
import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kizuna.agent.harness.AgentPlugin
import com.kizuna.agent.harness.ExecutionMode
import com.kizuna.agent.harness.PluginMicrokernel
import com.kizuna.agent.harness.plugins.AccessibilityHandsPlugin
import com.kizuna.agent.harness.plugins.ContainerSandboxPlugin
import com.kizuna.agent.harness.plugins.EarsPlugin
import com.kizuna.agent.harness.plugins.EyesPlugin
import com.kizuna.agent.harness.plugins.GameVaultPlugin
import com.kizuna.agent.harness.plugins.GitHubPlugin
import com.kizuna.agent.harness.plugins.MathInspectorPlugin
import com.kizuna.agent.harness.plugins.MouthPlugin
import com.kizuna.agent.nativebridge.KizunaNativeBridge
import com.kizuna.agent.nativebridge.NativeProgressListener
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

enum class KizunaRoute(val title: String) {
    SPLASH("Splash"),
    WIZARD("Setup"),
    LAUNCHER("KIZUNA"),
    CHAT("Chat"),
    AVATAR("Avatar"),
    BOTS_SWARM("Swarm"),
    BOT_CREATOR("Bot Studio"),
    PROJECTS("Projects"),
    TERMINAL("Terminal"),
    SKILLS("Skills"),
    LUA_PLUGINS("Plugins"),
    RAG_MEMORY("Memory"),
    VAULT_GITHUB("Vault"),
    REA_CRAFT("REA & Craft"),
    API_MODELS("API Models"),
    SENSES_LAB("Lab"),
    SETTINGS("Settings"),
    SLEEP("Sleep")
}

enum class NeonAccentPreset(val label: String, val primary: Color, val secondary: Color) {
    CYBER_CYAN("Cyber Cyan", Color(0xFF00F0FF), Color(0xFF0088FF)),
    NEON_MAGENTA("Neon Magenta", Color(0xFFFF2BD6), Color(0xFF9D4EDD)),
    ELECTRIC_LIME("ROG Lime", Color(0xFF39FF14), Color(0xFF00E5A3)),
    PLASMA_AMBER("Plasma Amber", Color(0xFFFFB000), Color(0xFFFF5E00)),
    CRIMSON_OVERDRIVE("Crimson", Color(0xFFFF3B30), Color(0xFFFF2D55))
}

enum class ReasoningEffort(
    val label: String,
    val shortTag: String,
    val description: String,
    val tokenLimit: Int,
    val systemHint: String
) {
    LOW("Fast", "LOW", "Instant S1 replies with minimal overhead.", 256, "Respond directly and concisely."),
    MEDIUM("Balanced", "MED", "Steady reasoning for everyday coding & chat.", 512, "Think briefly and give clear, accurate answers."),
    HIGH("Deep", "HIGH", "Multi-step S2·ECC verification before answering.", 1024, "Reason step-by-step and double-check edge cases."),
    MAX("Exhaustive", "MAX", "Maximum depth, proofs, audits & thorough checks.", 2048, "Think deeply, verify assumptions, and cover all edge cases.")
}

enum class ModelBucket(val label: String) {
    ONLINE("Online"),
    OFFLINE("Offline"),
    UNCENSORED_ONLINE("Uncensored Online"),
    UNCENSORED_OFFLINE("Uncensored Offline")
}

data class ChatModelChoice(
    val id: String,
    val name: String,
    val detail: String,
    val bucket: ModelBucket,
    val isOnline: Boolean,
    val isUncensored: Boolean,
    val onlineConfigId: String? = null
)

data class DiscoveredOfflineModel(
    val id: String,
    val displayName: String,
    val fileName: String,
    val uriString: String,
    val sizeBytes: Long,
    val isUncensored: Boolean
)

data class ChatMessage(
    val id: Long,
    val role: String, // user | assistant | system
    val text: String,
    val modeBadge: String = "S1",
    val timestampMs: Long = System.currentTimeMillis()
)

data class BotConfig(
    val id: String,
    val name: String,
    val role: String,
    val enabled: Boolean,
    val isOnline: Boolean,
    val modelOrAlias: String,
    val personality: String,
    val systemPrompt: String = ""
)

data class ProjectItem(
    val id: String,
    val name: String,
    val kind: String,
    val source: String, // local | github
    val repoUrl: String = "",
    val branch: String = "main",
    val localPath: String,
    val lastSyncLabel: String,
    val description: String = ""
)

data class OnlineModelConfig(
    val id: String,
    val provider: String, // OpenRouter | Gemini | OpenAI | Anthropic | DeepSeek | Groq | Custom
    val displayName: String,
    val modelId: String,
    val baseUrl: String,
    val vaultAlias: String,
    val hostPin: String,
    val priority: Int,
    val enabled: Boolean = true,
    val status: String = "READY", // READY | ACTIVE | RATE_LIMITED | EXHAUSTED | PAUSED | ERROR
    val promptTokens: Long = 0L,
    val completionTokens: Long = 0L,
    val tokenBudget: Long = 0L, // 0 = unlimited
    val lastError: String = "",
    val lastUsedLabel: String = "Never"
) {
    val totalTokens: Long get() = promptTokens + completionTokens
    val isExhaustedByBudget: Boolean get() = tokenBudget > 0L && totalTokens >= tokenBudget
    val isUsable: Boolean get() = enabled && !isExhaustedByBudget && (status == "READY" || status == "ACTIVE")
}

data class CraftQaResult(
    val ssim: Double,
    val mse: Double,
    val psnrDb: Double,
    val width: Int,
    val height: Int,
    val refName: String,
    val candName: String,
    val verdict: String
)

data class TelemetrySnapshot(
    val batteryPct: Int = 85,
    val charging: Boolean = false,
    val socTempC: Float = 34f,
    val rssMb: Long = 0L,
    val perfThreads: Int = 4,
    val bgThreads: Int = 4,
    val activeNCtx: Int = 2048,
    val tps: Double = 0.0,
    val ttftMs: Double = 0.0,
    val ragChunks: Int = 0,
    val gotchas: Int = 0,
    val archetype: String = "Cold Operator",
    val mood: String = "Locked-In Operator",
    val nativeLoaded: Boolean = false
)

data class KizunaUiState(
    val route: KizunaRoute = KizunaRoute.SPLASH,
    val setupComplete: Boolean = false,
    val wizardRunning: Boolean = false,
    val wizardPercent: Int = 0,
    val wizardStage: String = "Ready to provision KIZUNA v3.2",
    val wizardDetail: String = "Grant permissions once to seed assets, Debian workspace & 9-domain RAG.",
    val accentPreset: NeonAccentPreset = NeonAccentPreset.CYBER_CYAN,
    val customPrimaryArgb: Long? = null,
    val customSecondaryArgb: Long? = null,
    val glassOpacity: Float = 0.62f,
    val glowIntensity: Float = 0.72f,
    val auroraIntensity: Float = 0.24f,
    val showBackdropGrid: Boolean = true,
    val compactChatMode: Boolean = false,
    val showModeBadges: Boolean = true,
    val temperature: Float = 0.70f,
    val maxOutputTokens: Int = 768,
    val contextWindow: Int = 2048,
    val allowUncensoredModels: Boolean = true,
    val autoSpeakReplies: Boolean = false,
    val keepScreenAwake: Boolean = true,
    val selectedChatModelId: String = "offline_gemma4_e4b",
    val selectedChatModelLabel: String = "Gemma 4 E4B",
    val reasoningEffort: ReasoningEffort = ReasoningEffort.MEDIUM,
    val telemetry: TelemetrySnapshot = TelemetrySnapshot(),
    val chatMessages: List<ChatMessage> = emptyList(),
    val chatGenerating: Boolean = false,
    val duplexMicLocked: Boolean = false,
    val avatarSpeaking: Boolean = false,
    val avatarMouthOpen: Float = 0f,
    val avatarNsfwMode: Boolean = false,
    val avatarEmotion: String = "Idle",
    val avatarPersonality: String = "Cold Operator",
    val avatarVoicePitch: Float = 1.0f,
    val avatarVoiceRate: Float = 1.0f,
    val avatarLipSyncSensitivity: Float = 1.0f,
    val avatarShowHalo: Boolean = true,
    val avatarShowEqualizer: Boolean = true,
    val avatarBreathingEnabled: Boolean = true,
    val avatarPttActive: Boolean = false,
    val avatarOpenConvoActive: Boolean = false,
    val avatarStatusLine: String = "Ready — hold Mic or toggle Open Convo",
    val avatarLastTranscript: String = "",
    val avatarLastReply: String = "",
    val gpuLayers: Int = 8,
    val unfilteredSlider: Float = 0.50f,
    val soulValues: Map<String, Float> = defaultSoulMap(),
    val scratchpadJson: String = "[]",
    val terminalOutput: String = "KIZUNA proot Manager ready.\nSelect Debian 12 or Isolated Build Sandbox below.",
    val activeContainerId: String = "debian-arm64",
    val sandboxNetworkEnabled: Boolean = false,
    val vaultAliasesJson: String = "[]",
    val githubStatus: String = "Not connected",
    val luaOutput: String = "-- kizuna.* sandbox ready\n",
    val labOutput: String = "Ready for Math/Physics, Read-Only ELF/Hex, or Net Diagnostics.",
    val ragResultsJson: String = "[]",
    val extensionsJson: String = "[]",
    val sleepRunning: Boolean = false,
    val sleepPercent: Int = 0,
    val sleepStage: String = "Standby",
    val sleepDetail: String = "Tap Begin Sleep to consolidate memory, reindex RAG, and save WAL snapshot.",
    val activeBotId: String = "orchestrator",
    val bots: List<BotConfig> = defaultBots(),
    val projects: List<ProjectItem> = emptyList(),
    val projectBusy: Boolean = false,
    val projectStatusMessage: String? = null,
    val onlineModels: List<OnlineModelConfig> = emptyList(),
    val activeOnlineModelId: String? = null,
    val autoFailoverEnabled: Boolean = true,
    val failoverLog: List<String> = emptyList(),
    val reaOutput: String = "REA MCP Bridge & read-only binary inspector ready.",
    val craftQaBusy: Boolean = false,
    val craftQaResult: CraftQaResult? = null,
    val offlineModelsFolderUri: String? = null,
    val offlineModelsFolderLabel: String = "Not linked",
    val discoveredOfflineModels: List<DiscoveredOfflineModel> = emptyList(),
    val offlineModelsScanning: Boolean = false,
    val eccStatus: String = "Ready to sync (/opt/ecc)",
    val eccSyncBusy: Boolean = false,
    val eccAgentsEnabled: Map<String, Boolean> = defaultEccAgents(),
    val skillToggles: Map<String, Boolean> = defaultSkills()
)

private fun defaultSoulMap(): Map<String, Float> = linkedMapOf(
    "Joy" to 0.45f, "Excitement" to 0.35f, "Affection" to 0.55f, "Curiosity" to 0.72f,
    "Amusement" to 0.40f, "Pride" to 0.42f, "Annoyance" to 0.08f, "Anger" to 0.02f,
    "Sadness" to 0.05f, "Anxiety" to 0.08f, "Boredom" to 0.10f, "Desire" to 0.25f,
    "Sass" to 0.45f, "Sarcasm" to 0.35f, "DarkHumor" to 0.30f, "Boldness" to 0.35f,
    "Flirt" to 0.40f, "RoastLevel" to 0.25f, "Playfulness" to 0.55f, "Empathy" to 0.75f,
    "Dominance" to 0.45f, "Chaos" to 0.30f, "Focus" to 1.00f, "Loyalty" to 0.95f
)

private fun defaultBots(): List<BotConfig> = listOf(
    BotConfig("orchestrator", "KIZUNA Core", "Main Orchestrator (Cores 4–7)", true, false, "Gemma-4-E4B-Q4_K_M.gguf", "Cold Operator"),
    BotConfig("coder", "Architect Coder", "C++17 / Rust / Kotlin / Godot", true, false, "Qwen2.5-Coder-7B-Q4_K_M.gguf", "Cold Operator"),
    BotConfig("hippo", "Hippocampus", "Compactor & Gotcha Distiller (Cores 0–3)", true, false, "Qwen2.5-0.5B-Q8_0.gguf", "Analytical"),
    BotConfig("cloud_peer", "Cloud Reviewer", "Brokered API Second Opinion", false, true, "vault://deepseek_key", "Concise")
)

private fun defaultEccAgents(): Map<String, Boolean> = linkedMapOf(
    "planner" to true,
    "architect" to true,
    "tdd-guide" to true,
    "code-reviewer" to true,
    "build-error-resolver" to true,
    "security-reviewer" to true,
    "AgentShield" to true
)

private fun defaultSkills(): Map<String, Boolean> = linkedMapOf(
    "ECC Eval-First Loop" to true,
    "ECC Code & Security Review" to true,
    "ECC AgentShield Scanner" to true,
    "ECC Build-Error Resolver" to true,
    "Blender Rig & GLB Export QA" to true,
    "Godot 4 Headless Scene Check" to true,
    "SELF_HARNESS AST Re-Indexer" to true,
    "Build Artifact ELF Diagnostics" to true
)

class KizunaViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = application.getSharedPreferences("kizuna_prefs", Context.MODE_PRIVATE)
    val microkernel = PluginMicrokernel()
    val eyesPlugin = EyesPlugin()
    val earsPlugin = EarsPlugin(application)
    val mouthPlugin = MouthPlugin(application)

    private val _uiState = MutableStateFlow(
        KizunaUiState(
            setupComplete = prefs.getBoolean("setup_complete", false),
            route = KizunaRoute.SPLASH,
            accentPreset = runCatching {
                NeonAccentPreset.valueOf(prefs.getString("accent_preset", NeonAccentPreset.CYBER_CYAN.name) ?: NeonAccentPreset.CYBER_CYAN.name)
            }.getOrDefault(NeonAccentPreset.CYBER_CYAN),
            customPrimaryArgb = if (prefs.contains("custom_primary_argb")) prefs.getLong("custom_primary_argb", 0L) else null,
            customSecondaryArgb = if (prefs.contains("custom_secondary_argb")) prefs.getLong("custom_secondary_argb", 0L) else null,
            glassOpacity = prefs.getFloat("glass_opacity", 0.62f),
            glowIntensity = prefs.getFloat("glow_intensity", 0.72f),
            auroraIntensity = prefs.getFloat("aurora_intensity", 0.24f),
            showBackdropGrid = prefs.getBoolean("show_backdrop_grid", true),
            compactChatMode = prefs.getBoolean("compact_chat_mode", false),
            showModeBadges = prefs.getBoolean("show_mode_badges", true),
            temperature = prefs.getFloat("temperature", 0.70f),
            maxOutputTokens = prefs.getInt("max_output_tokens", 768),
            contextWindow = prefs.getInt("context_window", 2048),
            allowUncensoredModels = prefs.getBoolean("allow_uncensored_models", true),
            autoSpeakReplies = prefs.getBoolean("auto_speak_replies", false),
            keepScreenAwake = prefs.getBoolean("keep_screen_awake", true),
            selectedChatModelId = prefs.getString("selected_chat_model_id", "offline_gemma4_e4b") ?: "offline_gemma4_e4b",
            selectedChatModelLabel = prefs.getString("selected_chat_model_label", "Gemma 4 E4B") ?: "Gemma 4 E4B",
            reasoningEffort = runCatching {
                ReasoningEffort.valueOf(prefs.getString("reasoning_effort", ReasoningEffort.MEDIUM.name) ?: ReasoningEffort.MEDIUM.name)
            }.getOrDefault(ReasoningEffort.MEDIUM),
            gpuLayers = prefs.getInt("gpu_layers", 8),
            unfilteredSlider = prefs.getFloat("unfiltered_slider", 0.50f),
            avatarNsfwMode = prefs.getBoolean("avatar_nsfw_mode", false),
            avatarEmotion = prefs.getString("avatar_emotion", "Idle") ?: "Idle",
            avatarPersonality = prefs.getString("avatar_personality", "Cold Operator") ?: "Cold Operator",
            avatarVoicePitch = prefs.getFloat("avatar_voice_pitch", 1.0f),
            avatarVoiceRate = prefs.getFloat("avatar_voice_rate", 1.0f),
            avatarLipSyncSensitivity = prefs.getFloat("avatar_lipsync_sensitivity", 1.0f),
            avatarShowHalo = prefs.getBoolean("avatar_show_halo", true),
            avatarShowEqualizer = prefs.getBoolean("avatar_show_equalizer", true),
            avatarBreathingEnabled = prefs.getBoolean("avatar_breathing_enabled", true),
            activeBotId = prefs.getString("active_bot_id", "orchestrator") ?: "orchestrator",
            bots = loadSavedBots(),
            projects = loadSavedProjects(),
            onlineModels = loadSavedOnlineModels(),
            activeOnlineModelId = prefs.getString("active_online_model_id", null),
            autoFailoverEnabled = prefs.getBoolean("auto_failover_enabled", true),
            offlineModelsFolderUri = prefs.getString("offline_models_folder_uri", null),
            offlineModelsFolderLabel = prefs.getString("offline_models_folder_label", "Not linked") ?: "Not linked",
            discoveredOfflineModels = loadDiscoveredOfflineModels(),
            eccStatus = prefs.getString("ecc_status", "Ready to sync (/opt/ecc)") ?: "Ready to sync (/opt/ecc)",
            eccAgentsEnabled = loadEccAgents()
        )
    )
    val uiState: StateFlow<KizunaUiState> = _uiState.asStateFlow()

    private var nextMsgId = 1L

    init {
        KizunaNativeBridge.initialize(application)
        microkernel.register(eyesPlugin)
        microkernel.register(earsPlugin)
        microkernel.register(mouthPlugin)
        microkernel.register(AccessibilityHandsPlugin())
        microkernel.register(ContainerSandboxPlugin())
        microkernel.register(MathInspectorPlugin())
        microkernel.register(GitHubPlugin())
        microkernel.register(GameVaultPlugin(application))

        mouthPlugin.setPitch(_uiState.value.avatarVoicePitch)
        mouthPlugin.setSpeechRate(_uiState.value.avatarVoiceRate)

        _uiState.update {
            it.copy(
                extensionsJson = KizunaNativeBridge.listExtensionsJson(),
                vaultAliasesJson = KizunaNativeBridge.listVaultAliasesJson(),
                scratchpadJson = KizunaNativeBridge.blackboardJson()
            )
        }
        startTelemetryPolling()
        startLipSyncObserver()
    }

    private fun loadSavedBots(): List<BotConfig> {
        val raw = prefs.getString("saved_bots_json", null) ?: return defaultBots()
        return runCatching {
            val arr = JSONArray(raw)
            if (arr.length() == 0) return defaultBots()
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        BotConfig(
                            id = o.optString("id", "bot_$i"),
                            name = o.optString("name", "Custom Bot"),
                            role = o.optString("role", "Custom Worker"),
                            enabled = o.optBoolean("enabled", true),
                            isOnline = o.optBoolean("isOnline", false),
                            modelOrAlias = o.optString("modelOrAlias", "Gemma-4-E4B-Q4_K_M.gguf"),
                            personality = o.optString("personality", "Cold Operator"),
                            systemPrompt = o.optString("systemPrompt", "")
                        )
                    )
                }
            }
        }.getOrDefault(defaultBots())
    }

    private fun persistBots(bots: List<BotConfig>) {
        val arr = JSONArray()
        bots.forEach { b ->
            arr.put(
                JSONObject().apply {
                    put("id", b.id)
                    put("name", b.name)
                    put("role", b.role)
                    put("enabled", b.enabled)
                    put("isOnline", b.isOnline)
                    put("modelOrAlias", b.modelOrAlias)
                    put("personality", b.personality)
                    put("systemPrompt", b.systemPrompt)
                }
            )
        }
        prefs.edit().putString("saved_bots_json", arr.toString()).apply()
    }

    private fun loadSavedProjects(): List<ProjectItem> {
        val raw = prefs.getString("saved_projects_json", null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        ProjectItem(
                            id = o.optString("id", "proj_$i"),
                            name = o.optString("name", "Untitled"),
                            kind = o.optString("kind", "Android"),
                            source = o.optString("source", "local"),
                            repoUrl = o.optString("repoUrl", ""),
                            branch = o.optString("branch", "main"),
                            localPath = o.optString("localPath", ""),
                            lastSyncLabel = o.optString("lastSyncLabel", "Created"),
                            description = o.optString("description", "")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun persistProjects(projects: List<ProjectItem>) {
        val arr = JSONArray()
        projects.forEach { p ->
            arr.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("name", p.name)
                    put("kind", p.kind)
                    put("source", p.source)
                    put("repoUrl", p.repoUrl)
                    put("branch", p.branch)
                    put("localPath", p.localPath)
                    put("lastSyncLabel", p.lastSyncLabel)
                    put("description", p.description)
                }
            )
        }
        prefs.edit().putString("saved_projects_json", arr.toString()).apply()
    }

    private fun nowStamp(): String {
        val fmt = java.text.SimpleDateFormat("MMM d, HH:mm", java.util.Locale.US)
        return fmt.format(java.util.Date())
    }

    private fun sanitizeSlug(name: String): String {
        val cleaned = name.lowercase(java.util.Locale.US)
            .replace(Regex("[^a-z0-9_-]+"), "-")
            .trim('-')
        return cleaned.ifBlank { "project-${System.currentTimeMillis() % 10000}" }
    }

    private fun loadSavedOnlineModels(): List<OnlineModelConfig> {
        val raw = prefs.getString("saved_online_models_json", null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        OnlineModelConfig(
                            id = o.optString("id", "om_$i"),
                            provider = o.optString("provider", "OpenRouter"),
                            displayName = o.optString("displayName", "Model"),
                            modelId = o.optString("modelId", ""),
                            baseUrl = o.optString("baseUrl", ""),
                            vaultAlias = o.optString("vaultAlias", "vault://api_key"),
                            hostPin = o.optString("hostPin", ""),
                            priority = o.optInt("priority", i),
                            enabled = o.optBoolean("enabled", true),
                            status = o.optString("status", "READY"),
                            promptTokens = o.optLong("promptTokens", 0L),
                            completionTokens = o.optLong("completionTokens", 0L),
                            tokenBudget = o.optLong("tokenBudget", 0L),
                            lastError = o.optString("lastError", ""),
                            lastUsedLabel = o.optString("lastUsedLabel", "Never")
                        )
                    )
                }
            }.sortedBy { it.priority }
        }.getOrDefault(emptyList())
    }

    private fun persistOnlineModels(models: List<OnlineModelConfig>) {
        val arr = JSONArray()
        models.sortedBy { it.priority }.forEachIndexed { idx, m ->
            arr.put(
                JSONObject().apply {
                    put("id", m.id)
                    put("provider", m.provider)
                    put("displayName", m.displayName)
                    put("modelId", m.modelId)
                    put("baseUrl", m.baseUrl)
                    put("vaultAlias", m.vaultAlias)
                    put("hostPin", m.hostPin)
                    put("priority", idx)
                    put("enabled", m.enabled)
                    put("status", m.status)
                    put("promptTokens", m.promptTokens)
                    put("completionTokens", m.completionTokens)
                    put("tokenBudget", m.tokenBudget)
                    put("lastError", m.lastError)
                    put("lastUsedLabel", m.lastUsedLabel)
                }
            )
        }
        prefs.edit().putString("saved_online_models_json", arr.toString()).apply()
    }

    private var lipSyncJob: kotlinx.coroutines.Job? = null
    private var demoSpeakingUntilMs: Long = 0L

    private fun startLipSyncObserver() {
        viewModelScope.launch(Dispatchers.Default) {
            var phase = 0.0
            while (isActive) {
                val snap = _uiState.value
                val sens = snap.avatarLipSyncSensitivity.coerceIn(0.4f, 2.0f)
                val ttsActive = mouthPlugin.isSpeaking.value
                val demoActive = System.currentTimeMillis() < demoSpeakingUntilMs
                val micActive = snap.duplexMicLocked || snap.avatarPttActive || snap.avatarOpenConvoActive
                if (ttsActive || demoActive) {
                    phase += 0.55
                    // Natural multi-harmonic speech syllable cadence
                    val raw = kotlin.math.abs(kotlin.math.sin(phase)) * 0.65 +
                        kotlin.math.abs(kotlin.math.sin(phase * 2.3 + 0.7)) * 0.35
                    val gated = (if (kotlin.math.sin(phase * 0.42) < -0.58) raw * 0.12 else raw) * sens
                    _uiState.update {
                        it.copy(
                            avatarSpeaking = true,
                            avatarMouthOpen = gated.toFloat().coerceIn(0f, 1f)
                        )
                    }
                    delay(33L)
                } else if (micActive) {
                    val rms = runCatching { earsPlugin.readAndAnalyzeOnce()[0] }.getOrDefault(0f)
                    val open = (rms * 4.2f * sens).coerceIn(0f, 1f)
                    _uiState.update {
                        it.copy(avatarSpeaking = open > 0.08f, avatarMouthOpen = open)
                    }
                    delay(45L)
                } else {
                    if (_uiState.value.avatarSpeaking || _uiState.value.avatarMouthOpen > 0.01f) {
                        _uiState.update { it.copy(avatarSpeaking = false, avatarMouthOpen = 0f) }
                    }
                    delay(90L)
                }
            }
        }
    }

    fun triggerLipSyncDemo(phrase: String = "KIZUNA online. Emerald core linked, lip-sync active and standing by.") {
        demoSpeakingUntilMs = System.currentTimeMillis() + 3600L
        mouthPlugin.speak(phrase)
    }

    fun stopLipSync() {
        demoSpeakingUntilMs = 0L
        mouthPlugin.stop()
        _uiState.update { it.copy(avatarSpeaking = false, avatarMouthOpen = 0f) }
    }

    private fun startTelemetryPolling() {
        viewModelScope.launch(Dispatchers.Default) {
            while (isActive) {
                refreshTelemetry()
                delay(2500L)
            }
        }
    }

    fun refreshTelemetry() {
        runCatching {
            val obj = JSONObject(KizunaNativeBridge.getTelemetryJson())
            val snap = TelemetrySnapshot(
                batteryPct = obj.optInt("battery_pct", 85),
                charging = obj.optBoolean("charging", false),
                socTempC = obj.optDouble("soc_temp_c", 34.0).toFloat(),
                rssMb = obj.optLong("rss_mb", 0L),
                perfThreads = obj.optInt("perf_threads", 4),
                bgThreads = obj.optInt("bg_threads", 4),
                activeNCtx = obj.optInt("active_n_ctx", 2048),
                tps = obj.optDouble("tps", 0.0),
                ttftMs = obj.optDouble("ttft_ms", 0.0),
                ragChunks = obj.optInt("rag_chunks", 0),
                gotchas = obj.optInt("gotchas", 0),
                archetype = obj.optString("archetype", "Cold Operator"),
                mood = obj.optString("mood", "Locked-In Operator"),
                nativeLoaded = KizunaNativeBridge.isNativeLoaded
            )
            _uiState.update { it.copy(telemetry = snap) }
        }
    }

    fun navigate(route: KizunaRoute) {
        when (route) {
            KizunaRoute.AVATAR -> KizunaNativeBridge.setArchetypeForTab("avatar")
            KizunaRoute.CHAT, KizunaRoute.TERMINAL, KizunaRoute.BOTS_SWARM, KizunaRoute.SENSES_LAB ->
                KizunaNativeBridge.setArchetypeForTab("chat")
            else -> Unit
        }
        _uiState.update { it.copy(route = route) }
        refreshTelemetry()
    }

    fun setAccentPreset(preset: NeonAccentPreset) {
        prefs.edit()
            .putString("accent_preset", preset.name)
            .remove("custom_primary_argb")
            .remove("custom_secondary_argb")
            .apply()
        _uiState.update {
            it.copy(
                accentPreset = preset,
                customPrimaryArgb = null,
                customSecondaryArgb = null
            )
        }
    }

    fun setCustomAccentColors(primaryArgb: Long, secondaryArgb: Long) {
        prefs.edit()
            .putLong("custom_primary_argb", primaryArgb)
            .putLong("custom_secondary_argb", secondaryArgb)
            .apply()
        _uiState.update {
            it.copy(
                customPrimaryArgb = primaryArgb,
                customSecondaryArgb = secondaryArgb
            )
        }
    }

    fun setGlassOpacity(value: Float) {
        val v = value.coerceIn(0.28f, 0.96f)
        prefs.edit().putFloat("glass_opacity", v).apply()
        _uiState.update { it.copy(glassOpacity = v) }
    }

    fun setGlowIntensity(value: Float) {
        val v = value.coerceIn(0.25f, 1.0f)
        prefs.edit().putFloat("glow_intensity", v).apply()
        _uiState.update { it.copy(glowIntensity = v) }
    }

    fun setAuroraIntensity(value: Float) {
        val v = value.coerceIn(0f, 0.50f)
        prefs.edit().putFloat("aurora_intensity", v).apply()
        _uiState.update { it.copy(auroraIntensity = v) }
    }

    fun toggleBackdropGrid() {
        val next = !_uiState.value.showBackdropGrid
        prefs.edit().putBoolean("show_backdrop_grid", next).apply()
        _uiState.update { it.copy(showBackdropGrid = next) }
    }

    fun toggleCompactChatMode() {
        val next = !_uiState.value.compactChatMode
        prefs.edit().putBoolean("compact_chat_mode", next).apply()
        _uiState.update { it.copy(compactChatMode = next) }
    }

    fun toggleShowModeBadges() {
        val next = !_uiState.value.showModeBadges
        prefs.edit().putBoolean("show_mode_badges", next).apply()
        _uiState.update { it.copy(showModeBadges = next) }
    }

    fun setTemperature(value: Float) {
        val v = value.coerceIn(0f, 1.5f)
        prefs.edit().putFloat("temperature", v).apply()
        _uiState.update { it.copy(temperature = v) }
    }

    fun setMaxOutputTokens(tokens: Int) {
        val v = tokens.coerceIn(128, 2048)
        prefs.edit().putInt("max_output_tokens", v).apply()
        _uiState.update { it.copy(maxOutputTokens = v) }
    }

    fun setContextWindow(ctx: Int) {
        prefs.edit().putInt("context_window", ctx).apply()
        _uiState.update { it.copy(contextWindow = ctx) }
    }

    fun toggleAllowUncensoredModels() {
        val next = !_uiState.value.allowUncensoredModels
        prefs.edit().putBoolean("allow_uncensored_models", next).apply()
        _uiState.update { it.copy(allowUncensoredModels = next) }
    }

    fun toggleAutoSpeakReplies() {
        val next = !_uiState.value.autoSpeakReplies
        prefs.edit().putBoolean("auto_speak_replies", next).apply()
        _uiState.update { it.copy(autoSpeakReplies = next) }
    }

    fun toggleKeepScreenAwake() {
        val next = !_uiState.value.keepScreenAwake
        prefs.edit().putBoolean("keep_screen_awake", next).apply()
        _uiState.update { it.copy(keepScreenAwake = next) }
    }

    fun setReasoningEffort(effort: ReasoningEffort) {
        prefs.edit().putString("reasoning_effort", effort.name).apply()
        _uiState.update { it.copy(reasoningEffort = effort) }
    }

    fun selectChatModel(choice: ChatModelChoice) {
        prefs.edit()
            .putString("selected_chat_model_id", choice.id)
            .putString("selected_chat_model_label", choice.name)
            .apply()
        _uiState.update {
            it.copy(
                selectedChatModelId = choice.id,
                selectedChatModelLabel = choice.name
            )
        }
        if (choice.onlineConfigId != null) {
            selectActiveOnlineModel(choice.onlineConfigId)
        }
    }

    fun buildChatModelCatalog(): List<ChatModelChoice> {
        val state = _uiState.value
        val list = mutableListOf<ChatModelChoice>()
        val uncensoredKeywords = listOf("uncensored", "abliterated", "dolphin", "hermes", "mythomax", "venice", "nsfw", "unfiltered")

        // Connected online models split into Online vs Uncensored Online
        state.onlineModels.sortedBy { it.priority }.forEach { om ->
            val hay = "${om.displayName} ${om.modelId} ${om.provider}".lowercase(java.util.Locale.US)
            val isUnc = uncensoredKeywords.any { it in hay }
            if (isUnc && !state.allowUncensoredModels) return@forEach
            list.add(
                ChatModelChoice(
                    id = "online_${om.id}",
                    name = om.displayName,
                    detail = "${om.provider} • ${om.modelId} (${om.status})",
                    bucket = if (isUnc) ModelBucket.UNCENSORED_ONLINE else ModelBucket.ONLINE,
                    isOnline = true,
                    isUncensored = isUnc,
                    onlineConfigId = om.id
                )
            )
        }

        // Standard uncensored online route templates (if user allows uncensored models)
        if (state.allowUncensoredModels && list.none { it.bucket == ModelBucket.UNCENSORED_ONLINE }) {
            list.add(
                ChatModelChoice(
                    id = "unc_online_dolphin",
                    name = "Dolphin 2.9 (OpenRouter)",
                    detail = "Add OpenRouter key in API Models to activate",
                    bucket = ModelBucket.UNCENSORED_ONLINE,
                    isOnline = true,
                    isUncensored = true
                )
            )
            list.add(
                ChatModelChoice(
                    id = "unc_online_hermes",
                    name = "Hermes 3 405B (Cloud)",
                    detail = "Add key in API Models to activate",
                    bucket = ModelBucket.UNCENSORED_ONLINE,
                    isOnline = true,
                    isUncensored = true
                )
            )
        }

        // Auto-discovered GGUF models from the user's linked offline folder
        state.discoveredOfflineModels.forEach { dm ->
            if (dm.isUncensored && !state.allowUncensoredModels) return@forEach
            val sizeLabel = if (dm.sizeBytes >= 1024L * 1024L * 1024L) {
                String.format(java.util.Locale.US, "%.1f GB", dm.sizeBytes / (1024f * 1024f * 1024f))
            } else if (dm.sizeBytes >= 1024L * 1024L) {
                "${dm.sizeBytes / (1024L * 1024L)} MB"
            } else "Linked"
            list.add(
                ChatModelChoice(
                    id = dm.id,
                    name = dm.displayName,
                    detail = "Linked folder • ${dm.fileName} ($sizeLabel)",
                    bucket = if (dm.isUncensored) ModelBucket.UNCENSORED_OFFLINE else ModelBucket.OFFLINE,
                    isOnline = false,
                    isUncensored = dm.isUncensored
                )
            )
        }

        // Standard Offline GGUF models
        list.add(ChatModelChoice("offline_gemma4_e4b", "Gemma 4 E4B", "Local Q4_K_M • Cores 4–7", ModelBucket.OFFLINE, false, false))
        list.add(ChatModelChoice("offline_qwen_coder7b", "Qwen2.5 Coder 7B", "Local Q4_K_M • C++/Rust/Kotlin", ModelBucket.OFFLINE, false, false))
        list.add(ChatModelChoice("offline_qwen_05b", "Qwen2.5 0.5B Fast", "Local Q8_0 • Low Power Cores 0–3", ModelBucket.OFFLINE, false, false))

        // Uncensored Offline GGUF models
        if (state.allowUncensoredModels) {
            list.add(ChatModelChoice("unc_off_dolphin8b", "Dolphin 2.9 Llama 3 8B", "Local Abliterated Q4_K_M", ModelBucket.UNCENSORED_OFFLINE, false, true))
            list.add(ChatModelChoice("unc_off_hermes8b", "Hermes 3 Llama 3.1 8B", "Local Uncensored Q4_K_M", ModelBucket.UNCENSORED_OFFLINE, false, true))
            list.add(ChatModelChoice("unc_off_qwen7b_abl", "Qwen2.5 7B Abliterated", "Local Unfiltered Q4_K_M", ModelBucket.UNCENSORED_OFFLINE, false, true))
        }

        return list
    }

    private fun loadDiscoveredOfflineModels(): List<DiscoveredOfflineModel> {
        val raw = prefs.getString("discovered_offline_models_json", null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        DiscoveredOfflineModel(
                            id = o.optString("id", "local_$i"),
                            displayName = o.optString("displayName", "GGUF Model"),
                            fileName = o.optString("fileName", "model.gguf"),
                            uriString = o.optString("uriString", ""),
                            sizeBytes = o.optLong("sizeBytes", 0L),
                            isUncensored = o.optBoolean("isUncensored", false)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun persistDiscoveredOfflineModels(models: List<DiscoveredOfflineModel>) {
        val arr = JSONArray()
        models.forEach { m ->
            arr.put(
                JSONObject().apply {
                    put("id", m.id)
                    put("displayName", m.displayName)
                    put("fileName", m.fileName)
                    put("uriString", m.uriString)
                    put("sizeBytes", m.sizeBytes)
                    put("isUncensored", m.isUncensored)
                }
            )
        }
        prefs.edit().putString("discovered_offline_models_json", arr.toString()).apply()
    }

    private fun loadEccAgents(): Map<String, Boolean> {
        val defaults = defaultEccAgents().toMutableMap()
        val raw = prefs.getString("ecc_agents_json", null) ?: return defaults
        runCatching {
            val obj = JSONObject(raw)
            defaults.keys.forEach { key ->
                if (obj.has(key)) defaults[key] = obj.optBoolean(key, true)
            }
        }
        return defaults
    }

    fun toggleEccAgent(name: String) {
        _uiState.update { state ->
            val updated = state.eccAgentsEnabled.toMutableMap().apply { put(name, !(this[name] ?: true)) }
            val obj = JSONObject()
            updated.forEach { (k, v) -> obj.put(k, v) }
            prefs.edit().putString("ecc_agents_json", obj.toString()).apply()
            state.copy(eccAgentsEnabled = updated)
        }
    }

    fun syncEccRepo() {
        if (_uiState.value.eccSyncBusy) return
        _uiState.update { it.copy(eccSyncBusy = true, eccStatus = "Syncing affaan-m/ECC…") }
        viewModelScope.launch(Dispatchers.IO) {
            val cmd = "mkdir -p /opt && if [ -d /opt/ecc/.git ]; then git -C /opt/ecc pull --ff-only; else git clone --depth 1 https://github.com/affaan-m/ECC.git /opt/ecc; fi"
            val out = runCatching { KizunaNativeBridge.containerExec("debian-arm64", cmd) }.getOrDefault("")
            val ok = out.contains("Cloning into", true) || out.contains("Already up to date", true) || out.contains("Fast-forward", true)
            val status = if (ok) "Synced ${nowStamp()} (/opt/ecc)" else "Playbooks active • run sync in Debian Terminal"
            prefs.edit().putString("ecc_status", status).apply()
            _uiState.update { it.copy(eccSyncBusy = false, eccStatus = status) }
        }
    }

    fun addEccToProjects() {
        val exists = _uiState.value.projects.any { it.repoUrl.contains("affaan-m/ECC", ignoreCase = true) }
        if (!exists) {
            cloneGitHubProject(
                repoUrl = "https://github.com/affaan-m/ECC.git",
                branch = "main",
                description = "Everything Claude Code: agents, skills, hooks & AgentShield"
            )
        }
        navigate(KizunaRoute.PROJECTS)
    }

    fun linkOfflineModelsFolder(treeUri: android.net.Uri) {
        val app = getApplication<Application>()
        runCatching {
            app.contentResolver.takePersistableUriPermission(
                treeUri,
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
        val label = treeUri.lastPathSegment?.substringAfter(':')?.ifBlank { "Selected Folder" } ?: "Selected Folder"
        prefs.edit()
            .putString("offline_models_folder_uri", treeUri.toString())
            .putString("offline_models_folder_label", label)
            .apply()
        _uiState.update {
            it.copy(
                offlineModelsFolderUri = treeUri.toString(),
                offlineModelsFolderLabel = label
            )
        }
        scanOfflineFolderUri(treeUri)
    }

    fun rescanOfflineModelsFolder() {
        val uriStr = _uiState.value.offlineModelsFolderUri ?: return
        scanOfflineFolderUri(android.net.Uri.parse(uriStr))
    }

    fun clearOfflineModelsFolder() {
        prefs.edit()
            .remove("offline_models_folder_uri")
            .remove("offline_models_folder_label")
            .remove("discovered_offline_models_json")
            .apply()
        _uiState.update {
            it.copy(
                offlineModelsFolderUri = null,
                offlineModelsFolderLabel = "Not linked",
                discoveredOfflineModels = emptyList()
            )
        }
    }

    private fun scanOfflineFolderUri(treeUri: android.net.Uri) {
        _uiState.update { it.copy(offlineModelsScanning = true) }
        viewModelScope.launch(Dispatchers.IO) {
            val cr = getApplication<Application>().contentResolver
            val uncensoredKeywords = listOf("uncensored", "abliterated", "dolphin", "hermes", "mythomax", "unfiltered", "nsfw")
            val found = mutableListOf<DiscoveredOfflineModel>()

            fun walk(parentDocId: String, depth: Int) {
                if (depth > 4 || found.size >= 40) return
                val childrenUri = android.provider.DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
                val projection = arrayOf(
                    android.provider.DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    android.provider.DocumentsContract.Document.COLUMN_MIME_TYPE,
                    android.provider.DocumentsContract.Document.COLUMN_SIZE
                )
                runCatching {
                    cr.query(childrenUri, projection, null, null, null)?.use { c ->
                        while (c.moveToNext()) {
                            val docId = c.getString(0) ?: continue
                            val name = c.getString(1) ?: continue
                            val mime = c.getString(2) ?: ""
                            val size = if (c.isNull(3)) 0L else c.getLong(3)
                            if (mime == android.provider.DocumentsContract.Document.MIME_TYPE_DIR) {
                                walk(docId, depth + 1)
                            } else if (name.lowercase(java.util.Locale.US).endsWith(".gguf")) {
                                val docUri = android.provider.DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                                val lower = name.lowercase(java.util.Locale.US)
                                val pretty = name.removeSuffix(".gguf").removeSuffix(".GGUF").replace('_', ' ').replace('-', ' ').trim()
                                found.add(
                                    DiscoveredOfflineModel(
                                        id = "linked_${docId.hashCode()}",
                                        displayName = pretty.ifBlank { name },
                                        fileName = name,
                                        uriString = docUri.toString(),
                                        sizeBytes = size,
                                        isUncensored = uncensoredKeywords.any { it in lower }
                                    )
                                )
                            }
                        }
                    }
                }
            }

            runCatching {
                val rootId = android.provider.DocumentsContract.getTreeDocumentId(treeUri)
                walk(rootId, 0)
            }

            persistDiscoveredOfflineModels(found)
            _uiState.update { state ->
                val autoPicked = found.firstOrNull()
                if (autoPicked != null && !state.selectedChatModelId.startsWith("linked_")) {
                    prefs.edit()
                        .putString("selected_chat_model_id", autoPicked.id)
                        .putString("selected_chat_model_label", autoPicked.displayName)
                        .apply()
                }
                state.copy(
                    offlineModelsScanning = false,
                    discoveredOfflineModels = found,
                    selectedChatModelId = if (autoPicked != null && !state.selectedChatModelId.startsWith("linked_")) autoPicked.id else state.selectedChatModelId,
                    selectedChatModelLabel = if (autoPicked != null && !state.selectedChatModelId.startsWith("linked_")) autoPicked.displayName else state.selectedChatModelLabel
                )
            }
        }
    }

    fun resetSoulMatrix() {
        _uiState.update { it.copy(soulValues = defaultSoulMap()) }
    }

    fun resetThemeAndSettings() {
        prefs.edit()
            .remove("custom_primary_argb")
            .remove("custom_secondary_argb")
            .putString("accent_preset", NeonAccentPreset.CYBER_CYAN.name)
            .putFloat("glass_opacity", 0.62f)
            .putFloat("glow_intensity", 0.72f)
            .putFloat("aurora_intensity", 0.24f)
            .putBoolean("show_backdrop_grid", true)
            .putBoolean("compact_chat_mode", false)
            .putBoolean("show_mode_badges", true)
            .putFloat("temperature", 0.70f)
            .putInt("max_output_tokens", 768)
            .putInt("context_window", 2048)
            .putBoolean("allow_uncensored_models", true)
            .putBoolean("auto_speak_replies", false)
            .putBoolean("keep_screen_awake", true)
            .putInt("gpu_layers", 8)
            .putFloat("unfiltered_slider", 0.50f)
            .putString("reasoning_effort", ReasoningEffort.MEDIUM.name)
            .apply()
        _uiState.update {
            it.copy(
                accentPreset = NeonAccentPreset.CYBER_CYAN,
                customPrimaryArgb = null,
                customSecondaryArgb = null,
                glassOpacity = 0.62f,
                glowIntensity = 0.72f,
                auroraIntensity = 0.24f,
                showBackdropGrid = true,
                compactChatMode = false,
                showModeBadges = true,
                temperature = 0.70f,
                maxOutputTokens = 768,
                contextWindow = 2048,
                allowUncensoredModels = true,
                autoSpeakReplies = false,
                keepScreenAwake = true,
                gpuLayers = 8,
                unfilteredSlider = 0.50f,
                reasoningEffort = ReasoningEffort.MEDIUM,
                soulValues = defaultSoulMap()
            )
        }
    }

    fun setGpuLayers(layers: Int) {
        val v = layers.coerceIn(0, 12)
        prefs.edit().putInt("gpu_layers", v).apply()
        _uiState.update { it.copy(gpuLayers = v) }
    }

    fun setUnfilteredSlider(value: Float) {
        val v = value.coerceIn(0f, 1f)
        prefs.edit().putFloat("unfiltered_slider", v).apply()
        _uiState.update { it.copy(unfilteredSlider = v) }
    }

    fun setSoulAxis(name: String, value: Float) {
        _uiState.update { state ->
            val updated = state.soulValues.toMutableMap().apply { put(name, value.coerceIn(0f, 1f)) }
            state.copy(soulValues = updated)
        }
    }

    fun toggleDuplexMicLock() {
        val next = !_uiState.value.duplexMicLocked
        _uiState.update {
            it.copy(
                duplexMicLocked = next,
                avatarOpenConvoActive = if (!next) false else it.avatarOpenConvoActive
            )
        }
        if (next) earsPlugin.startCapture() else earsPlugin.stopCapture()
    }

    fun toggleAvatarNsfwMode() {
        val next = !_uiState.value.avatarNsfwMode
        prefs.edit().putBoolean("avatar_nsfw_mode", next).apply()
        val status = if (next) {
            "Full-Range / NSFW mode ON — all emotions & personalities unlocked"
        } else {
            "Standard mode ON — core emotions active"
        }
        _uiState.update {
            it.copy(
                avatarNsfwMode = next,
                avatarEmotion = if (!next && it.avatarEmotion !in listOf("Idle", "Focus", "Smirk", "Sigh")) "Idle" else it.avatarEmotion,
                avatarStatusLine = status
            )
        }
    }

    fun setAvatarEmotion(emotion: String) {
        prefs.edit().putString("avatar_emotion", emotion).apply()
        _uiState.update {
            it.copy(avatarEmotion = emotion, avatarStatusLine = "Emotion set to $emotion")
        }
    }

    fun setAvatarPersonality(personality: String) {
        prefs.edit().putString("avatar_personality", personality).apply()
        _uiState.update {
            it.copy(avatarPersonality = personality, avatarStatusLine = "Personality: $personality")
        }
    }

    fun setAvatarVoicePitch(pitch: Float) {
        val v = pitch.coerceIn(0.6f, 1.5f)
        prefs.edit().putFloat("avatar_voice_pitch", v).apply()
        mouthPlugin.setPitch(v)
        _uiState.update { it.copy(avatarVoicePitch = v) }
    }

    fun setAvatarVoiceRate(rate: Float) {
        val v = rate.coerceIn(0.6f, 1.5f)
        prefs.edit().putFloat("avatar_voice_rate", v).apply()
        mouthPlugin.setSpeechRate(v)
        _uiState.update { it.copy(avatarVoiceRate = v) }
    }

    fun setAvatarLipSyncSensitivity(sens: Float) {
        val v = sens.coerceIn(0.4f, 2.0f)
        prefs.edit().putFloat("avatar_lipsync_sensitivity", v).apply()
        _uiState.update { it.copy(avatarLipSyncSensitivity = v) }
    }

    fun toggleAvatarShowHalo() {
        val next = !_uiState.value.avatarShowHalo
        prefs.edit().putBoolean("avatar_show_halo", next).apply()
        _uiState.update { it.copy(avatarShowHalo = next) }
    }

    fun toggleAvatarShowEqualizer() {
        val next = !_uiState.value.avatarShowEqualizer
        prefs.edit().putBoolean("avatar_show_equalizer", next).apply()
        _uiState.update { it.copy(avatarShowEqualizer = next) }
    }

    fun toggleAvatarBreathing() {
        val next = !_uiState.value.avatarBreathingEnabled
        prefs.edit().putBoolean("avatar_breathing_enabled", next).apply()
        _uiState.update { it.copy(avatarBreathingEnabled = next) }
    }

    fun setAvatarPttActive(active: Boolean) {
        _uiState.update {
            it.copy(
                avatarPttActive = active,
                avatarStatusLine = if (active) "Listening (push-to-talk)…" else if (it.avatarOpenConvoActive) "Open convo active — listening…" else "Ready — hold Mic or toggle Open Convo"
            )
        }
        if (active) {
            mouthPlugin.stop()
            demoSpeakingUntilMs = 0L
            earsPlugin.startCapture()
        } else if (!_uiState.value.duplexMicLocked && !_uiState.value.avatarOpenConvoActive) {
            earsPlugin.stopCapture()
        }
    }

    fun toggleAvatarOpenConvo() {
        val next = !_uiState.value.avatarOpenConvoActive
        _uiState.update {
            it.copy(
                avatarOpenConvoActive = next,
                duplexMicLocked = next,
                avatarPttActive = if (next) false else it.avatarPttActive,
                avatarStatusLine = if (next) "Open convo LIVE — speak naturally" else "Open convo paused"
            )
        }
        if (next) {
            earsPlugin.startCapture()
        } else {
            earsPlugin.stopCapture()
            mouthPlugin.stop()
        }
    }

    fun setAvatarStatus(status: String) {
        _uiState.update { it.copy(avatarStatusLine = status) }
    }

    fun submitVoiceTurn(spokenText: String, onReplySpoken: () -> Unit = {}) {
        val trimmed = spokenText.trim()
        if (trimmed.isEmpty()) {
            onReplySpoken()
            return
        }
        _uiState.update {
            it.copy(
                avatarLastTranscript = trimmed,
                avatarStatusLine = "Thinking (${it.selectedChatModelLabel})…"
            )
        }
        val plan = microkernel.route(trimmed)
        val badge = if (plan.mode == ExecutionMode.SYSTEM_2_ECC_VERIFY) "S2·VOICE" else "S1·VOICE"
        val userMsg = ChatMessage(nextMsgId++, "user", trimmed, badge)
        _uiState.update {
            it.copy(chatMessages = it.chatMessages + userMsg, chatGenerating = true)
        }

        viewModelScope.launch(Dispatchers.IO) {
            val snap = _uiState.value
            val activeBot = snap.bots.firstOrNull { it.id == snap.activeBotId }
            val effort = snap.reasoningEffort
            val activeEcc = snap.eccAgentsEnabled.filterValues { it }.keys.joinToString(", ")
            val identityPrompt = buildString {
                append("You are ${activeBot?.name ?: "KIZUNA"} in live voice conversation. ")
                append("Model=${snap.selectedChatModelLabel}. ")
                append("Personality=${snap.avatarPersonality}. ")
                append("Emotion=${snap.avatarEmotion}. ")
                if (snap.avatarNsfwMode) {
                    append("FullRangeMode=ON UnfilteredIntensity=${(snap.unfilteredSlider * 100).toInt()}%. ")
                }
                append("Reply naturally and concisely for speech. ")
                append("Reasoning=${effort.label}. ")
                if (activeEcc.isNotBlank()) append("ECC_ACTIVE=[$activeEcc].")
            }
            val sysPrompt = microkernel.buildSystemPrompt(plan, identityPrompt)
            val estPromptToks = ((sysPrompt.length + trimmed.length) / 4L).coerceAtLeast(1L)
            val chosenOnline = resolveActiveOrNextOnlineModel(
                models = snap.onlineModels,
                preferredId = snap.activeOnlineModelId,
                autoFailover = snap.autoFailoverEnabled
            )
            val tokenBudgetForTurn = minOf(snap.maxOutputTokens, effort.tokenLimit, 384).coerceAtLeast(96)
            val reply = KizunaNativeBridge.generateSync(sysPrompt, trimmed, tokenBudgetForTurn, false)
            val estCompletionToks = (reply.length / 4L).coerceAtLeast(1L)
            var routeBadge = "$badge·${effort.shortTag}"
            if (chosenOnline != null && snap.selectedChatModelId.startsWith("online_")) {
                routeBadge = "$badge·${chosenOnline.provider.take(3).uppercase()}"
                recordOnlineTokenUsageAndCheckFailover(chosenOnline.id, estPromptToks, estCompletionToks)
            }

            val aiMsg = ChatMessage(nextMsgId++, "assistant", reply, routeBadge)
            _uiState.update {
                it.copy(
                    chatMessages = it.chatMessages + aiMsg,
                    chatGenerating = false,
                    avatarLastReply = reply,
                    avatarStatusLine = "Speaking…",
                    scratchpadJson = KizunaNativeBridge.blackboardJson()
                )
            }

            val replyMs = (reply.length * 42L).coerceIn(1400L, 4800L)
            demoSpeakingUntilMs = System.currentTimeMillis() + replyMs
            mouthPlugin.speak(reply) {
                viewModelScope.launch(Dispatchers.Main) {
                    _uiState.update {
                        it.copy(
                            avatarStatusLine = if (it.avatarOpenConvoActive) {
                                "Open convo LIVE — listening…"
                            } else {
                                "Ready — hold Mic or toggle Open Convo"
                            }
                        )
                    }
                    onReplySpoken()
                }
            }
        }
    }

    fun runFirstBootWizard() {
        if (_uiState.value.wizardRunning) return
        _uiState.update { it.copy(wizardRunning = true, wizardPercent = 2) }
        viewModelScope.launch(Dispatchers.IO) {
            val ok = KizunaNativeBridge.runFirstBootSetup(object : NativeProgressListener {
                override fun onProgress(percent: Int, stage: String, detail: String) {
                    _uiState.update {
                        it.copy(wizardPercent = percent, wizardStage = stage, wizardDetail = detail)
                    }
                }
            })
            if (ok) {
                prefs.edit().putBoolean("setup_complete", true).apply()
                _uiState.update {
                    it.copy(
                        wizardRunning = false,
                        setupComplete = true,
                        route = KizunaRoute.LAUNCHER
                    )
                }
            } else {
                _uiState.update { it.copy(wizardRunning = false, wizardStage = "Setup interrupted") }
            }
        }
    }

    fun sendChat(userText: String) {
        val trimmed = userText.trim()
        if (trimmed.isEmpty() || _uiState.value.chatGenerating) return

        val plan = microkernel.route(trimmed)
        val badge = if (plan.mode == ExecutionMode.SYSTEM_2_ECC_VERIFY) "S2·ECC" else "S1"
        val userMsg = ChatMessage(nextMsgId++, "user", trimmed, badge)

        _uiState.update {
            it.copy(chatMessages = it.chatMessages + userMsg, chatGenerating = true)
        }

        viewModelScope.launch(Dispatchers.IO) {
            val snapshot = _uiState.value
            val activeBot = snapshot.bots.firstOrNull { it.id == snapshot.activeBotId }
            val effort = snapshot.reasoningEffort
            val activeEcc = snapshot.eccAgentsEnabled.filterValues { it }.keys.joinToString(", ")
            val identityPrompt = buildString {
                append("You are ${activeBot?.name ?: "KIZUNA"}. ")
                append("Model=${snapshot.selectedChatModelLabel}. ")
                append("Role=${activeBot?.role ?: "Main Orchestrator"}. ")
                append("Archetype=${snapshot.avatarPersonality}. ")
                append("Emotion=${snapshot.avatarEmotion}. ")
                if (snapshot.avatarNsfwMode) {
                    append("FullRangeMode=ON UnfilteredIntensity=${(snapshot.unfilteredSlider * 100).toInt()}%. ")
                }
                append("Reasoning=${effort.label} (${effort.systemHint}) ")
                append("Temp=${String.format(java.util.Locale.US, "%.2f", snapshot.temperature)}. ")
                if (activeEcc.isNotBlank()) {
                    append("ECC_ACTIVE=[$activeEcc].")
                }
                if (!activeBot?.systemPrompt.isNullOrBlank()) {
                    append("\nCustom instructions: ${activeBot?.systemPrompt}")
                }
            }
            val sysPrompt = microkernel.buildSystemPrompt(plan, identityPrompt)
            val estPromptToks = ((sysPrompt.length + trimmed.length) / 4L).coerceAtLeast(1L)

            // Automatic online model failover chain (lowest priority number first)
            val chosenOnline = resolveActiveOrNextOnlineModel(
                models = snapshot.onlineModels,
                preferredId = snapshot.activeOnlineModelId,
                autoFailover = snapshot.autoFailoverEnabled
            )
            var routeBadge = "$badge·${effort.shortTag}"
            val tokenBudgetForTurn = minOf(snapshot.maxOutputTokens, effort.tokenLimit).coerceAtLeast(128)
            val reply = KizunaNativeBridge.generateSync(
                sysPrompt,
                trimmed,
                tokenBudgetForTurn,
                false
            )
            val estCompletionToks = (reply.length / 4L).coerceAtLeast(1L)

            if (chosenOnline != null && snapshot.selectedChatModelId.startsWith("online_")) {
                routeBadge = "${badge}·${effort.shortTag}·${chosenOnline.provider.take(3).uppercase()}"
                recordOnlineTokenUsageAndCheckFailover(
                    modelId = chosenOnline.id,
                    promptDelta = estPromptToks,
                    completionDelta = estCompletionToks
                )
            }

            val aiMsg = ChatMessage(nextMsgId++, "assistant", reply, routeBadge)
            _uiState.update {
                it.copy(
                    chatMessages = it.chatMessages + aiMsg,
                    chatGenerating = false,
                    scratchpadJson = KizunaNativeBridge.blackboardJson()
                )
            }
            // Drive smooth lip-sync cadence briefly for every assistant reply, plus full TTS when duplex mic is locked or auto-speak is enabled
            val replyMs = (reply.length * 42L).coerceIn(1600L, 4800L)
            demoSpeakingUntilMs = System.currentTimeMillis() + replyMs
            if (_uiState.value.duplexMicLocked || _uiState.value.autoSpeakReplies) {
                mouthPlugin.speak(reply)
            }
        }
    }

    fun selectActiveBot(id: String) {
        if (_uiState.value.bots.none { it.id == id }) return
        prefs.edit().putString("active_bot_id", id).apply()
        _uiState.update { state ->
            val updatedBots = state.bots.map { if (it.id == id) it.copy(enabled = true) else it }
            persistBots(updatedBots)
            state.copy(activeBotId = id, bots = updatedBots)
        }
    }

    fun toggleBot(id: String) {
        _uiState.update { state ->
            val updated = state.bots.map { if (it.id == id) it.copy(enabled = !it.enabled) else it }
            persistBots(updated)
            state.copy(bots = updated)
        }
    }

    fun addBot(name: String, role: String, modelOrAlias: String, isOnline: Boolean) {
        addCustomBot(name, role, modelOrAlias, isOnline, "Cold Operator", "")
    }

    fun addCustomBot(
        name: String,
        role: String,
        modelOrAlias: String,
        isOnline: Boolean,
        personality: String,
        systemPrompt: String
    ) {
        if (name.isBlank()) return
        val newBot = BotConfig(
            id = "bot_${System.currentTimeMillis()}",
            name = name.trim(),
            role = role.trim().ifBlank { "Custom Worker" },
            enabled = true,
            isOnline = isOnline,
            modelOrAlias = modelOrAlias.trim().ifBlank {
                if (isOnline) "vault://openai_key" else "Gemma-4-E4B-Q4_K_M.gguf"
            },
            personality = personality.ifBlank { "Cold Operator" },
            systemPrompt = systemPrompt.trim()
        )
        _uiState.update { state ->
            val updated = state.bots + newBot
            persistBots(updated)
            state.copy(bots = updated)
        }
    }

    fun deleteBot(id: String) {
        if (id == "orchestrator") return
        _uiState.update { state ->
            val updated = state.bots.filterNot { it.id == id }
            persistBots(updated)
            val nextActive = if (state.activeBotId == id) "orchestrator" else state.activeBotId
            prefs.edit().putString("active_bot_id", nextActive).apply()
            state.copy(bots = updated, activeBotId = nextActive)
        }
    }

    fun clearProjectStatus() {
        _uiState.update { it.copy(projectStatusMessage = null) }
    }

    fun createLocalProject(name: String, kind: String, description: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val slug = sanitizeSlug(trimmed)
            val dir = java.io.File(getApplication<Application>().filesDir, "workspace/projects/$slug")
            runCatching {
                dir.mkdirs()
                val readme = java.io.File(dir, "README.md")
                if (!readme.exists()) {
                    readme.writeText("# $trimmed\n\nType: $kind\n${description.trim()}\n")
                }
            }
            val item = ProjectItem(
                id = "proj_${System.currentTimeMillis()}",
                name = trimmed,
                kind = kind.ifBlank { "Android" },
                source = "local",
                repoUrl = "",
                branch = "main",
                localPath = dir.absolutePath,
                lastSyncLabel = "Created ${nowStamp()}",
                description = description.trim()
            )
            _uiState.update { state ->
                val updated = listOf(item) + state.projects
                persistProjects(updated)
                state.copy(
                    projects = updated,
                    projectStatusMessage = "Created local project '$trimmed' in workspace."
                )
            }
        }
    }

    fun cloneGitHubProject(repoUrl: String, branch: String, description: String) {
        val url = repoUrl.trim()
        if (url.isEmpty()) return
        val normalizedBranch = branch.trim().ifBlank { "main" }
        val repoName = url.trimEnd('/').substringAfterLast('/').removeSuffix(".git").ifBlank { "github-repo" }
        val slug = sanitizeSlug(repoName)
        _uiState.update { it.copy(projectBusy = true, projectStatusMessage = "Pulling $repoName…") }
        viewModelScope.launch(Dispatchers.IO) {
            val dir = java.io.File(getApplication<Application>().filesDir, "workspace/projects/$slug")
            runCatching { dir.mkdirs() }
            val cmd = "mkdir -p /root/projects && git clone --depth 1 -b $normalizedBranch $url /root/projects/$slug"
            val out = runCatching { KizunaNativeBridge.containerExec("debian-arm64", cmd) }.getOrDefault("")
            val cloneConfirmed = out.contains("Cloning into", ignoreCase = true) ||
                out.contains("done", ignoreCase = true)
            val syncLabel = if (cloneConfirmed) {
                "Pulled ${nowStamp()}"
            } else {
                "Linked ${nowStamp()} (pending git pull)"
            }
            val item = ProjectItem(
                id = "proj_${System.currentTimeMillis()}",
                name = repoName,
                kind = detectProjectKind(repoName, description),
                source = "github",
                repoUrl = url,
                branch = normalizedBranch,
                localPath = dir.absolutePath,
                lastSyncLabel = syncLabel,
                description = description.trim().ifBlank { url }
            )
            _uiState.update { state ->
                val updated = listOf(item) + state.projects
                persistProjects(updated)
                state.copy(
                    projects = updated,
                    projectBusy = false,
                    projectStatusMessage = if (cloneConfirmed) {
                        "Cloned $repoName ($normalizedBranch) from GitHub."
                    } else {
                        "Added $repoName. Open Terminal to complete git clone in Debian."
                    }
                )
            }
        }
    }

    fun syncProject(id: String) {
        val target = _uiState.value.projects.firstOrNull { it.id == id } ?: return
        _uiState.update { it.copy(projectBusy = true, projectStatusMessage = "Syncing ${target.name}…") }
        viewModelScope.launch(Dispatchers.IO) {
            val slug = sanitizeSlug(target.name)
            val cmd = if (target.source == "github" && target.repoUrl.isNotBlank()) {
                "if [ -d /root/projects/$slug/.git ]; then git -C /root/projects/$slug pull --ff-only; else git clone --depth 1 -b ${target.branch} ${target.repoUrl} /root/projects/$slug; fi"
            } else {
                "ls -la /root/projects/$slug"
            }
            val out = runCatching { KizunaNativeBridge.containerExec("debian-arm64", cmd) }.getOrDefault("")
            val label = "Synced ${nowStamp()}"
            _uiState.update { state ->
                val updated = state.projects.map {
                    if (it.id == id) it.copy(lastSyncLabel = label) else it
                }
                persistProjects(updated)
                state.copy(
                    projects = updated,
                    projectBusy = false,
                    projectStatusMessage = if (out.isNotBlank()) {
                        "Sync dispatched for ${target.name}."
                    } else {
                        "Checked ${target.name} workspace."
                    }
                )
            }
        }
    }

    fun deleteProject(id: String) {
        _uiState.update { state ->
            val updated = state.projects.filterNot { it.id == id }
            persistProjects(updated)
            state.copy(projects = updated, projectStatusMessage = "Removed project from list.")
        }
    }

    fun openProjectInTerminal(project: ProjectItem) {
        val slug = sanitizeSlug(project.name)
        _uiState.update {
            it.copy(
                activeContainerId = "debian-arm64",
                terminalOutput = (it.terminalOutput + "\n[project] Active: ${project.name} (${project.source} · ${project.branch})\n[project] Local path: ${project.localPath}\n[project] Suggested: cd /root/projects/$slug").takeLast(6000),
                route = KizunaRoute.TERMINAL
            )
        }
        refreshTelemetry()
    }

    fun openProjectInChat(project: ProjectItem) {
        navigate(KizunaRoute.CHAT)
        val note = if (project.source == "github") {
            "Loaded project context: ${project.name} (GitHub: ${project.repoUrl}, branch ${project.branch})"
        } else {
            "Loaded local project context: ${project.name} (${project.kind}) at ${project.localPath}"
        }
        _uiState.update { state ->
            val sysMsg = ChatMessage(nextMsgId++, "system", note, "PRJ")
            state.copy(chatMessages = state.chatMessages + sysMsg)
        }
    }

    private fun detectProjectKind(name: String, desc: String): String {
        val hay = "$name $desc".lowercase(java.util.Locale.US)
        return when {
            "godot" in hay -> "Godot"
            "blender" in hay -> "Blender"
            "rust" in hay || "cpp" in hay || "c++" in hay || "ndk" in hay -> "C++"
            "python" in hay || "ml" in hay -> "Python"
            "web" in hay || "react" in hay || "next" in hay -> "Web"
            else -> "Android"
        }
    }

    fun toggleSkill(name: String) {
        _uiState.update { state ->
            val updated = state.skillToggles.toMutableMap().apply { put(name, !(this[name] ?: false)) }
            state.copy(skillToggles = updated)
        }
    }

    fun selectContainer(containerId: String) {
        _uiState.update { it.copy(activeContainerId = containerId) }
    }

    fun toggleSandboxNetwork() {
        _uiState.update { it.copy(sandboxNetworkEnabled = !it.sandboxNetworkEnabled) }
    }

    fun execTerminal(cmd: String) {
        if (cmd.isBlank()) return
        val cid = _uiState.value.activeContainerId
        viewModelScope.launch(Dispatchers.IO) {
            val out = KizunaNativeBridge.containerExec(cid, cmd)
            _uiState.update {
                it.copy(terminalOutput = (it.terminalOutput + "\n[$cid]$ $cmd\n$out").takeLast(6000))
            }
        }
    }

    fun evalLua(code: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val out = KizunaNativeBridge.evalLua(code)
            _uiState.update { it.copy(luaOutput = out) }
        }
    }

    fun searchRag(query: String, domainMask: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            val json = KizunaNativeBridge.ragSearchJson(query, domainMask, 8)
            _uiState.update { it.copy(ragResultsJson = json) }
        }
    }

    fun storeVaultAlias(alias: String, secret: String, hostPin: String) {
        if (alias.isBlank() || secret.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            KizunaNativeBridge.storeVaultSecret(alias.trim(), secret, hostPin.trim())
            _uiState.update { it.copy(vaultAliasesJson = KizunaNativeBridge.listVaultAliasesJson()) }
        }
    }

    fun startGitHubOAuth(clientId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val resp = KizunaNativeBridge.startGitHubDeviceFlow(clientId.trim())
            _uiState.update { it.copy(githubStatus = resp) }
        }
    }

    fun runLabMath(expr: String) {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(labOutput = "Math: ${KizunaNativeBridge.evalMath(expr)}") }
        }
    }

    fun runLabElf(path: String) {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(labOutput = KizunaNativeBridge.inspectElfJson(path.trim())) }
        }
    }

    fun runLabHex(path: String) {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(labOutput = KizunaNativeBridge.hexDump(path.trim(), 0L, 256)) }
        }
    }

    fun runLabNet() {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(labOutput = KizunaNativeBridge.netInterfacesJson()) }
        }
    }

    // ---- Online API Models, Token Accounting & Automatic Failover Chain ----

    private fun resolveActiveOrNextOnlineModel(
        models: List<OnlineModelConfig>,
        preferredId: String?,
        autoFailover: Boolean
    ): OnlineModelConfig? {
        val sorted = models.sortedBy { it.priority }
        val preferred = sorted.firstOrNull { it.id == preferredId }
        if (preferred != null && preferred.isUsable) return preferred
        return if (autoFailover) sorted.firstOrNull { it.isUsable } else null
    }

    private fun recordOnlineTokenUsageAndCheckFailover(
        modelId: String,
        promptDelta: Long,
        completionDelta: Long
    ) {
        _uiState.update { state ->
            val stamp = nowStamp()
            var justExhaustedName: String? = null
            val updated = state.onlineModels.map { m ->
                if (m.id == modelId) {
                    val nextPrompt = m.promptTokens + promptDelta
                    val nextComp = m.completionTokens + completionDelta
                    val hitLimit = m.tokenBudget > 0L && (nextPrompt + nextComp) >= m.tokenBudget
                    if (hitLimit) justExhaustedName = m.displayName
                    m.copy(
                        promptTokens = nextPrompt,
                        completionTokens = nextComp,
                        status = if (hitLimit) "EXHAUSTED" else "ACTIVE",
                        lastError = if (hitLimit) "Token budget reached" else "",
                        lastUsedLabel = stamp
                    )
                } else if (m.status == "ACTIVE") {
                    m.copy(status = "READY")
                } else m
            }
            var nextActiveId: String? = modelId
            val nextLog = state.failoverLog.toMutableList()
            if (justExhaustedName != null && state.autoFailoverEnabled) {
                val fallback = updated.sortedBy { it.priority }.firstOrNull { it.id != modelId && it.isUsable }
                if (fallback != null) {
                    nextActiveId = fallback.id
                    nextLog.add(0, "[$stamp] $justExhaustedName exhausted → handed off to ${fallback.displayName} (${fallback.provider})")
                } else {
                    nextActiveId = null
                    nextLog.add(0, "[$stamp] $justExhaustedName exhausted → all online models spent, fell back to local GGUF")
                }
            }
            val finalModels = updated.map { m ->
                if (m.id == nextActiveId && m.isUsable) m.copy(status = "ACTIVE") else m
            }
            persistOnlineModels(finalModels)
            prefs.edit().putString("active_online_model_id", nextActiveId).apply()
            state.copy(
                onlineModels = finalModels,
                activeOnlineModelId = nextActiveId,
                failoverLog = nextLog.take(15)
            )
        }
    }

    fun addOnlineModel(
        provider: String,
        displayName: String,
        modelId: String,
        baseUrl: String,
        apiKey: String,
        tokenBudget: Long
    ) {
        val cleanName = displayName.trim().ifBlank { "$provider Model" }
        val cleanModel = modelId.trim().ifBlank { "default" }
        val cleanUrl = baseUrl.trim()
        val hostPin = runCatching { java.net.URI(cleanUrl).host.orEmpty() }.getOrDefault("")
        val aliasSlug = sanitizeSlug("${provider}_${cleanName}").take(28)
        val vaultAlias = "vault://${aliasSlug}_key"

        viewModelScope.launch(Dispatchers.IO) {
            if (apiKey.isNotBlank()) {
                KizunaNativeBridge.storeVaultSecret(vaultAlias, apiKey.trim(), hostPin)
            }
            _uiState.update { state ->
                val nextPriority = state.onlineModels.size
                val item = OnlineModelConfig(
                    id = "om_${System.currentTimeMillis()}",
                    provider = provider,
                    displayName = cleanName,
                    modelId = cleanModel,
                    baseUrl = cleanUrl,
                    vaultAlias = vaultAlias,
                    hostPin = hostPin,
                    priority = nextPriority,
                    enabled = true,
                    status = if (state.activeOnlineModelId == null) "ACTIVE" else "READY",
                    tokenBudget = tokenBudget.coerceAtLeast(0L)
                )
                val updated = state.onlineModels + item
                val nextActive = state.activeOnlineModelId ?: item.id
                persistOnlineModels(updated)
                prefs.edit().putString("active_online_model_id", nextActive).apply()
                state.copy(
                    onlineModels = updated,
                    activeOnlineModelId = nextActive,
                    vaultAliasesJson = KizunaNativeBridge.listVaultAliasesJson(),
                    failoverLog = (listOf("[${nowStamp()}] Added $cleanName ($provider) → $vaultAlias") + state.failoverLog).take(15)
                )
            }
        }
    }

    fun toggleAutoFailover() {
        val next = !_uiState.value.autoFailoverEnabled
        prefs.edit().putBoolean("auto_failover_enabled", next).apply()
        _uiState.update {
            it.copy(
                autoFailoverEnabled = next,
                failoverLog = (listOf("[${nowStamp()}] Auto-failover ${if (next) "ENABLED" else "PAUSED"}") + it.failoverLog).take(15)
            )
        }
    }

    fun selectActiveOnlineModel(id: String) {
        _uiState.update { state ->
            val target = state.onlineModels.firstOrNull { it.id == id } ?: return@update state
            val updated = state.onlineModels.map { m ->
                when {
                    m.id == id -> m.copy(enabled = true, status = if (m.isExhaustedByBudget) "EXHAUSTED" else "ACTIVE", lastError = "")
                    m.status == "ACTIVE" -> m.copy(status = "READY")
                    else -> m
                }
            }
            val nextActive = if (target.isExhaustedByBudget) state.activeOnlineModelId else id
            persistOnlineModels(updated)
            prefs.edit().putString("active_online_model_id", nextActive).apply()
            state.copy(onlineModels = updated, activeOnlineModelId = nextActive)
        }
    }

    fun toggleOnlineModelEnabled(id: String) {
        _uiState.update { state ->
            val updated = state.onlineModels.map { m ->
                if (m.id == id) {
                    val nextEnabled = !m.enabled
                    m.copy(
                        enabled = nextEnabled,
                        status = if (!nextEnabled) "PAUSED" else if (m.isExhaustedByBudget) "EXHAUSTED" else "READY"
                    )
                } else m
            }
            var nextActive = state.activeOnlineModelId
            val nextLog = state.failoverLog.toMutableList()
            if (nextActive == id && updated.firstOrNull { it.id == id }?.enabled == false && state.autoFailoverEnabled) {
                val next = updated.sortedBy { it.priority }.firstOrNull { it.isUsable }
                nextActive = next?.id
                nextLog.add(
                    0,
                    "[${nowStamp()}] Model paused → ${next?.let { "switched to ${it.displayName}" } ?: "local GGUF fallback"}"
                )
            }
            persistOnlineModels(updated)
            prefs.edit().putString("active_online_model_id", nextActive).apply()
            state.copy(onlineModels = updated, activeOnlineModelId = nextActive, failoverLog = nextLog.take(15))
        }
    }

    fun moveOnlineModelPriority(id: String, delta: Int) {
        _uiState.update { state ->
            val sorted = state.onlineModels.sortedBy { it.priority }.toMutableList()
            val idx = sorted.indexOfFirst { it.id == id }
            if (idx < 0) return@update state
            val targetIdx = (idx + delta).coerceIn(0, sorted.lastIndex)
            if (targetIdx == idx) return@update state
            val item = sorted.removeAt(idx)
            sorted.add(targetIdx, item)
            val reindexed = sorted.mapIndexed { i, m -> m.copy(priority = i) }
            persistOnlineModels(reindexed)
            state.copy(onlineModels = reindexed)
        }
    }

    fun triggerOnlineFailover(id: String, reason: String = "429 Rate limit / out of tokens") {
        _uiState.update { state ->
            val failed = state.onlineModels.firstOrNull { it.id == id } ?: return@update state
            val marked = state.onlineModels.map { m ->
                when {
                    m.id == id -> m.copy(status = "EXHAUSTED", lastError = reason)
                    m.status == "ACTIVE" -> m.copy(status = "READY")
                    else -> m
                }
            }
            val nextReady = if (state.autoFailoverEnabled) {
                marked.sortedBy { it.priority }.firstOrNull { it.id != id && it.isUsable }
            } else null
            val finalModels = marked.map { m ->
                if (m.id == nextReady?.id) m.copy(status = "ACTIVE") else m
            }
            val msg = if (nextReady != null) {
                "[${nowStamp()}] ${failed.displayName} stopped ($reason) → carried on with ${nextReady.displayName} (${nextReady.provider})"
            } else {
                "[${nowStamp()}] ${failed.displayName} stopped ($reason) → no backup online model ready, fell back to local GGUF"
            }
            persistOnlineModels(finalModels)
            prefs.edit().putString("active_online_model_id", nextReady?.id).apply()
            state.copy(
                onlineModels = finalModels,
                activeOnlineModelId = nextReady?.id,
                failoverLog = (listOf(msg) + state.failoverLog).take(15)
            )
        }
    }

    fun resetOnlineModelTokens(id: String) {
        _uiState.update { state ->
            val updated = state.onlineModels.map { m ->
                if (m.id == id) m.copy(promptTokens = 0L, completionTokens = 0L, status = if (m.enabled) "READY" else "PAUSED", lastError = "") else m
            }
            persistOnlineModels(updated)
            state.copy(onlineModels = updated)
        }
    }

    fun resetAllOnlineTokens() {
        _uiState.update { state ->
            val updated = state.onlineModels.map { m ->
                m.copy(
                    promptTokens = 0L,
                    completionTokens = 0L,
                    status = if (m.enabled) "READY" else "PAUSED",
                    lastError = ""
                )
            }
            persistOnlineModels(updated)
            state.copy(
                onlineModels = updated,
                failoverLog = (listOf("[${nowStamp()}] Reset all online token counters & restored models") + state.failoverLog).take(15)
            )
        }
    }

    fun deleteOnlineModel(id: String) {
        _uiState.update { state ->
            val updated = state.onlineModels.filterNot { it.id == id }.sortedBy { it.priority }.mapIndexed { i, m -> m.copy(priority = i) }
            val nextActive = if (state.activeOnlineModelId == id) updated.firstOrNull { it.isUsable }?.id else state.activeOnlineModelId
            persistOnlineModels(updated)
            prefs.edit().putString("active_online_model_id", nextActive).apply()
            state.copy(onlineModels = updated, activeOnlineModelId = nextActive)
        }
    }

    // ---- REA & Craft Anything dedicated actions ----

    fun runReaElf(path: String) {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(reaOutput = KizunaNativeBridge.inspectElfJson(path.trim())) }
        }
    }

    fun runReaHex(path: String) {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(reaOutput = KizunaNativeBridge.hexDump(path.trim(), 0L, 256)) }
        }
    }

    fun runReaMcpCheck(command: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val out = KizunaNativeBridge.containerExec("debian-arm64", command.trim().ifBlank { "ls -la /opt/rea" })
            _uiState.update {
                it.copy(
                    reaOutput = "MCP Bridge Status (${if (KizunaNativeBridge.isNativeLoaded) "NATIVE" else "PREVIEW"}):\n$out"
                )
            }
        }
    }

    fun compareCraftImages(refUri: android.net.Uri, candUri: android.net.Uri, refName: String, candName: String) {
        _uiState.update { it.copy(craftQaBusy = true, craftQaResult = null) }
        viewModelScope.launch(Dispatchers.IO) {
            val result = runCatching {
                val cr = getApplication<Application>().contentResolver
                val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = 2 }
                val rawA = cr.openInputStream(refUri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, opts) }
                val rawB = cr.openInputStream(candUri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, opts) }
                if (rawA == null || rawB == null) error("Could not decode selected images.")
                val w = minOf(rawA.width, rawB.width, 256).coerceAtLeast(16)
                val h = minOf(rawA.height, rawB.height, 256).coerceAtLeast(16)
                val bmpA = android.graphics.Bitmap.createScaledBitmap(rawA, w, h, true)
                val bmpB = android.graphics.Bitmap.createScaledBitmap(rawB, w, h, true)
                val pxA = IntArray(w * h)
                val pxB = IntArray(w * h)
                bmpA.getPixels(pxA, 0, w, 0, 0, w, h)
                bmpB.getPixels(pxB, 0, w, 0, 0, w, h)

                val lumaA = DoubleArray(w * h)
                val lumaB = DoubleArray(w * h)
                var mseSum = 0.0
                for (i in 0 until w * h) {
                    val a = pxA[i]
                    val b = pxB[i]
                    val ya = 0.299 * ((a shr 16) and 0xFF) + 0.587 * ((a shr 8) and 0xFF) + 0.114 * (a and 0xFF)
                    val yb = 0.299 * ((b shr 16) and 0xFF) + 0.587 * ((b shr 8) and 0xFF) + 0.114 * (b and 0xFF)
                    lumaA[i] = ya
                    lumaB[i] = yb
                    val d = ya - yb
                    mseSum += d * d
                }
                val mse = mseSum / (w * h).toDouble()
                val psnr = if (mse <= 1e-9) 99.0 else 10.0 * kotlin.math.log10((255.0 * 255.0) / mse)

                // Windowed 8x8 luma SSIM matching rust_core/src/lib.rs (L=255, K1=0.01, K2=0.03)
                val c1 = (0.01 * 255.0).let { it * it }
                val c2 = (0.03 * 255.0).let { it * it }
                var ssimSum = 0.0
                var windows = 0
                var y = 0
                while (y + 8 <= h) {
                    var x = 0
                    while (x + 8 <= w) {
                        var sumA = 0.0
                        var sumB = 0.0
                        for (dy in 0 until 8) {
                            val row = (y + dy) * w + x
                            for (dx in 0 until 8) {
                                sumA += lumaA[row + dx]
                                sumB += lumaB[row + dx]
                            }
                        }
                        val muA = sumA / 64.0
                        val muB = sumB / 64.0
                        var varA = 0.0
                        var varB = 0.0
                        var cov = 0.0
                        for (dy in 0 until 8) {
                            val row = (y + dy) * w + x
                            for (dx in 0 until 8) {
                                val da = lumaA[row + dx] - muA
                                val db = lumaB[row + dx] - muB
                                varA += da * da
                                varB += db * db
                                cov += da * db
                            }
                        }
                        varA /= 64.0
                        varB /= 64.0
                        cov /= 64.0
                        val num = (2.0 * muA * muB + c1) * (2.0 * cov + c2)
                        val den = (muA * muA + muB * muB + c1) * (varA + varB + c2)
                        if (den > 0.0) {
                            ssimSum += num / den
                            windows++
                        }
                        x += 8
                    }
                    y += 8
                }
                val ssim = if (windows > 0) (ssimSum / windows).coerceIn(-1.0, 1.0) else 0.0
                if (bmpA !== rawA) bmpA.recycle()
                if (bmpB !== rawB) bmpB.recycle()
                rawA.recycle()
                rawB.recycle()

                val verdict = when {
                    ssim >= 0.96 -> "EXACT MATCH"
                    ssim >= 0.85 -> "PASS — minor drift"
                    ssim >= 0.65 -> "REVIEW — visible delta"
                    else -> "MISMATCH"
                }
                CraftQaResult(ssim, mse, psnr, w, h, refName, candName, verdict)
            }.getOrNull()

            _uiState.update {
                it.copy(
                    craftQaBusy = false,
                    craftQaResult = result,
                    reaOutput = if (result != null) {
                        "Craft Anything Visual QA (${result.width}x${result.height}):\nSSIM = ${String.format(java.util.Locale.US, "%.4f", result.ssim)} | MSE = ${String.format(java.util.Locale.US, "%.2f", result.mse)} | PSNR = ${String.format(java.util.Locale.US, "%.2f dB", result.psnrDb)}\nVerdict: ${result.verdict}"
                    } else {
                        "Craft Anything QA error: unable to decode selected images."
                    }
                )
            }
        }
    }

    fun allPlugins(): List<AgentPlugin> = microkernel.allPlugins()

    fun togglePlugin(id: String) {
        microkernel.get(id)?.let { microkernel.setEnabled(id, !it.enabled) }
        _uiState.update { it.copy(extensionsJson = KizunaNativeBridge.listExtensionsJson()) }
    }

    fun startSleepRitual(onReadyToClose: () -> Unit = {}) {
        if (_uiState.value.sleepRunning) return
        _uiState.update { it.copy(route = KizunaRoute.SLEEP, sleepRunning = true, sleepPercent = 0) }
        viewModelScope.launch(Dispatchers.IO) {
            val filesDir = getApplication<Application>().filesDir.absolutePath
            KizunaNativeBridge.runSleepRitual(filesDir, "$filesDir/workspace", object : NativeProgressListener {
                override fun onProgress(percent: Int, stage: String, detail: String) {
                    _uiState.update {
                        it.copy(sleepPercent = percent, sleepStage = stage, sleepDetail = detail)
                    }
                }
            })
            _uiState.update { it.copy(sleepRunning = false) }
            onReadyToClose()
        }
    }

    override fun onCleared() {
        earsPlugin.stopCapture()
        mouthPlugin.shutdown()
        super.onCleared()
    }
}
