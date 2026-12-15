// ==============================================================================
// KIZUNA v3.2 — hippocampus_rag.cpp
// 3-Tier Memory, Rolling Context Compactor & 9-Domain int8 SDOT + BM25 Hybrid RAG
// ==============================================================================

#include "hippocampus_rag.h"
#include "brain_engine.h"
#include "checkpoint_manager.h"
#include "core_pinning.h"

#include <algorithm>
#include <cctype>
#include <chrono>
#include <cmath>
#include <cstdio>
#include <cstring>
#include <ctime>
#include <dirent.h>
#include <fcntl.h>
#include <mutex>
#include <sstream>
#include <sys/stat.h>
#include <unistd.h>
#include <unordered_map>
#include <unordered_set>

#if defined(__aarch64__)
extern "C" {
    void kizuna_batch_scan_i8_sdot(const int8_t* query,
                                   const int8_t* matrix,
                                   const uint32_t* domain_masks,
                                   uint32_t required_mask,
                                   size_t count,
                                   size_t dim,
                                   int32_t* out_scores);
    void kizuna_quantize_f32_to_i8(const float* src, int8_t* dst, size_t n, float inv_scale);
}
#else
static void kizuna_quantize_f32_to_i8(const float* src, int8_t* dst, size_t n, float inv_scale) {
    for (size_t i = 0; i < n; ++i) {
        const int v = static_cast<int>(std::lround(src[i] * inv_scale));
        dst[i] = static_cast<int8_t>(std::clamp(v, -127, 127));
    }
}
static void kizuna_batch_scan_i8_sdot(const int8_t* query,
                                      const int8_t* matrix,
                                      const uint32_t* domain_masks,
                                      uint32_t required_mask,
                                      size_t count,
                                      size_t dim,
                                      int32_t* out_scores) {
    for (size_t r = 0; r < count; ++r) {
        if (required_mask != 0 && domain_masks && (domain_masks[r] & required_mask) == 0) {
            out_scores[r] = INT32_MIN;
            continue;
        }
        int32_t acc = 0;
        const int8_t* row = matrix + r * dim;
        for (size_t c = 0; c < dim; ++c) {
            acc += static_cast<int32_t>(query[c]) * static_cast<int32_t>(row[c]);
        }
        out_scores[r] = acc;
    }
}
#endif

#if defined(KIZUNA_HAS_SQLCIPHER) && KIZUNA_HAS_SQLCIPHER
#include <sqlite3.h>
#endif

