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
    TERMINAL("Terminal"),
    SKILLS("Skills"),
    LUA_PLUGINS("Plugins"),
    RAG_MEMORY("Memory"),
    VAULT_GITHUB("Vault"),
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
    val personality: String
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
    val telemetry: TelemetrySnapshot = TelemetrySnapshot(),
    val chatMessages: List<ChatMessage> = emptyList(),
    val chatGenerating: Boolean = false,
    val duplexMicLocked: Boolean = false,
    val avatarSpeaking: Boolean = false,
    val avatarMouthOpen: Float = 0f,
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
    val bots: List<BotConfig> = defaultBots(),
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

private fun defaultSkills(): Map<String, Boolean> = linkedMapOf(
    "ECC Eval-First Loop" to true,
    "ECC Code & Security Review" to true,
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
            route = KizunaRoute.SPLASH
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

    private var lipSyncJob: kotlinx.coroutines.Job? = null
    private var demoSpeakingUntilMs: Long = 0L

    private fun startLipSyncObserver() {
        viewModelScope.launch(Dispatchers.Default) {
            var phase = 0.0
            while (isActive) {
                val ttsActive = mouthPlugin.isSpeaking.value
                val demoActive = System.currentTimeMillis() < demoSpeakingUntilMs
                val micActive = _uiState.value.duplexMicLocked
                if (ttsActive || demoActive) {
                    phase += 0.55
                    // Natural multi-harmonic speech syllable cadence
                    val raw = kotlin.math.abs(kotlin.math.sin(phase)) * 0.65 +
                        kotlin.math.abs(kotlin.math.sin(phase * 2.3 + 0.7)) * 0.35
                    val gated = if (kotlin.math.sin(phase * 0.42) < -0.58) raw * 0.12 else raw
                    _uiState.update {
                        it.copy(
                            avatarSpeaking = true,
                            avatarMouthOpen = gated.toFloat().coerceIn(0f, 1f)
                        )
                    }
                    delay(33L)
                } else if (micActive) {
                    val rms = runCatching { earsPlugin.readAndAnalyzeOnce()[0] }.getOrDefault(0f)
                    val open = (rms * 4.2f).coerceIn(0f, 1f)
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
        _uiState.update { it.copy(accentPreset = preset) }
    }

    fun setGpuLayers(layers: Int) {
        _uiState.update { it.copy(gpuLayers = layers.coerceIn(0, 12)) }
    }

    fun setUnfilteredSlider(value: Float) {
        _uiState.update { it.copy(unfilteredSlider = value.coerceIn(0f, 1f)) }
    }

    fun setSoulAxis(name: String, value: Float) {
        _uiState.update { state ->
            val updated = state.soulValues.toMutableMap().apply { put(name, value.coerceIn(0f, 1f)) }
            state.copy(soulValues = updated)
        }
    }

    fun toggleDuplexMicLock() {
        val next = !_uiState.value.duplexMicLocked
        _uiState.update { it.copy(duplexMicLocked = next) }
        if (next) earsPlugin.startCapture() else earsPlugin.stopCapture()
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
            val sysPrompt = microkernel.buildSystemPrompt(
                plan,
                "You are KIZUNA. Archetype=${_uiState.value.telemetry.archetype}."
            )
            val reply = KizunaNativeBridge.generateSync(
                sysPrompt,
                trimmed,
                if (plan.mode == ExecutionMode.SYSTEM_2_ECC_VERIFY) 768 else 320,
                false
            )
            val aiMsg = ChatMessage(nextMsgId++, "assistant", reply, badge)
            _uiState.update {
                it.copy(
                    chatMessages = it.chatMessages + aiMsg,
                    chatGenerating = false,
                    scratchpadJson = KizunaNativeBridge.blackboardJson()
                )
            }
            // Drive smooth lip-sync cadence briefly for every assistant reply, plus full TTS when duplex mic is locked
            val replyMs = (reply.length * 42L).coerceIn(1600L, 4800L)
            demoSpeakingUntilMs = System.currentTimeMillis() + replyMs
            if (_uiState.value.duplexMicLocked) {
                mouthPlugin.speak(reply)
            }
        }
    }

    fun toggleBot(id: String) {
        _uiState.update { state ->
            state.copy(bots = state.bots.map { if (it.id == id) it.copy(enabled = !it.enabled) else it })
        }
    }

    fun addBot(name: String, role: String, modelOrAlias: String, isOnline: Boolean) {
        if (name.isBlank()) return
        val newBot = BotConfig(
            id = "bot_${System.currentTimeMillis()}",
            name = name.trim(),
            role = role.ifBlank { "Custom Worker" },
            enabled = true,
            isOnline = isOnline,
            modelOrAlias = modelOrAlias.ifBlank { if (isOnline) "vault://openai_key" else "Gemma-4-E4B-Q4_K_M.gguf" },
            personality = "Cold Operator"
        )
        _uiState.update { it.copy(bots = it.bots + newBot) }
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
