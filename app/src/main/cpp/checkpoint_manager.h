#pragma once

// ==============================================================================
// KIZUNA v3.2 — checkpoint_manager.h
// Crash-Proof sigaction Flight-Recorder, BLAKE3 Hashing & Atomic WAL Snapshots
// ==============================================================================

#include <cstddef>
#include <cstdint>
#include <string>

namespace kizuna::safety {

struct Blake3Digest {
    uint8_t bytes[32]{};
};

// Pure C++17 BLAKE3 (RFC / official spec 7-round compression) for zero-dependency WAL integrity
Blake3Digest blake3_hash(const void* data, size_t len) noexcept;
std::string blake3_hex(const void* data, size_t len);
std::string blake3_file_hex(const std::string& path);

struct CrashFlightRecord {
    uint32_t magic;            // 0x4B5A4652 ("KZFR")
    uint32_t version;          // 1
    int32_t  signal_num;
    int32_t  signal_code;
    uint64_t fault_addr;
    uint64_t pc_addr;
    uint64_t lr_addr;
    uint64_t sp_addr;
    uint64_t timestamp_sec;
    uint64_t tid;
    char     active_stage[64];
    char     last_tool[64];
    uint8_t  digest[32];
};

class CheckpointManager {
public:
    static CheckpointManager& instance() noexcept;

    // Initializes snapshot directory, installs sigaltstack + sigaction handlers
    // for SIGSEGV, SIGABRT, SIGBUS, SIGFPE, and SIGILL.
    bool init(const std::string& files_dir) noexcept;
    void shutdown() noexcept;

    // Updates async-signal-safe breadcrumbs recorded if a fatal signal occurs
    void set_active_stage(const char* stage) noexcept;
    void set_last_tool(const char* tool_name) noexcept;

    // Atomic WAL snapshot write (temp file -> BLAKE3 header -> fsync -> rename -> dir fsync)
    bool save_wal_snapshot(const std::string& slot_name,
                           const void* payload,
                           size_t len,
                           std::string* out_blake3_hex = nullptr) noexcept;

    // Reads and verifies the BLAKE3 checksum of a saved WAL snapshot
    bool load_wal_snapshot(const std::string& slot_name,
                           std::string& out_payload,
                           std::string* out_blake3_hex = nullptr) noexcept;

    bool has_pending_crash_report() const noexcept;
    bool consume_crash_report(CrashFlightRecord& out_record) noexcept;
    std::string format_crash_gotcha_rule(const CrashFlightRecord& rec) const;

    const std::string& base_dir() const noexcept { return base_dir_; }

private:
    CheckpointManager() = default;
    std::string snapshot_path(const std::string& slot_name) const;
    static void signal_handler(int sig, siginfo_t* info, void* ucontext) noexcept;

    std::string base_dir_;
    std::string crash_file_path_;
    bool handlers_installed_ = false;
};

} // namespace kizuna::safety
