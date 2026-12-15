// ==============================================================================
// KIZUNA v3.2 — mcp_bridge.cpp
// JSON-RPC 2.0 stdio Bridge for Headless Developer CLIs
// ==============================================================================

#include "mcp_bridge.h"
#include "swarm_scheduler.h"

#include <csignal>
#include <cstring>
#include <mutex>
#include <sstream>
#include <sys/wait.h>
#include <unistd.h>

namespace kizuna::mcp {

namespace {

std::mutex g_mcp_mutex;

} // namespace

McpBridge& McpBridge::instance() noexcept {
    static McpBridge inst;
    return inst;
}

McpBridge::~McpBridge() {
    stop_all();
}

bool McpBridge::start_server(const std::string& server_id,
                             const std::string& executable,
                             const std::vector<std::string>& args) {
    stop_server(server_id);
    int in_pipe[2]{-1, -1};
    int out_pipe[2]{-1, -1};
    if (::pipe(in_pipe) != 0 || ::pipe(out_pipe) != 0) {
        if (in_pipe[0] >= 0) ::close(in_pipe[0]);
        if (in_pipe[1] >= 0) ::close(in_pipe[1]);
        if (out_pipe[0] >= 0) ::close(out_pipe[0]);
        if (out_pipe[1] >= 0) ::close(out_pipe[1]);
        return false;
    }

    const pid_t pid = ::fork();
    if (pid < 0) {
        ::close(in_pipe[0]); ::close(in_pipe[1]);
        ::close(out_pipe[0]); ::close(out_pipe[1]);
        return false;
    }

    if (pid == 0) {
        ::dup2(in_pipe[0], STDIN_FILENO);
        ::dup2(out_pipe[1], STDOUT_FILENO);
        ::close(in_pipe[0]); ::close(in_pipe[1]);
        ::close(out_pipe[0]); ::close(out_pipe[1]);

        std::vector<std::string> full;
        full.push_back(executable);
        for (const auto& a : args) full.push_back(a);
        std::vector<char*> argv;
        for (auto& s : full) argv.push_back(s.data());
        argv.push_back(nullptr);
        ::execv(executable.c_str(), argv.data());
        _exit(127);
    }

    ::close(in_pipe[0]);
    ::close(out_pipe[1]);

    std::lock_guard<std::mutex> lock(g_mcp_mutex);
    sessions_.push_back(ProcessSession{server_id, pid, in_pipe[1], out_pipe[0], 1});
    return true;
}

void McpBridge::stop_server(const std::string& server_id) noexcept {
    std::lock_guard<std::mutex> lock(g_mcp_mutex);
    for (auto it = sessions_.begin(); it != sessions_.end(); ++it) {
        if (it->id == server_id) {
            if (it->stdin_fd >= 0) ::close(it->stdin_fd);
            if (it->stdout_fd >= 0) ::close(it->stdout_fd);
            if (it->pid > 0) {
                ::kill(it->pid, SIGTERM);
                ::waitpid(it->pid, nullptr, WNOHANG);
            }
            sessions_.erase(it);
            return;
        }
    }
}

void McpBridge::stop_all() noexcept {
    std::lock_guard<std::mutex> lock(g_mcp_mutex);
    for (auto& s : sessions_) {
        if (s.stdin_fd >= 0) ::close(s.stdin_fd);
        if (s.stdout_fd >= 0) ::close(s.stdout_fd);
        if (s.pid > 0) {
            ::kill(s.pid, SIGTERM);
            ::waitpid(s.pid, nullptr, WNOHANG);
        }
    }
    sessions_.clear();
}

McpResponse McpBridge::call_tool(const std::string& server_id,
                                 const std::string& tool_name,
                                 const std::string& arguments_json) {
    McpResponse resp{};
    std::lock_guard<std::mutex> lock(g_mcp_mutex);
    ProcessSession* sess = nullptr;
    for (auto& s : sessions_) {
        if (s.id == server_id) { sess = &s; break; }
    }
    if (!sess) {
        resp.error = "MCP server not running: " + server_id;
        return resp;
    }

    const int rpc_id = sess->next_rpc_id++;
    std::ostringstream req;
    req << "{\"jsonrpc\":\"2.0\",\"id\":" << rpc_id
        << ",\"method\":\"tools/call\",\"params\":{\"name\":\"" << tool_name
        << "\",\"arguments\":" << (arguments_json.empty() ? "{}" : arguments_json)
        << "}}\n";
    const std::string line = req.str();
    if (::write(sess->stdin_fd, line.data(), line.size()) != static_cast<ssize_t>(line.size())) {
        resp.error = "Failed writing JSON-RPC request";
        return resp;
    }

    std::string reply;
    char ch = '\0';
    while (reply.size() < (512u * 1024u)) {
        const ssize_t r = ::read(sess->stdout_fd, &ch, 1);
        if (r <= 0) break;
        if (ch == '\n') break;
        reply.push_back(ch);
    }

    resp.id = rpc_id;
    resp.ok = !reply.empty();
    resp.result_json = reply;
    if (!resp.ok) resp.error = "Empty JSON-RPC response";
    return resp;
}

void McpBridge::publish_evidence_block(const std::string& key,
                                       const std::string& seen,
                                       const std::string& inferred,
                                       const std::string& unknown) {
    std::ostringstream oss;
    oss << "SEEN: " << seen << "\nINFERRED: " << inferred << "\nUNKNOWN: " << unknown;
    kizuna::swarm::SwarmScheduler::instance().write_blackboard_slot(
        "BUILD_EVIDENCE", key, oss.str());
}

} // namespace kizuna::mcp
