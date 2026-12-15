package com.kizuna.agent.harness

import org.json.JSONObject

enum class PluginOrigin {
    KOTLIN_CORE,
    LUA_SANDBOX,
    MCP_STDIO,
    NATIVE_EXTENSION
}

enum class ExecutionMode {
    SYSTEM_1_FAST,       // Single-pass casual chat / voice (temp = 0.85, <200ms)
    SYSTEM_2_ECC_VERIFY  // Plan -> Test -> Implement -> Review -> Verify (code/math/build)
}

data class PluginResult(
    val ok: Boolean,
    val output: String,
    val evidenceSlotType: String? = null,
    val evidenceKey: String? = null
)

/**
 * Unified plugin interface across Kotlin core plugins, sandboxed Lua 5.4 scripts,
 * JSON-RPC 2.0 MCP stdio servers, and bundled nativeLibraryDir extensions.
 */
interface AgentPlugin {
    val id: String
    val displayName: String
    val description: String
    val origin: PluginOrigin
    val keywords: List<String>
    val domainMask: Int
    var enabled: Boolean

    fun jsonParameterSchema(): JSONObject
    suspend fun execute(args: JSONObject): PluginResult
}
