#pragma once

// ==============================================================================
// KIZUNA v3.2 — hippocampus_rag.h
// 3-Tier Memory ([CORE_BOND], [SHARED_CULTURE], [UNIVERSAL_GOTCHAS]),
// Rolling Context Compactor (80% n_ctx -> 150-token anchor on Cores 0–3),
// and 9-Domain Bitmask-Gated int8 SDOT + BM25/FTS5 Hybrid RAG Store.
// ==============================================================================

#include <cstdint>
#include <string>
#include <vector>

namespace kizuna::memory {

enum RagDomain : uint32_t {
    DOMAIN_SELF_HARNESS  = 1u << 0, // KIZUNA C++/JNI/Lua SDK + affaan-m/ECC workflows
    DOMAIN_GODOT         = 1u << 1,
    DOMAIN_BLENDER       = 1u << 2,
    DOMAIN_APP_UI        = 1u << 3,
    DOMAIN_POLYGLOT_CODE = 1u << 4,
    DOMAIN_ASM_INTERNALS = 1u << 5,
    DOMAIN_LINUX_CLI     = 1u << 6,
    DOMAIN_MATH_PHYSICS  = 1u << 7,
    DOMAIN_GAME_VAULT    = 1u << 8,
    DOMAIN_ALL           = 0x01FFu
};

struct RagChunkHit {
    uint32_t    id = 0;
    uint32_t    domain_mask = 0;
    std::string source_path;
    std::string title;
    std::string content;
    int32_t     sdot_score = 0;
    float       bm25_score = 0.0f;
    float       fused_score = 0.0f;
};

struct CoreBondProfile {
    std::string preferred_name;
    std::string birthday_mm_dd; // e.g. "07-14"
    std::vector<std::string> favorite_projects;
};

struct SharedCultureItem {
    std::string key;
    std::string callback_text;
    uint64_t    last_used_sec = 0;
    uint32_t    cooldown_sec = 3600;
};

struct GotchaRule {
    uint64_t    id = 0;
    std::string signature;    // Normalized error/tool key
    std::string rule_line;    // 1-line "DO NOT REPEAT" rule
    std::string verified_fix; // Verified command/patch fix
    uint32_t    hit_count = 1;
    uint64_t    updated_at_sec = 0;
};

struct RagStats {
    size_t chunk_count = 0;
    size_t vector_bytes = 0;
    size_t gotcha_count = 0;
    size_t culture_count = 0;
    double last_query_ms = 0.0;
};

class HippocampusRag {
public:
    static HippocampusRag& instance() noexcept;

    bool init(const std::string& files_dir, const std::string& sqlcipher_key = "") noexcept;
    void shutdown() noexcept;

    // --------------------------------------------------------------------------
    // 9-Domain int8 SDOT + BM25 Hybrid RAG
    // --------------------------------------------------------------------------
    bool add_document_chunk(uint32_t domain_mask,
                            const std::string& source_path,
                            const std::string& title,
                            const std::string& content);

    // Rebuilds mmap-aligned rag_vectors.bin from all chunks and quantizes to int8[384]
    bool flush_vector_index() noexcept;

    // Scans int8 vectors via neon_math.s kizuna_batch_scan_i8_sdot + BM25 keyword fusion
    std::vector<RagChunkHit> search_hybrid(const std::string& query,
                                           uint32_t domain_mask = DOMAIN_ALL,
                                           size_t top_k = 5);

    // Seeds all markdown/text cheat-sheet packs from a directory recursively
    size_t ingest_directory(const std::string& dir_path, uint32_t domain_mask);

    // --------------------------------------------------------------------------
    // Tier 1-3 Structured Memory Tables
    // --------------------------------------------------------------------------
    void set_core_bond(const std::string& name,
                       const std::string& birthday_mm_dd,
                       const std::vector<std::string>& projects);
    CoreBondProfile get_core_bond() const;
    bool is_user_birthday_today() const;

    void add_shared_culture(const std::string& key,
                            const std::string& callback_text,
                            uint32_t cooldown_sec = 3600);
    std::vector<SharedCultureItem> get_ready_culture_callbacks();

    void record_gotcha(const std::string& signature,
                       const std::string& rule_line,
                       const std::string& verified_fix);
    std::vector<GotchaRule> match_gotchas(const std::string& context_query, size_t max_items = 5) const;
    std::string build_critical_gotchas_block(const std::string& context_query) const;
    std::vector<GotchaRule> list_all_gotchas() const;

    // --------------------------------------------------------------------------
    // Rolling Context Compactor (triggers at 80% n_ctx)
    // --------------------------------------------------------------------------
    bool needs_compaction(size_t used_tokens, size_t max_n_ctx) const noexcept;
    std::string compact_context_to_anchor(const std::vector<std::string>& turns,
                                          size_t target_anchor_tokens = 150);
    std::string current_anchor() const;

    // Maintenance hooks invoked by sleep_healer.cpp
    size_t deduplicate_memories();
    bool reindex_and_vacuum();
    RagStats stats() const noexcept;

    static const char* domain_name(uint32_t single_bit) noexcept;

private:
    HippocampusRag() = default;
    ~HippocampusRag();

    bool load_persisted_state();
    bool save_persisted_state() const;
    bool open_sqlcipher_if_available(const std::string& key);

    struct StoredChunk {
        uint32_t    id = 0;
        uint32_t    domain_mask = 0;
        std::string source_path;
        std::string title;
        std::string content;
        std::string content_hash;
        int8_t      vec_i8[384]{};
    };

    std::string files_dir_;
    std::string vector_bin_path_;
    void*       sql_db_ = nullptr;

    std::vector<StoredChunk>       chunks_;
    std::vector<int8_t>            packed_vectors_; // Contiguous [chunk_count * 384] for SDOT
    std::vector<uint32_t>          packed_masks_;
    CoreBondProfile                core_bond_;
    std::vector<SharedCultureItem> culture_;
    std::vector<GotchaRule>        gotchas_;
    std::string                    rolling_anchor_;
    double                         last_query_ms_ = 0.0;
    uint32_t                       next_chunk_id_ = 1;
    uint64_t                       next_gotcha_id_ = 1;
};

} // namespace kizuna::memory
