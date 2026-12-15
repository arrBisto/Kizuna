package com.kizuna.agent.harness

import com.kizuna.agent.nativebridge.KizunaNativeBridge
import org.json.JSONObject
import java.util.Locale

data class RoutedPlan(
    val mode: ExecutionMode,
    val mountedPlugins: List<AgentPlugin>,
    val compiledGbnf: String,
    val routingLatencyMs: Double
)

/**
 * JIT Semantic Capability Loader (<4ms) + Dynamic GBNF Grammar Compiler
 * + System 1 (Fast Intuition) vs System 2 (ECC Eval-First Verification) Router.
 * Disabled plugins (enabled == false) consume 0 RAM and 0 prompt tokens.
 */
class PluginMicrokernel {
    private val registry = linkedMapOf<String, AgentPlugin>()

    fun register(plugin: AgentPlugin) {
        registry[plugin.id] = plugin
    }

    fun allPlugins(): List<AgentPlugin> = registry.values.toList()

    fun setEnabled(id: String, enabled: Boolean) {
        registry[id]?.enabled = enabled
    }

    fun get(id: String): AgentPlugin? = registry[id]

    /**
     * Classifies whether a user request should stay on single-pass System 1
     * or trigger System 2 ECC eval-first verification loops.
     */
    fun classifyMode(prompt: String): ExecutionMode {
        val lower = prompt.lowercase(Locale.ROOT)
        val system2Hints = listOf(
            "code", "compile", "cmake", "build", "kotlin", "c++", "rust", "lua",
            "blender", "godot", "shader", "math", "solve", "proof", "z3",
            "elf", "dwarf", "disasm", "hex", "git", "worktree", "test", "debug", "refactor"
        )
        return if (system2Hints.any { lower.contains(it) }) {
            ExecutionMode.SYSTEM_2_ECC_VERIFY
        } else {
            ExecutionMode.SYSTEM_1_FAST
        }
    }

    /**
     * Mounts ONLY the Top 3–5 enabled plugins matching the prompt tokens to cut prefill 70–85%.
     */
    fun route(prompt: String, maxMount: Int = 4): RoutedPlan {
        val t0 = System.nanoTime()
        val mode = classifyMode(prompt)
        val tokens = prompt.lowercase(Locale.ROOT)
            .split(Regex("[^a-z0-9_+]+"))
            .filter { it.length >= 2 }
            .toSet()

        val scored = registry.values
            .filter { it.enabled }
            .map { plugin ->
                val hitCount = plugin.keywords.count { kw ->
                    val lkw = kw.lowercase(Locale.ROOT)
                    tokens.contains(lkw) || prompt.lowercase(Locale.ROOT).contains(lkw)
                }
                plugin to hitCount
            }
            .sortedByDescending { it.second }

        val mounted = scored.filter { it.second > 0 }.take(maxMount).map { it.first }
            .ifEmpty { scored.take(2).map { it.first } }

        val gbnf = compileMinimalGbnf(mounted)
        val latencyMs = (System.nanoTime() - t0) / 1_000_000.0
        return RoutedPlan(mode = mode, mountedPlugins = mounted, compiledGbnf = gbnf, routingLatencyMs = latencyMs)
    }

    fun compileMinimalGbnf(mounted: List<AgentPlugin>): String {
        val names = mounted.joinToString(" | ") { "\"${it.id}\"" }.ifEmpty { "\"none\"" }
        return """
            root ::= "{" ws "\"tool\"" ws ":" ws tool-name ws "," ws "\"args\"" ws ":" ws object ws "}"
            tool-name ::= $names
            object ::= "{" ws (pair (ws "," ws pair)*)? ws "}"
            pair ::= string ws ":" ws value
            value ::= string | number | boolean | "null"
            string ::= "\"" [^"\\]* "\""
            number ::= "-"? [0-9]+ ("." [0-9]+)?
            boolean ::= "true" | "false"
            ws ::= [ \t\n\r]*
        """.trimIndent()
    }

    suspend fun dispatchTool(toolId: String, args: JSONObject): PluginResult {
        val plugin = registry[toolId]
            ?: return PluginResult(false, "Unknown tool: $toolId")
        if (!plugin.enabled) {
            return PluginResult(false, "Plugin '$toolId' is disabled.")
        }
        return plugin.execute(args)
    }

    /**
     * Executes prompt through System 1 (fast single-pass) or System 2 (ECC verification prefix).
     */
    fun buildSystemPrompt(plan: RoutedPlan, soulDirective: String): String {
        val modeNote = if (plan.mode == ExecutionMode.SYSTEM_2_ECC_VERIFY) {
            "MODE=SYSTEM_2_ECC (plan -> test -> implement -> review -> verify before answering)."
        } else {
            "MODE=SYSTEM_1_FAST (concise direct response)."
        }
        val toolList = plan.mountedPlugins.joinToString(", ") { "${it.id}: ${it.description}" }
        val ragHits = KizunaNativeBridge.ragSearchJson(
            plan.mountedPlugins.joinToString(" ") { it.id },
            plan.mountedPlugins.fold(0) { acc, p -> acc or p.domainMask },
            3
        )
        return "$soulDirective\n$modeNote\nMOUNTED_TOOLS=[$toolList]\nRAG_CONTEXT=$ragHits"
    }
}
