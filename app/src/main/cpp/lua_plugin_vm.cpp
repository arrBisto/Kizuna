// ==============================================================================
// KIZUNA v3.2 — lua_plugin_vm.cpp
// Sandboxed Lua 5.4 Host Bindings (kizuna.* SDK via brokered proxy)
// ==============================================================================

#include "lua_plugin_vm.h"
#include "hippocampus_rag.h"
#include "math_physics_engine.h"
#include "swarm_scheduler.h"
#include "vault_sodium.h"

#include <mutex>
#include <sstream>

#if defined(KIZUNA_HAS_LUA54) && KIZUNA_HAS_LUA54
extern "C" {
    #include <lua.h>
    #include <lauxlib.h>
    #include <lualib.h>
}
#endif

namespace kizuna::lua {

namespace {

std::mutex g_lua_mutex;
std::string g_captured_output;

#if defined(KIZUNA_HAS_LUA54) && KIZUNA_HAS_LUA54
void instruction_budget_hook(lua_State* L, lua_Debug* /*ar*/) {
    luaL_error(L, "Lua execution budget exceeded");
}

int l_kizuna_log(lua_State* L) {
    const char* msg = luaL_checkstring(L, 1);
    g_captured_output += msg;
    g_captured_output.push_back('\n');
    return 0;
}

int l_kizuna_math_eval(lua_State* L) {
    const char* expr = luaL_checkstring(L, 1);
    const auto r = kizuna::math::MathPhysicsEngine::instance().eval_expression(expr);
    if (!r.ok) {
        lua_pushnil(L);
        lua_pushstring(L, r.error.c_str());
        return 2;
    }
    lua_pushnumber(L, r.value);
    return 1;
}

int l_kizuna_scratchpad_write(lua_State* L) {
    const char* slot_type = luaL_checkstring(L, 1);
    const char* key = luaL_checkstring(L, 2);
    const char* val = luaL_checkstring(L, 3);
    const bool ok = kizuna::swarm::SwarmScheduler::instance().write_blackboard_slot(slot_type, key, val);
    lua_pushboolean(L, ok ? 1 : 0);
    return 1;
}

int l_kizuna_rag_query(lua_State* L) {
    const char* query = luaL_checkstring(L, 1);
    const uint32_t domain = static_cast<uint32_t>(luaL_optinteger(L, 2, kizuna::memory::DOMAIN_ALL));
    const int top_k = static_cast<int>(luaL_optinteger(L, 3, 3));
    const auto hits = kizuna::memory::HippocampusRag::instance().search_hybrid(query, domain, top_k);
    std::ostringstream oss;
    for (const auto& h : hits) {
        oss << "[" << h.title << "] " << h.content.substr(0, 160) << "\n";
    }
    lua_pushstring(L, oss.str().c_str());
    return 1;
}

// Brokered HTTPS request: alias resolves inside vault_sodium.cpp (zero raw secret exposure to Lua)
int l_kizuna_brokered_http(lua_State* L) {
    const char* alias = luaL_checkstring(L, 1);
    const char* url = luaL_checkstring(L, 2);
    const char* method = luaL_optstring(L, 3, "POST");
    const char* body = luaL_optstring(L, 4, "");
    const auto resp = kizuna::vault::VaultSodium::instance().brokered_http_request(
        alias, url, method, "application/json", body);
    lua_pushinteger(L, resp.status_code);
    lua_pushstring(L, resp.ok ? resp.body.c_str() : resp.error.c_str());
    return 2;
}
#endif

} // namespace

LuaPluginVm& LuaPluginVm::instance() noexcept {
    static LuaPluginVm inst;
    return inst;
}

LuaPluginVm::~LuaPluginVm() {
    shutdown();
}

bool LuaPluginVm::init() noexcept {
    std::lock_guard<std::mutex> lock(g_lua_mutex);
#if defined(KIZUNA_HAS_LUA54) && KIZUNA_HAS_LUA54
    if (lua_state_) return true;
    lua_State* L = luaL_newstate();
    if (!L) return false;

    // Open strictly safe standard libraries (omit io, os, debug, package to keep sandbox sealed)
    luaL_requiref(L, "_G", luaopen_base, 1); lua_pop(L, 1);
    luaL_requiref(L, "string", luaopen_string, 1); lua_pop(L, 1);
    luaL_requiref(L, "table", luaopen_table, 1); lua_pop(L, 1);
    luaL_requiref(L, "math", luaopen_math, 1); lua_pop(L, 1);
    luaL_requiref(L, "utf8", luaopen_utf8, 1); lua_pop(L, 1);

    // Strip dynamic file/chunk loaders
    lua_pushnil(L); lua_setglobal(L, "dofile");
    lua_pushnil(L); lua_setglobal(L, "loadfile");

    // Register kizuna.* SDK table
    lua_newtable(L);
    lua_pushcfunction(L, l_kizuna_log);              lua_setfield(L, -2, "log");
    lua_pushcfunction(L, l_kizuna_math_eval);        lua_setfield(L, -2, "math_eval");
    lua_pushcfunction(L, l_kizuna_scratchpad_write); lua_setfield(L, -2, "scratchpad_write");
    lua_pushcfunction(L, l_kizuna_rag_query);        lua_setfield(L, -2, "rag_query");
    lua_pushcfunction(L, l_kizuna_brokered_http);    lua_setfield(L, -2, "brokered_http");
    lua_setglobal(L, "kizuna");

    lua_state_ = L;
    return true;
#else
    return false;
#endif
}

void LuaPluginVm::shutdown() noexcept {
    std::lock_guard<std::mutex> lock(g_lua_mutex);
#if defined(KIZUNA_HAS_LUA54) && KIZUNA_HAS_LUA54
    if (lua_state_) {
        lua_close(static_cast<lua_State*>(lua_state_));
        lua_state_ = nullptr;
    }
#endif
}

LuaExecResult LuaPluginVm::eval_script(const std::string& script_code, int max_instructions) {
    LuaExecResult res{};
    std::lock_guard<std::mutex> lock(g_lua_mutex);
    g_captured_output.clear();

#if defined(KIZUNA_HAS_LUA54) && KIZUNA_HAS_LUA54
    if (!lua_state_) {
        res.error = "Lua VM not initialized";
        return res;
    }
    lua_State* L = static_cast<lua_State*>(lua_state_);
    lua_sethook(L, &instruction_budget_hook, LUA_MASKCOUNT, max_instructions > 0 ? max_instructions : 250000);
    if (luaL_dostring(L, script_code.c_str()) != LUA_OK) {
        res.ok = false;
        const char* err = lua_tostring(L, -1);
        res.error = err ? err : "Lua error";
        lua_pop(L, 1);
    } else {
        res.ok = true;
        res.output = g_captured_output;
    }
    lua_sethook(L, nullptr, 0, 0);
#else
    (void)script_code; (void)max_instructions;
    res.error = "Lua 5.4 VM not linked in this build";
#endif
    return res;
}

} // namespace kizuna::lua
