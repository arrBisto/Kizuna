#pragma once

// ==============================================================================
// KIZUNA v3.2 — mcp_bridge.h
// JSON-RPC 2.0 stdio Bridge for Headless Developer CLIs (REA, Blender, Godot MCP)
// Posts structured Seen / Inferred / Unknown evidence blocks to Swarm Blackboard.
// ==============================================================================

#include <cstdint>
#include <string>
#include <vector>

namespace kizuna::mcp {

struct McpResponse {
    bool        ok = false;
    int         id = 0;
    std::string result_json;
    std::string error;
};

class McpBridge {
public:
    static McpBridge& instance() noexcept;

    bool start_server(const std::string& server_id,
                      const std::string& executable,
                      const std::vector<std::string>& args);
    void stop_server(const std::string& server_id) noexcept;
    void stop_all() noexcept;

    McpResponse call_tool(const std::string& server_id,
                          const std::string& tool_name,
                          const std::string& arguments_json);

    // Parses MCP response and writes Seen / Inferred / Unknown evidence to Scratchpad
    void publish_evidence_block(const std::string& key,
                                const std::string& seen,
                                const std::string& inferred,
                                const std::string& unknown);

private:
    McpBridge() = default;
    ~McpBridge();

    struct ProcessSession {
        std::string id;
        int         pid = -1;
        int         stdin_fd = -1;
        int         stdout_fd = -1;
        int         next_rpc_id = 1;
    };

    std::vector<ProcessSession> sessions_;
};

} // namespace kizuna::mcp