namespace kizuna::memory {

namespace {

constexpr uint32_t kVecMagic = 0x4B5A5247u; // "KZRG"
constexpr size_t   kVecDim   = 384;
std::mutex g_rag_mutex;

struct VecFileHeader {
    uint32_t magic;
    uint32_t version;
    uint32_t dim;
    uint32_t count;
};

void quantize_unit_384(const float f[384], int8_t out[384]) noexcept {
    float max_abs = 0.0f;
    for (size_t i = 0; i < kVecDim; ++i) {
        const float a = std::fabs(f[i]);
        if (a > max_abs) max_abs = a;
    }
    const float inv_scale = max_abs > 1e-6f ? (127.0f / max_abs) : 1.0f;
    kizuna_quantize_f32_to_i8(f, out, kVecDim, inv_scale);
}

std::vector<std::string> tokenize_lower(const std::string& text) {
    std::vector<std::string> tokens;
    std::string cur;
    for (unsigned char ch : text) {
        if (std::isalnum(ch) || ch == '_') {
            cur.push_back(static_cast<char>(std::tolower(ch)));
        } else if (!cur.empty()) {
            if (cur.size() >= 2) tokens.push_back(std::move(cur));
            cur.clear();
        }
    }
    if (cur.size() >= 2) tokens.push_back(std::move(cur));
    return tokens;
}

float compute_bm25_lite(const std::vector<std::string>& query_terms,
                        const std::string& doc_text) {
    if (query_terms.empty() || doc_text.empty()) return 0.0f;
    const auto doc_terms = tokenize_lower(doc_text);
    if (doc_terms.empty()) return 0.0f;

    std::unordered_map<std::string, int> tf;
    for (const auto& t : doc_terms) tf[t]++;

    const float dl = static_cast<float>(doc_terms.size());
    constexpr float k1 = 1.2f;
    constexpr float b = 0.75f;
    constexpr float avgdl = 80.0f;
    float score = 0.0f;

    for (const auto& qt : query_terms) {
        auto it = tf.find(qt);
        if (it == tf.end()) continue;
        const float f = static_cast<float>(it->second);
        score += (f * (k1 + 1.0f)) / (f + k1 * (1.0f - b + b * (dl / avgdl)));
    }
    return score;
}

std::string read_file_text(const std::string& path) {
    const int fd = ::open(path.c_str(), O_RDONLY | O_CLOEXEC);
    if (fd < 0) return {};
    struct stat st{};
    if (::fstat(fd, &st) != 0 || st.st_size <= 0 || st.st_size > 2 * 1024 * 1024) {
        ::close(fd);
        return {};
    }
    std::string out(static_cast<size_t>(st.st_size), '\0');
    size_t got = 0;
    while (got < out.size()) {
        const ssize_t r = ::read(fd, out.data() + got, out.size() - got);
        if (r <= 0) break;
        got += static_cast<size_t>(r);
    }
    ::close(fd);
    out.resize(got);
    return out;
}

std::string sanitize_sep(std::string s) {
    for (char& c : s) {
        if (c == '\x1E' || c == '\x1F') c = ' ';
    }
    return s;
}

std::vector<std::string> split_char(const std::string& s, char sep) {
    std::vector<std::string> parts;
    size_t start = 0;
    while (start <= s.size()) {
        const size_t pos = s.find(sep, start);
        if (pos == std::string::npos) {
            parts.push_back(s.substr(start));
            break;
        }
        parts.push_back(s.substr(start, pos - start));
        start = pos + 1;
    }
    return parts;
}

} // namespace

HippocampusRag& HippocampusRag::instance() noexcept {
    static HippocampusRag inst;
    return inst;
}

HippocampusRag::~HippocampusRag() {
    shutdown();
}

bool HippocampusRag::init(const std::string& files_dir, const std::string& sqlcipher_key) noexcept {
    std::lock_guard<std::mutex> lock(g_rag_mutex);
    files_dir_ = files_dir;
    vector_bin_path_ = files_dir_ + "/rag_vectors.bin";
    open_sqlcipher_if_available(sqlcipher_key);
    load_persisted_state();
    return true;
}

void HippocampusRag::shutdown() noexcept {
    std::lock_guard<std::mutex> lock(g_rag_mutex);
    save_persisted_state();
#if defined(KIZUNA_HAS_SQLCIPHER) && KIZUNA_HAS_SQLCIPHER
    if (sql_db_) {
        sqlite3_close(static_cast<sqlite3*>(sql_db_));
        sql_db_ = nullptr;
    }
#endif
}

bool HippocampusRag::open_sqlcipher_if_available(const std::string& key) {
#if defined(KIZUNA_HAS_SQLCIPHER) && KIZUNA_HAS_SQLCIPHER
    const std::string db_path = files_dir_ + "/hippocampus.db";
    sqlite3* db = nullptr;
    if (sqlite3_open(db_path.c_str(), &db) != SQLITE_OK) return false;
    if (!key.empty()) {
        sqlite3_key(db, key.data(), static_cast<int>(key.size()));
    }
    const char* schema_sql =
        "CREATE VIRTUAL TABLE IF NOT EXISTS rag_fts USING fts5(doc_id UNINDEXED, domain UNINDEXED, title, content);"
        "CREATE TABLE IF NOT EXISTS gotchas (id INTEGER PRIMARY KEY AUTOINCREMENT, sig TEXT UNIQUE, rule_line TEXT, verified_fix TEXT, hits INTEGER, updated INTEGER);"
        "CREATE TABLE IF NOT EXISTS shared_culture (k TEXT PRIMARY KEY, callback TEXT, last_used INTEGER, cooldown INTEGER);";
    sqlite3_exec(db, schema_sql, nullptr, nullptr, nullptr);
    sql_db_ = db;
    return true;
#else
    (void)key;
    return false;
#endif
}

bool HippocampusRag::add_document_chunk(uint32_t domain_mask,
                                        const std::string& source_path,
                                        const std::string& title,
                                        const std::string& content) {
    if (content.empty()) return false;
    const std::string hash = kizuna::safety::blake3_hex(content.data(), content.size());

    float emb[kVecDim]{};
    kizuna::brain::BrainEngine::instance().compute_embedding_384(title + "\n" + content, emb);

    std::lock_guard<std::mutex> lock(g_rag_mutex);
    for (const auto& existing : chunks_) {
        if (existing.content_hash == hash && existing.domain_mask == domain_mask) {
            return true; // Skip exact duplicate
        }
    }

    StoredChunk ch{};
    ch.id = next_chunk_id_++;
    ch.domain_mask = domain_mask;
    ch.source_path = source_path;
    ch.title = title;
    ch.content = content;
    ch.content_hash = hash;
    quantize_unit_384(emb, ch.vec_i8);

    packed_masks_.push_back(ch.domain_mask);
    packed_vectors_.insert(packed_vectors_.end(), ch.vec_i8, ch.vec_i8 + kVecDim);
    chunks_.push_back(std::move(ch));

#if defined(KIZUNA_HAS_SQLCIPHER) && KIZUNA_HAS_SQLCIPHER
    if (sql_db_) {
        sqlite3_stmt* stmt = nullptr;
        const char* ins = "INSERT INTO rag_fts(doc_id, domain, title, content) VALUES(?,?,?,?);";
        if (sqlite3_prepare_v2(static_cast<sqlite3*>(sql_db_), ins, -1, &stmt, nullptr) == SQLITE_OK) {
            sqlite3_bind_int(stmt, 1, static_cast<int>(next_chunk_id_ - 1));
            sqlite3_bind_int(stmt, 2, static_cast<int>(domain_mask));
            sqlite3_bind_text(stmt, 3, title.c_str(), -1, SQLITE_TRANSIENT);
            sqlite3_bind_text(stmt, 4, content.c_str(), -1, SQLITE_TRANSIENT);
            sqlite3_step(stmt);
            sqlite3_finalize(stmt);
        }
    }
#endif
    return true;
}

bool HippocampusRag::flush_vector_index() noexcept {
    std::lock_guard<std::mutex> lock(g_rag_mutex);
    if (vector_bin_path_.empty()) return false;

    const std::string tmp = vector_bin_path_ + ".tmp";
    const int fd = ::open(tmp.c_str(), O_WRONLY | O_CREAT | O_TRUNC | O_CLOEXEC, 0600);
    if (fd < 0) return false;

    VecFileHeader hdr{kVecMagic, 1u, static_cast<uint32_t>(kVecDim), static_cast<uint32_t>(chunks_.size())};
    bool ok = (::write(fd, &hdr, sizeof(hdr)) == static_cast<ssize_t>(sizeof(hdr)));
    if (ok && !packed_masks_.empty()) {
        const size_t mb = packed_masks_.size() * sizeof(uint32_t);
        ok = (::write(fd, packed_masks_.data(), mb) == static_cast<ssize_t>(mb));
    }
    if (ok && !packed_vectors_.empty()) {
        const size_t vb = packed_vectors_.size() * sizeof(int8_t);
        ok = (::write(fd, packed_vectors_.data(), vb) == static_cast<ssize_t>(vb));
    }
    if (ok) ok = (::fsync(fd) == 0);
    ::close(fd);
    if (!ok || ::rename(tmp.c_str(), vector_bin_path_.c_str()) != 0) {
        ::unlink(tmp.c_str());
        return false;
    }
    return save_persisted_state();
}

std::vector<RagChunkHit> HippocampusRag::search_hybrid(const std::string& query,
                                                       uint32_t domain_mask,
                                                       size_t top_k) {
    const auto t0 = std::chrono::steady_clock::now();
    std::vector<RagChunkHit> results;
    if (query.empty() || top_k == 0) return results;

    float q_f32[kVecDim]{};
    kizuna::brain::BrainEngine::instance().compute_embedding_384(query, q_f32);
    int8_t q_i8[kVecDim]{};
    quantize_unit_384(q_f32, q_i8);
    const auto q_terms = tokenize_lower(query);

    std::lock_guard<std::mutex> lock(g_rag_mutex);
    const size_t count = chunks_.size();
    if (count == 0) return results;

    std::vector<int32_t> sdot_scores(count, INT32_MIN);
    kizuna_batch_scan_i8_sdot(q_i8,
                              packed_vectors_.data(),
                              packed_masks_.data(),
                              domain_mask,
                              count,
                              kVecDim,
                              sdot_scores.data());

    // Normalize SDOT + BM25 via weighted fusion
    int32_t max_sdot = 1;
    for (size_t i = 0; i < count; ++i) {
        if (sdot_scores[i] > max_sdot) max_sdot = sdot_scores[i];
    }

    std::vector<RagChunkHit> candidates;
    candidates.reserve(count);
    for (size_t i = 0; i < count; ++i) {
        if (sdot_scores[i] == INT32_MIN) continue;
        const float bm25 = compute_bm25_lite(q_terms, chunks_[i].title + " " + chunks_[i].content);
        const float vec_norm = static_cast<float>(std::max(0, sdot_scores[i])) / static_cast<float>(max_sdot);
        const float fused = vec_norm * 0.62f + std::min(bm25 / 3.0f, 1.0f) * 0.38f;
        candidates.push_back(RagChunkHit{
            chunks_[i].id,
            chunks_[i].domain_mask,
            chunks_[i].source_path,
            chunks_[i].title,
            chunks_[i].content,
            sdot_scores[i],
            bm25,
            fused
        });
    }

    std::sort(candidates.begin(), candidates.end(),
              [](const RagChunkHit& a, const RagChunkHit& b) { return a.fused_score > b.fused_score; });

    if (candidates.size() > top_k) candidates.resize(top_k);
    const auto t1 = std::chrono::steady_clock::now();
    last_query_ms_ = std::chrono::duration<double, std::milli>(t1 - t0).count();
    return candidates;
}

size_t HippocampusRag::ingest_directory(const std::string& dir_path, uint32_t domain_mask) {
    DIR* dir = ::opendir(dir_path.c_str());
    if (!dir) return 0;
    size_t added = 0;
    struct dirent* ent = nullptr;
    while ((ent = ::readdir(dir)) != nullptr) {
        const std::string name = ent->d_name;
        if (name == "." || name == "..") continue;
        const std::string full = dir_path + "/" + name;
        struct stat st{};
        if (::stat(full.c_str(), &st) != 0) continue;
        if (S_ISDIR(st.st_mode)) {
            added += ingest_directory(full, domain_mask);
        } else if (S_ISREG(st.st_mode)) {
            const std::string text = read_file_text(full);
            if (text.empty()) continue;
            // Chunk into ~1200-char windows for tight embedding precision
            size_t off = 0;
            int part = 0;
            while (off < text.size()) {
                const size_t len = std::min<size_t>(1200, text.size() - off);
                if (add_document_chunk(domain_mask, full, name + "#" + std::to_string(part++), text.substr(off, len))) {
                    ++added;
                }
                off += len;
            }
        }
    }
    ::closedir(dir);
    return added;
}

void HippocampusRag::set_core_bond(const std::string& name,
                                   const std::string& birthday_mm_dd,
                                   const std::vector<std::string>& projects) {
    std::lock_guard<std::mutex> lock(g_rag_mutex);
    core_bond_.preferred_name = name;
    core_bond_.birthday_mm_dd = birthday_mm_dd;
    core_bond_.favorite_projects = projects;
    save_persisted_state();
}

CoreBondProfile HippocampusRag::get_core_bond() const {
    std::lock_guard<std::mutex> lock(g_rag_mutex);
    return core_bond_;
}

bool HippocampusRag::is_user_birthday_today() const {
    std::lock_guard<std::mutex> lock(g_rag_mutex);
    if (core_bond_.birthday_mm_dd.size() != 5) return false;
    const std::time_t t = std::time(nullptr);
    struct tm lt{};
    localtime_r(&t, &lt);
    char today[8]{};
    std::snprintf(today, sizeof(today), "%02d-%02d", lt.tm_mon + 1, lt.tm_mday);
    return core_bond_.birthday_mm_dd == today;
}

void HippocampusRag::add_shared_culture(const std::string& key,
                                        const std::string& callback_text,
                                        uint32_t cooldown_sec) {
    std::lock_guard<std::mutex> lock(g_rag_mutex);
    auto it = std::find_if(culture_.begin(), culture_.end(),
                           [&](const SharedCultureItem& c) { return c.key == key; });
    if (it != culture_.end()) {
        it->callback_text = callback_text;
        it->cooldown_sec = cooldown_sec;
    } else {
        culture_.push_back(SharedCultureItem{key, callback_text, 0, cooldown_sec});
    }
    save_persisted_state();
}

std::vector<SharedCultureItem> HippocampusRag::get_ready_culture_callbacks() {
    std::lock_guard<std::mutex> lock(g_rag_mutex);
    const uint64_t now = static_cast<uint64_t>(std::time(nullptr));
    std::vector<SharedCultureItem> ready;
    for (auto& c : culture_) {
        if (now >= c.last_used_sec + c.cooldown_sec) {
            ready.push_back(c);
            c.last_used_sec = now;
        }
    }
    return ready;
}

void HippocampusRag::record_gotcha(const std::string& signature,
                                   const std::string& rule_line,
                                   const std::string& verified_fix) {
    if (signature.empty() || rule_line.empty()) return;
    std::lock_guard<std::mutex> lock(g_rag_mutex);
    const uint64_t now = static_cast<uint64_t>(std::time(nullptr));
    auto it = std::find_if(gotchas_.begin(), gotchas_.end(),
                           [&](const GotchaRule& g) { return g.signature == signature; });
    if (it != gotchas_.end()) {
        it->rule_line = rule_line;
        it->verified_fix = verified_fix;
        it->hit_count++;
        it->updated_at_sec = now;
    } else {
        gotchas_.push_back(GotchaRule{next_gotcha_id_++, signature, rule_line, verified_fix, 1, now});
    }
    save_persisted_state();
}

std::vector<GotchaRule> HippocampusRag::match_gotchas(const std::string& context_query, size_t max_items) const {
    const auto q_terms = tokenize_lower(context_query);
    std::lock_guard<std::mutex> lock(g_rag_mutex);
    std::vector<std::pair<float, GotchaRule>> scored;
    for (const auto& g : gotchas_) {
        const float bm = compute_bm25_lite(q_terms, g.signature + " " + g.rule_line + " " + g.verified_fix);
        const float boost = static_cast<float>(std::min(g.hit_count, 5u)) * 0.1f;
        scored.emplace_back(bm + boost, g);
    }
    std::sort(scored.begin(), scored.end(),
              [](const auto& a, const auto& b) { return a.first > b.first; });
    std::vector<GotchaRule> out;
    for (size_t i = 0; i < scored.size() && i < max_items; ++i) {
        out.push_back(scored[i].second);
    }
    return out;
}

std::string HippocampusRag::build_critical_gotchas_block(const std::string& context_query) const {
    const auto matches = match_gotchas(context_query, 5);
    if (matches.empty()) return {};
    std::ostringstream oss;
    oss << "[CRITICAL GOTCHAS - DO NOT REPEAT]\n";
    for (const auto& g : matches) {
        oss << "- " << g.rule_line;
        if (!g.verified_fix.empty()) oss << " | FIX: " << g.verified_fix;
        oss << "\n";
    }
    return oss.str();
}

std::vector<GotchaRule> HippocampusRag::list_all_gotchas() const {
    std::lock_guard<std::mutex> lock(g_rag_mutex);
    return gotchas_;
}

bool HippocampusRag::needs_compaction(size_t used_tokens, size_t max_n_ctx) const noexcept {
    return max_n_ctx > 0 && (used_tokens * 100 >= max_n_ctx * 80);
}

std::string HippocampusRag::compact_context_to_anchor(const std::vector<std::string>& turns,
                                                      size_t target_anchor_tokens) {
    kizuna::hw::pin_current_thread(kizuna::hw::ClusterRole::EfficiencyWorker, "kz_hippo_cmp");
    std::ostringstream anchor;
    const size_t char_budget = target_anchor_tokens * 4;
    std::string existing;
    {
        std::lock_guard<std::mutex> lock(g_rag_mutex);
        existing = rolling_anchor_;
    }
    if (!existing.empty()) {
        anchor << existing.substr(0, std::min<size_t>(existing.size(), char_budget / 2)) << " | ";
    }
    // Retain key sentences/decisions prioritizing the most recent turns
    const size_t start = turns.size() > 8 ? turns.size() - 8 : 0;
    for (size_t i = start; i < turns.size(); ++i) {
        std::string line = turns[i];
        if (line.size() > 140) line = line.substr(0, 140) + "...";
        if (anchor.str().size() + line.size() + 3 > char_budget) break;
        anchor << line << " | ";
    }
    std::string result = anchor.str();
    std::lock_guard<std::mutex> lock(g_rag_mutex);
    rolling_anchor_ = result;
    save_persisted_state();
    return result;
}

std::string HippocampusRag::current_anchor() const {
    std::lock_guard<std::mutex> lock(g_rag_mutex);
    return rolling_anchor_;
}

size_t HippocampusRag::deduplicate_memories() {
    std::lock_guard<std::mutex> lock(g_rag_mutex);
    std::unordered_set<std::string> seen;
    std::vector<StoredChunk> kept;
    std::vector<int8_t> new_vecs;
    std::vector<uint32_t> new_masks;
    size_t removed = 0;
    for (auto& ch : chunks_) {
        const std::string key = std::to_string(ch.domain_mask) + ":" + ch.content_hash;
        if (seen.insert(key).second) {
            new_masks.push_back(ch.domain_mask);
            new_vecs.insert(new_vecs.end(), ch.vec_i8, ch.vec_i8 + kVecDim);
            kept.push_back(std::move(ch));
        } else {
            ++removed;
        }
    }
    chunks_.swap(kept);
    packed_vectors_.swap(new_vecs);
    packed_masks_.swap(new_masks);
    return removed;
}

bool HippocampusRag::reindex_and_vacuum() {
#if defined(KIZUNA_HAS_SQLCIPHER) && KIZUNA_HAS_SQLCIPHER
    std::lock_guard<std::mutex> lock(g_rag_mutex);
    if (sql_db_) {
        sqlite3_exec(static_cast<sqlite3*>(sql_db_), "REINDEX; VACUUM;", nullptr, nullptr, nullptr);
    }
#endif
    return flush_vector_index();
}

RagStats HippocampusRag::stats() const noexcept {
    std::lock_guard<std::mutex> lock(g_rag_mutex);
    return RagStats{
        chunks_.size(),
        packed_vectors_.size(),
        gotchas_.size(),
        culture_.size(),
        last_query_ms_
    };
}

const char* HippocampusRag::domain_name(uint32_t single_bit) noexcept {
    switch (single_bit) {
        case DOMAIN_SELF_HARNESS:  return "SELF_HARNESS";
        case DOMAIN_GODOT:         return "GODOT";
        case DOMAIN_BLENDER:       return "BLENDER";
        case DOMAIN_APP_UI:        return "APP_UI";
        case DOMAIN_POLYGLOT_CODE: return "POLYGLOT_CODE";
        case DOMAIN_ASM_INTERNALS: return "ASM_INTERNALS";
        case DOMAIN_LINUX_CLI:     return "LINUX_CLI";
        case DOMAIN_MATH_PHYSICS:  return "MATH_PHYSICS";
        case DOMAIN_GAME_VAULT:    return "GAME_VAULT";
        default:                   return "ALL";
    }
}

bool HippocampusRag::save_persisted_state() const {
    std::ostringstream oss;
    oss << "BOND\x1F" << sanitize_sep(core_bond_.preferred_name)
        << "\x1F" << sanitize_sep(core_bond_.birthday_mm_dd) << "\n";
    for (const auto& p : core_bond_.favorite_projects) {
        oss << "PROJ\x1F" << sanitize_sep(p) << "\n";
    }
    oss << "ANCHOR\x1F" << sanitize_sep(rolling_anchor_) << "\n";
    for (const auto& c : culture_) {
        oss << "CULT\x1F" << sanitize_sep(c.key) << "\x1F" << sanitize_sep(c.callback_text)
            << "\x1F" << c.last_used_sec << "\x1F" << c.cooldown_sec << "\n";
    }
    for (const auto& g : gotchas_) {
        oss << "GOTCHA\x1F" << g.id << "\x1F" << sanitize_sep(g.signature)
            << "\x1F" << sanitize_sep(g.rule_line) << "\x1F" << sanitize_sep(g.verified_fix)
            << "\x1F" << g.hit_count << "\x1F" << g.updated_at_sec << "\n";
    }
    const std::string data = oss.str();
    return kizuna::safety::CheckpointManager::instance().save_wal_snapshot(
        "hippocampus_meta", data.data(), data.size());
}

bool HippocampusRag::load_persisted_state() {
    std::string data;
    if (!kizuna::safety::CheckpointManager::instance().load_wal_snapshot("hippocampus_meta", data)) {
        return false;
    }
    core_bond_.favorite_projects.clear();
    culture_.clear();
    gotchas_.clear();
    const auto lines = split_char(data, '\n');
    for (const auto& line : lines) {
        if (line.empty()) continue;
        const auto f = split_char(line, '\x1F');
        if (f[0] == "BOND" && f.size() >= 3) {
            core_bond_.preferred_name = f[1];
            core_bond_.birthday_mm_dd = f[2];
        } else if (f[0] == "PROJ" && f.size() >= 2) {
            core_bond_.favorite_projects.push_back(f[1]);
        } else if (f[0] == "ANCHOR" && f.size() >= 2) {
            rolling_anchor_ = f[1];
        } else if (f[0] == "CULT" && f.size() >= 5) {
            culture_.push_back(SharedCultureItem{
                f[1], f[2], std::strtoull(f[3].c_str(), nullptr, 10),
                static_cast<uint32_t>(std::strtoul(f[4].c_str(), nullptr, 10))
            });
        } else if (f[0] == "GOTCHA" && f.size() >= 7) {
            GotchaRule g{};
            g.id = std::strtoull(f[1].c_str(), nullptr, 10);
            g.signature = f[2];
            g.rule_line = f[3];
            g.verified_fix = f[4];
            g.hit_count = static_cast<uint32_t>(std::strtoul(f[5].c_str(), nullptr, 10));
            g.updated_at_sec = std::strtoull(f[6].c_str(), nullptr, 10);
            if (g.id >= next_gotcha_id_) next_gotcha_id_ = g.id + 1;
            gotchas_.push_back(std::move(g));
        }
    }
    return true;
}

} // namespace kizuna::memory
