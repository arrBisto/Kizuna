// ==============================================================================
// KIZUNA v3.2 — swarm_scheduler.cpp
// Offline Main Orchestrator Mutex, 1->2->3->4 Queue & BLAKE3 Blackboard
// ==============================================================================

#include "swarm_scheduler.h"
#include "brain_engine.h"
#include "checkpoint_manager.h"
#include "core_pinning.h"
#include "soul_matrix.h"

#include <algorithm>
#include <chrono>
#include <cstring>
#include <ctime>
#include <mutex>
#include <sstream>

namespace kizuna::swarm {

namespace {

std::mutex g_swarm_queue_mutex;
std::mutex g_blackboard_mutex;

std::string json_esc(const std::string& s) {
    std::string out;
    out.reserve(s.size() + 8);
    for (char c : s) {
        if (c == '"') out += "\\\"";
        else if (c == '\\') out += "\\\\";
        else if (c == '\n') out += "\\n";
        else if (c == '\r') out += "\\r";
        else out.push_back(c);
    }
    return out;
}

} // namespace

SwarmScheduler& SwarmScheduler::instance() noexcept {
    static SwarmScheduler inst;
    return inst;
}

bool SwarmScheduler::init(const std::string& files_dir) noexcept {
    files_dir_ = files_dir;
    return load_blackboard();
}

bool SwarmScheduler::write_blackboard_slot(const std::string& slot_type,
                                           const std::string& key,
                                           const std::string& value) {
    if (key.empty()) return false;
    const std::string hash = kizuna::safety::blake3_hex(value.data(), value.size()).substr(0, 16);
    const uint64_t now = static_cast<uint64_t>(std::time(nullptr));

    std::lock_guard<std::mutex> lock(g_blackboard_mutex);
    auto it = std::find_if(slots_.begin(), slots_.end(),
                           [&](const BlackboardSlot& s) { return s.key == key; });
    if (it != slots_.end()) {
        if (it->blake3_hash == hash) {
            return true; // Delta-only: skip identical BLAKE3 hash write
        }
        it->slot_type = slot_type;
        it->value = value;
        it->blake3_hash = hash;
        it->updated_at_sec = now;
    } else {
        slots_.push_back(BlackboardSlot{slot_type, key, value, hash, now});
    }
    return save_blackboard();
}

bool SwarmScheduler::read_blackboard_slot(const std::string& key, BlackboardSlot& out_slot) const {
    std::lock_guard<std::mutex> lock(g_blackboard_mutex);
    for (const auto& s : slots_) {
        if (s.key == key) {
            out_slot = s;
            return true;
        }
    }
    return false;
}

std::vector<BlackboardSlot> SwarmScheduler::list_blackboard_slots() const {
    std::lock_guard<std::mutex> lock(g_blackboard_mutex);
    return slots_;
}

std::string SwarmScheduler::blackboard_json() const {
    const auto list = list_blackboard_slots();
    std::ostringstream oss;
    oss << "[";
    for (size_t i = 0; i < list.size(); ++i) {
        if (i > 0) oss << ",";
        const auto& s = list[i];
        oss << "{\"type\":\"" << json_esc(s.slot_type)
            << "\",\"key\":\"" << json_esc(s.key)
            << "\",\"blake3\":\"" << s.blake3_hash
            << "\",\"value\":\"" << json_esc(s.value.substr(0, 512)) << "\"}";
    }
    oss << "]";
    return oss.str();
}

void SwarmScheduler::clear_blackboard() {
    std::lock_guard<std::mutex> lock(g_blackboard_mutex);
    slots_.clear();
    save_blackboard();
}

std::vector<SwarmStep> SwarmScheduler::execute_queue(
    std::vector<SwarmStep> steps,
    const std::function<void(const SwarmStep&)>& on_step_update) {
    // Hard mutex: offline swarm steps execute strictly sequentially (1 -> 2 -> 3 -> 4)
    std::lock_guard<std::mutex> q_lock(g_swarm_queue_mutex);

    auto& brain = kizuna::brain::BrainEngine::instance();
    const std::string prev_model = brain.active_model_path();
    brain.set_context_profile(kizuna::brain::ContextProfile::DeepCodeMath);

    for (auto& step : steps) {
        step.status = "running";
        kizuna::safety::CheckpointManager::instance().set_active_stage("swarm_step");
        if (on_step_update) on_step_update(step);

        std::string context_block = "[BLACKBOARD]\n";
        for (const auto& s : list_blackboard_slots()) {
            context_block += "- [" + s.slot_type + ":" + s.key + " #" + s.blake3_hash + "] " +
                             s.value.substr(0, 320) + "\n";
        }
        const std::string sys_prompt =
            "You are KIZUNA Swarm Worker (" + step.bot_id + "). " +
            kizuna::soul::SoulMatrix::instance().build_system_directive();
        const std::string full_prompt = context_block + "\nTASK:\n" + step.task_prompt;

        std::string output;
        if (step.is_online) {
            kizuna::hw::pin_current_thread(kizuna::hw::ClusterRole::EfficiencyWorker, "kz_swarm_net");
            output = brain.generate_online_brokered(
                step.model_path_or_alias,
                step.endpoint_url.empty() ? "https://api.openai.com/v1/chat/completions" : step.endpoint_url,
                "gpt-4o-mini",
                sys_prompt,
                full_prompt);
        } else {
            // Single-active offline swap with POSIX_FADV_DONTNEED eviction
            if (!step.model_path_or_alias.empty() &&
                step.model_path_or_alias != brain.active_model_path()) {
                kizuna::brain::BrainConfig cfg{};
                cfg.model_path = step.model_path_or_alias;
                cfg.kv_cache_dir = files_dir_ + "/kv_cache";
                cfg.fast_ctx = 2048;
                cfg.deep_ctx = 6144;
                brain.load_model(cfg);
            }
            output = brain.generate(sys_prompt, full_prompt, 512, false, nullptr, &event_bus_);
        }

        const std::string slot_key = step.output_slot_key.empty()
                                         ? ("step_" + std::to_string(step.step_index))
                                         : step.output_slot_key;
        write_blackboard_slot(step.output_slot_type, slot_key, output);

        step.result_preview = output.substr(0, 280);
        step.status = (output.rfind("[ERROR]", 0) == 0 || output.rfind("[ONLINE_ERROR]", 0) == 0)
                          ? "error"
                          : "done";
        if (on_step_update) on_step_update(step);
    }

    // Restore compact voice/avatar n_ctx after deep swarm completion
    brain.set_context_profile(kizuna::brain::ContextProfile::FastVoiceAvatar);
    if (!prev_model.empty() && prev_model != brain.active_model_path()) {
        kizuna::brain::BrainConfig cfg{};
        cfg.model_path = prev_model;
        cfg.kv_cache_dir = files_dir_ + "/kv_cache";
        brain.load_model(cfg);
    }
    return steps;
}

bool SwarmScheduler::emit_bus_event(uint16_t kind, const uint8_t* data, uint16_t len) noexcept {
    kizuna::rt::BusEventPacket pkt{};
    pkt.kind = static_cast<kizuna::rt::BusEventKind>(kind);
    pkt.timestamp_ns = static_cast<uint64_t>(
        std::chrono::duration_cast<std::chrono::nanoseconds>(
            std::chrono::steady_clock::now().time_since_epoch()).count());
    const uint16_t clamped = len > sizeof(pkt.payload) ? static_cast<uint16_t>(sizeof(pkt.payload)) : len;
    if (data && clamped > 0) std::memcpy(pkt.payload, data, clamped);
    pkt.length = clamped;
    return event_bus_.try_push(pkt);
}

bool SwarmScheduler::poll_bus_event(kizuna::rt::BusEventPacket& out_pkt) noexcept {
    return event_bus_.try_pop(out_pkt);
}

bool SwarmScheduler::save_blackboard() const {
    std::ostringstream oss;
    for (const auto& s : slots_) {
        oss << s.slot_type << "\x1F" << s.key << "\x1F" << s.blake3_hash
            << "\x1F" << s.updated_at_sec << "\x1F" << s.value << "\x1E";
    }
    const std::string data = oss.str();
    return kizuna::safety::CheckpointManager::instance().save_wal_snapshot(
        "scratchpad_blackboard", data.data(), data.size());
}

bool SwarmScheduler::load_blackboard() {
    std::string data;
    if (!kizuna::safety::CheckpointManager::instance().load_wal_snapshot("scratchpad_blackboard", data)) {
        return false;
    }
    slots_.clear();
    size_t start = 0;
    while (start < data.size()) {
        const size_t end = data.find('\x1E', start);
        const std::string rec = data.substr(start, end == std::string::npos ? data.size() - start : end - start);
        if (!rec.empty()) {
            std::vector<std::string> f;
            size_t p = 0;
            for (int k = 0; k < 4; ++k) {
                const size_t sep = rec.find('\x1F', p);
                if (sep == std::string::npos) break;
                f.push_back(rec.substr(p, sep - p));
                p = sep + 1;
            }
            if (f.size() == 4) {
                slots_.push_back(BlackboardSlot{
                    f[0], f[1], rec.substr(p), f[2],
                    std::strtoull(f[3].c_str(), nullptr, 10)
                });
            }
        }
        if (end == std::string::npos) break;
        start = end + 1;
    }
    return true;
}

} // namespace kizuna::swarm
