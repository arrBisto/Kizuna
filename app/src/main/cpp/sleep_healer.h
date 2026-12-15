#pragma once

// ==============================================================================
// KIZUNA v3.2 — sleep_healer.h
// Manual "Sleep, Dream & Self-Heal" Ritual (0% -> 100% Consolidation Pipeline)
// ==============================================================================

#include <functional>
#include <string>

namespace kizuna::sleep {

struct SleepReport {
    bool        ok = false;
    size_t      duplicates_removed = 0;
    size_t      ast_docs_reindexed = 0;
    bool        kv_prefix_rebuilt = false;
    bool        sandbox_tmp_wiped = false;
    bool        github_backup_pushed = false;
    std::string final_checkpoint_blake3;
    std::string summary;
};

using SleepProgressCallback = std::function<void(int percent, const std::string& stage, const std::string& detail)>;

class SleepHealer {
public:
    static SleepHealer& instance() noexcept;

    // Runs the full 5-phase maintenance ritual cleanly on Efficiency Cores 0–3:
    //   0–20%  : Deduplicate Hippocampus memories & cooldowns
    //   20–45% : Reindex SQLCipher / FTS5 / Universal Gotchas
    //   45–70% : Re-embed RAG cheat sheets, Lua scripts, ECC & SELF_HARNESS AST docs
    //   70–90% : Rebuild KV prefix snapshot, save Soul Matrix & wipe sandbox_jail/tmp
    //   90–100%: Commit/push ai-auto-save GitHub snapshot + BLAKE3 WAL checkpoint
    SleepReport run_sleep_ritual(const std::string& files_dir,
                                 const std::string& github_repo_dir,
                                 SleepProgressCallback on_progress);

private:
    SleepHealer() = default;
    static void clear_directory_contents(const std::string& dir_path);
};

} // namespace kizuna::sleep
