#pragma once

// ==============================================================================
// KIZUNA v3.2 — swarm_scheduler.h
// Offline Main Orchestrator (1->2->3->4 Sequential Single-Model Mutex)
// + Typed BLAKE3 Blackboard Scratchpad (CODE, BUILD_EVIDENCE, MATH_PROOF, PLAN, GOTCHA)
// + Lock-Free Cross-Cluster Event Bus
// ==============================================================================

#include "spsc_ring.h"

#include <cstdint>
#include <functional>
#include <string>
#include <vector>

namespace kizuna::swarm {

struct BlackboardSlot {
    std::string slot_type;     // CODE | BUILD_EVIDENCE | MATH_PROOF | PLAN | GOTCHA
    std::string key;
    std::string value;
    std::string blake3_hash;
    uint64_t    updated_at_sec = 0;
};

struct SwarmStep {
    int         step_index = 1;
    std::string bot_id;
    std::string model_path_or_alias;
    bool        is_online = false;
    std::string endpoint_url;  // Used only when is_online == true (brokered via VaultSodium)
    std::string task_prompt;
    std::string output_slot_type = "PLAN";
    std::string output_slot_key;
    std::string status = "pending"; // pending | running | done | error
    std::string result_preview;
};

class SwarmScheduler {
public:
    static SwarmScheduler& instance() noexcept;

    bool init(const std::string& files_dir) noexcept;

    // Typed BLAKE3 Blackboard Scratchpad (delta-only updates skip identical hashes)
    bool write_blackboard_slot(const std::string& slot_type,
                               const std::string& key,
                               const std::string& value);
    bool read_blackboard_slot(const std::string& key, BlackboardSlot& out_slot) const;
    std::vector<BlackboardSlot> list_blackboard_slots() const;
    std::string blackboard_json() const;
    void clear_blackboard();

    // Sequential 1->2->3->4 Orchestrator execution under single-model mmap mutex
    std::vector<SwarmStep> execute_queue(
        std::vector<SwarmStep> steps,
        const std::function<void(const SwarmStep&)>& on_step_update = nullptr);

    // Cross-cluster SPSC event bus access
    bool emit_bus_event(uint16_t kind, const uint8_t* data, uint16_t len) noexcept;
    bool poll_bus_event(kizuna::rt::BusEventPacket& out_pkt) noexcept;
    kizuna::rt::SpscRing<kizuna::rt::BusEventPacket, 1024>* event_bus() noexcept { return &event_bus_; }

private:
    SwarmScheduler() = default;
    bool save_blackboard() const;
    bool load_blackboard();

    std::string files_dir_;
    std::vector<BlackboardSlot> slots_;
    kizuna::rt::SpscRing<kizuna::rt::BusEventPacket, 1024> event_bus_;
};

} // namespace kizuna::swarm
