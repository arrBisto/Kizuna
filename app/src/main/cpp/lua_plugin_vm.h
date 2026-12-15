#pragma once

// ==============================================================================
// KIZUNA v3.2 — lua_plugin_vm.h
// Sandboxed Lua 5.4 Host Bindings (kizuna.* SDK)
// ZERO-SECRET BOUNDARY: Lua scripts can invoke brokered_http(alias, ...)
// without ever seeing raw decrypted vault secrets.
// ==============================================================================

#include <string>

namespace kizuna::lua {

struct LuaExecResult {
    bool        ok = false;
    std::string output;
    std::string error;
};

class LuaPluginVm {
public:
    static LuaPluginVm& instance() noexcept;

    bool init() noexcept;
    void shutdown() noexcept;

    // Runs a sandboxed Lua 5.4 snippet (no os.execute, no io.popen, no loadlib)
    // Enforces an instruction-count budget to prevent infinite loops.
    LuaExecResult eval_script(const std::string& script_code, int max_instructions = 250000);

private:
    LuaPluginVm() = default;
    ~LuaPluginVm();

    void* lua_state_ = nullptr;
};

} // namespace kizuna::lua
