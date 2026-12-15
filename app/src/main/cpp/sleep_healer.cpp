// ==============================================================================
// KIZUNA v3.2 — sleep_healer.cpp
// Manual "Sleep, Dream & Self-Heal" Ritual (0% -> 100% Consolidation Pipeline)
// ==============================================================================

#include "sleep_healer.h"
#include "brain_engine.h"
#include "checkpoint_manager.h"
#include "core_pinning.h"
#include "git_github_sync.h"
#include "hippocampus_rag.h"
#include "soul_matrix.h"

#include <dirent.h>
#include <sstream>
#include <sys/stat.h>
#include <unistd.h>

namespace kizuna::sleep {

SleepHealer& SleepHealer::instance() noexcept {
    static SleepHealer inst;
    return inst;
}

void SleepHealer::clear_directory_contents(const std::string& dir_path) {
    DIR* dir = ::opendir(dir_path.c_str());
    if (!dir) return;
    struct dirent* ent = nullptr;
    while ((ent = ::readdir(dir)) != nullptr) {
        const std::string name = ent->d_name;
        if (name == "." || name == "..") continue;
        const std::string full = dir_path + "/" + name;
        struct stat st{};
        if (::lstat(full.c_str(), &st) != 0) continue;
        if (S_ISDIR(st.st_mode)) {
            clear_directory_contents(full);
            ::rmdir(full.c_str());
        } else {
            ::unlink(full.c_str());
        }
    }
    ::closedir(dir);
}

SleepReport SleepHealer::run_sleep_ritual(const std::string& files_dir,
                                          const std::string& github_repo_dir,
                                          SleepProgressCallback on_progress) {
    kizuna::hw::pin_current_thread(kizuna::hw::ClusterRole::EfficiencyWorker, "kz_sleep_heal");
    kizuna::safety::CheckpointManager::instance().set_active_stage("sleep_healer");

    SleepReport report{};
    auto emit = [&](int pct, const std::string& stage, const std::string& detail) {
        if (on_progress) on_progress(pct, stage, detail);
    };

    // Phase 1 (0–20%): Memory deduplication
    emit(5, "Deduplicating Hippocampus memories", "Scanning content hashes across 9 RAG domains");
    report.duplicates_removed = kizuna::memory::HippocampusRag::instance().deduplicate_memories();
    emit(20, "Memories consolidated",
         "Removed " + std::to_string(report.duplicates_removed) + " duplicate entries");

    // Phase 2 (20–45%): SQLCipher / FTS5 / Gotchas REINDEX + VACUUM
    emit(30, "Reindexing SQLCipher & Gotchas", "Optimizing FTS5 BM25 index and Universal Gotchas");
    kizuna::memory::HippocampusRag::instance().reindex_and_vacuum();
    emit(45, "Database compacted", "SQLCipher REINDEX & rag_vectors.bin synchronized");

    // Phase 3 (45–70%): Re-embed cheat sheets, Lua plugins, ECC workflows & AST self-docs
    emit(55, "Embedding RAG & SELF_HARNESS docs", "Indexing cheat_sheets/, plugins/, and /opt/ecc");
    size_t indexed = 0;
    indexed += kizuna::memory::HippocampusRag::instance().ingest_directory(
        files_dir + "/cheat_sheets", kizuna::memory::DOMAIN_SELF_HARNESS);
    indexed += kizuna::memory::HippocampusRag::instance().ingest_directory(
        files_dir + "/lua_plugins", kizuna::memory::DOMAIN_POLYGLOT_CODE);
    indexed += kizuna::memory::HippocampusRag::instance().ingest_directory(
        files_dir + "/rootfs/debian-arm64/opt/ecc", kizuna::memory::DOMAIN_SELF_HARNESS);
    indexed += kizuna::memory::HippocampusRag::instance().ingest_directory(
        files_dir + "/rootfs/debian-arm64/opt/blender-skills", kizuna::memory::DOMAIN_BLENDER);
    kizuna::memory::HippocampusRag::instance().flush_vector_index();
    report.ast_docs_reindexed = indexed;
    emit(70, "Embeddings updated",
         "Indexed " + std::to_string(indexed) + " new/updated doc chunks");

    // Phase 4 (70–90%): Save Soul state, rebuild KV prefix cache & wipe sandbox temp
    emit(78, "Rebuilding KV prefix snapshot", "Saving warm Soul Matrix + Core Bond prefix state");
    kizuna::soul::SoulMatrix::instance().save_state();
    const std::string warm_prefix =
        "You are KIZUNA.\n" + kizuna::soul::SoulMatrix::instance().build_system_directive();
    if (kizuna::brain::BrainEngine::instance().is_loaded()) {
        report.kv_prefix_rebuilt = kizuna::brain::BrainEngine::instance()
            .save_prefix_snapshot("warm_boot_default", warm_prefix);
    }
    clear_directory_contents(files_dir + "/sandbox_jail/tmp");
    report.sandbox_tmp_wiped = true;
    emit(90, "Sandbox cleaned", "Cleared sandbox_jail/tmp and flushed Soul Matrix WAL");

    // Phase 5 (90–100%): Optional encrypted GitHub snapshot + final WAL checkpoint
    emit(94, "Creating final checkpoint", "Writing atomic BLAKE3 last_good_state.snap");
    if (!github_repo_dir.empty() && kizuna::git::GitGitHubSync::instance().cached_profile().authenticated) {
        const auto c_res = kizuna::git::GitGitHubSync::instance()
            .create_ai_checkpoint(github_repo_dir, "sleep-ritual");
        if (c_res.ok) {
            const auto p_res = kizuna::git::GitGitHubSync::instance().push_origin(github_repo_dir, "main");
            report.github_backup_pushed = p_res.ok;
        }
    }

    const auto rag_stats = kizuna::memory::HippocampusRag::instance().stats();
    std::ostringstream snap;
    snap << "sleep_ok=1 chunks=" << rag_stats.chunk_count
         << " gotchas=" << rag_stats.gotcha_count
         << " dup_removed=" << report.duplicates_removed
         << " ast_reindexed=" << report.ast_docs_reindexed
         << " kv_rebuilt=" << (report.kv_prefix_rebuilt ? 1 : 0);
    const std::string snap_str = snap.str();
    report.ok = kizuna::safety::CheckpointManager::instance().save_wal_snapshot(
        "last_good_state", snap_str.data(), snap_str.size(), &report.final_checkpoint_blake3);
    report.summary = snap_str;

    emit(100, "Sleep & Self-Heal Complete", "Health 100% — safe to shut down");
    return report;
}

} // namespace kizuna::sleep
