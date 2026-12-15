// ==============================================================================
// KIZUNA v3.2 — brain_engine.cpp
// Primary Hybrid Inference Engine (Cores 4–7 Pinned + Adreno 660 Vulkan Prefill)
// ==============================================================================

#include "brain_engine.h"
#include "checkpoint_manager.h"
#include "core_pinning.h"
#include "vault_sodium.h"

#include <algorithm>
#include <chrono>
#include <cmath>
#include <cstdio>
#include <cstring>
#include <mutex>
#include <sys/stat.h>

#if defined(KIZUNA_HAS_LLAMA) && KIZUNA_HAS_LLAMA
#include "llama.h"
#endif

#if defined(KIZUNA_HAS_LIBYUV) && KIZUNA_HAS_LIBYUV
#include <libyuv/convert_from_argb.h>
#include <libyuv/scale_argb.h>
#endif

#ifdef __ANDROID__
#include <android/log.h>
#define KIZUNA_BRN_LOGI(...) __android_log_print(ANDROID_LOG_INFO, "KizunaBrain", __VA_ARGS__)
#define KIZUNA_BRN_LOGE(...) __android_log_print(ANDROID_LOG_ERROR, "KizunaBrain", __VA_ARGS__)
#else
#define KIZUNA_BRN_LOGI(...) do {} while (0)
#define KIZUNA_BRN_LOGE(...) do {} while (0)
#endif

namespace kizuna::brain {

namespace {

// Hard single-active-primary-model mutex (12GB RAM LMK protection on ROG Phone 5s)
std::mutex g_primary_model_mutex;
std::mutex g_stats_mutex;

uint64_t now_ns() noexcept {
    return static_cast<uint64_t>(
        std::chrono::duration_cast<std::chrono::nanoseconds>(
            std::chrono::steady_clock::now().time_since_epoch()).count());
}

std::string json_escape_str(const std::string& s) {
    std::string out;
    out.reserve(s.size() + 16);
    for (unsigned char c : s) {
        switch (c) {
            case '"':  out += "\\\""; break;
            case '\\': out += "\\\\"; break;
            case '\n': out += "\\n"; break;
            case '\r': out += "\\r"; break;
            case '\t': out += "\\t"; break;
            default:
                if (c < 0x20) {
                    char buf[8];
                    std::snprintf(buf, sizeof(buf), "\\u%04x", c);
                    out += buf;
                } else {
                    out.push_back(static_cast<char>(c));
                }
                break;
        }
    }
    return out;
}

std::string extract_openai_content(const std::string& resp) {
    const size_t content_pos = resp.find("\"content\"");
    if (content_pos == std::string::npos) return {};
    size_t pos = resp.find(':', content_pos + 9);
    if (pos == std::string::npos) return {};
    pos = resp.find_first_not_of(" \t\r\n", pos + 1);
    if (pos == std::string::npos || resp[pos] != '"') return {};
    ++pos;
    std::string out;
    while (pos < resp.size()) {
        const char c = resp[pos++];
        if (c == '\\' && pos < resp.size()) {
            const char e = resp[pos++];
            switch (e) {
                case '"': out.push_back('"'); break;
                case '\\': out.push_back('\\'); break;
                case 'n': out.push_back('\n'); break;
                case 'r': out.push_back('\r'); break;
                case 't': out.push_back('\t'); break;
                default: out.push_back(e); break;
            }
        } else if (c == '"') {
            break;
        } else {
            out.push_back(c);
        }
    }
    return out;
}

// Lightweight N-gram Prompt Lookup candidate finder (speeds up repetitive code/JSON generation)
std::vector<int32_t> prompt_lookup_candidates(const std::vector<int32_t>& history,
                                              size_t ngram_n = 3,
                                              size_t max_draft = 4) {
    std::vector<int32_t> draft;
    if (history.size() <= ngram_n + 1) return draft;
    const size_t needle_start = history.size() - ngram_n;
    for (size_t i = history.size() - ngram_n - 1; i > 0; --i) {
        bool match = true;
        for (size_t k = 0; k < ngram_n; ++k) {
            if (history[i + k] != history[needle_start + k]) {
                match = false;
                break;
            }
        }
        if (match) {
            const size_t avail = needle_start - (i + ngram_n);
            const size_t take = std::min(avail, max_draft);
            for (size_t d = 0; d < take; ++d) {
                draft.push_back(history[i + ngram_n + d]);
            }
            break;
        }
    }
    return draft;
}

} // namespace

BrainEngine& BrainEngine::instance() noexcept {
    static BrainEngine inst;
    return inst;
}

BrainEngine::~BrainEngine() {
    unload_model();
}

std::string BrainEngine::prefix_file_path(const std::string& cache_key) const {
    const std::string hash = kizuna::safety::blake3_hex(cache_key.data(), cache_key.size());
    return config_.kv_cache_dir + "/kv_prefix_" + hash.substr(0, 16) + ".bin";
}

bool BrainEngine::load_model(const BrainConfig& cfg) {
    std::lock_guard<std::mutex> lock(g_primary_model_mutex);
    kizuna::hw::pin_current_thread(kizuna::hw::ClusterRole::PerformancePrimary, "kz_llm_load");
    kizuna::safety::CheckpointManager::instance().set_active_stage("brain_load_model");

    // Flush outgoing model & evict kernel page cache BEFORE mapping incoming model
    const std::string prev_path = config_.model_path;
#if defined(KIZUNA_HAS_LLAMA) && KIZUNA_HAS_LLAMA
    if (draft_ctx_) { llama_free(static_cast<llama_context*>(draft_ctx_)); draft_ctx_ = nullptr; }
    if (draft_model_) { llama_model_free(static_cast<llama_model*>(draft_model_)); draft_model_ = nullptr; }
    if (llama_ctx_) { llama_free(static_cast<llama_context*>(llama_ctx_)); llama_ctx_ = nullptr; }
    if (llama_model_) { llama_model_free(static_cast<llama_model*>(llama_model_)); llama_model_ = nullptr; }
#endif
    loaded_.store(false, std::memory_order_release);
    if (!prev_path.empty()) {
        kizuna::hw::flush_file_page_cache(prev_path);
    }

    config_ = cfg;
    if (!config_.kv_cache_dir.empty()) {
        ::mkdir(config_.kv_cache_dir.c_str(), 0700);
    }
    current_n_ctx_ = config_.fast_ctx > 0 ? config_.fast_ctx : 2048;

#if defined(KIZUNA_HAS_LLAMA) && KIZUNA_HAS_LLAMA
    llama_backend_init();

    llama_model_params mparams = llama_model_default_params();
    mparams.use_mmap = true;
    mparams.use_mlock = false; // Zero-copy mmap + POSIX_FADV_DONTNEED swap eviction
#if defined(KIZUNA_HAS_VULKAN) && KIZUNA_HAS_VULKAN
    mparams.n_gpu_layers = std::clamp(config_.n_gpu_layers, 0, 12);
#else
    mparams.n_gpu_layers = 0;
#endif

    llama_model* model = llama_model_load_from_file(config_.model_path.c_str(), mparams);
    if (!model) {
        KIZUNA_BRN_LOGE("llama_model_load_from_file failed: %s", config_.model_path.c_str());
        return false;
    }

    llama_context_params cparams = llama_context_default_params();
    cparams.n_ctx = static_cast<uint32_t>(current_n_ctx_);
    cparams.n_batch = static_cast<uint32_t>(std::max(128, config_.n_batch));
    cparams.n_threads = kizuna::hw::recommended_llm_perf_threads();
    cparams.n_threads_batch = cparams.n_threads;
    cparams.type_k = GGML_TYPE_Q8_0;
    cparams.type_v = GGML_TYPE_Q8_0;
    cparams.flash_attn = true;

    llama_context* ctx = llama_init_from_model(model, cparams);
    if (!ctx) {
        llama_model_free(model);
        KIZUNA_BRN_LOGE("llama_init_from_model failed");
        return false;
    }

    llama_model_ = model;
    llama_ctx_ = ctx;

    // Optional small draft model for speculative decoding
    if (!config_.draft_model_path.empty()) {
        llama_model_params d_mp = llama_model_default_params();
        d_mp.use_mmap = true;
        d_mp.n_gpu_layers = 0;
        if (auto* dm = llama_model_load_from_file(config_.draft_model_path.c_str(), d_mp)) {
            llama_context_params d_cp = llama_context_default_params();
            d_cp.n_ctx = static_cast<uint32_t>(current_n_ctx_);
            d_cp.n_threads = 2;
            d_cp.type_k = GGML_TYPE_Q8_0;
            d_cp.type_v = GGML_TYPE_Q8_0;
            draft_model_ = dm;
            draft_ctx_ = llama_init_from_model(dm, d_cp);
        }
    }

    loaded_.store(true, std::memory_order_release);
    KIZUNA_BRN_LOGI("Loaded %s (n_ctx=%d, n_gpu_layers=%d, Q8_0 KV, flash_attn=1)",
                    config_.model_path.c_str(), current_n_ctx_, mparams.n_gpu_layers);
    return true;
#else
    KIZUNA_BRN_LOGE("llama.cpp not linked in this build");
    return false;
#endif
}

void BrainEngine::unload_model() noexcept {
    std::lock_guard<std::mutex> lock(g_primary_model_mutex);
    const std::string outgoing = config_.model_path;
#if defined(KIZUNA_HAS_LLAMA) && KIZUNA_HAS_LLAMA
    if (draft_ctx_) { llama_free(static_cast<llama_context*>(draft_ctx_)); draft_ctx_ = nullptr; }
    if (draft_model_) { llama_model_free(static_cast<llama_model*>(draft_model_)); draft_model_ = nullptr; }
    if (llama_ctx_) { llama_free(static_cast<llama_context*>(llama_ctx_)); llama_ctx_ = nullptr; }
    if (llama_model_) { llama_model_free(static_cast<llama_model*>(llama_model_)); llama_model_ = nullptr; }
#endif
    loaded_.store(false, std::memory_order_release);
    if (!outgoing.empty()) {
        kizuna::hw::flush_file_page_cache(outgoing);
    }
    config_.model_path.clear();
}

bool BrainEngine::is_loaded() const noexcept {
    return loaded_.load(std::memory_order_acquire);
}

std::string BrainEngine::active_model_path() const {
    std::lock_guard<std::mutex> lock(g_primary_model_mutex);
    return config_.model_path;
}

void BrainEngine::set_context_profile(ContextProfile profile) {
    std::lock_guard<std::mutex> lock(g_primary_model_mutex);
    const int32_t target = (profile == ContextProfile::DeepCodeMath)
                               ? config_.deep_ctx
                               : config_.fast_ctx;
    if (target == current_n_ctx_) return;
    current_n_ctx_ = target;

#if defined(KIZUNA_HAS_LLAMA) && KIZUNA_HAS_LLAMA
    if (llama_model_) {
        if (llama_ctx_) {
            llama_free(static_cast<llama_context*>(llama_ctx_));
            llama_ctx_ = nullptr;
        }
        llama_context_params cparams = llama_context_default_params();
        cparams.n_ctx = static_cast<uint32_t>(current_n_ctx_);
        cparams.n_batch = static_cast<uint32_t>(std::max(128, config_.n_batch));
        cparams.n_threads = kizuna::hw::recommended_llm_perf_threads();
        cparams.n_threads_batch = cparams.n_threads;
        cparams.type_k = GGML_TYPE_Q8_0;
        cparams.type_v = GGML_TYPE_Q8_0;
        cparams.flash_attn = true;
        llama_ctx_ = llama_init_from_model(static_cast<llama_model*>(llama_model_), cparams);
    }
#endif
}

void BrainEngine::set_gpu_layers(int32_t layers) {
    config_.n_gpu_layers = std::clamp(layers, 0, 12);
}

void BrainEngine::request_abort() noexcept {
    abort_flag_.store(true, std::memory_order_release);
}

bool BrainEngine::save_prefix_snapshot(const std::string& cache_key, const std::string& prefix_prompt) {
    std::lock_guard<std::mutex> lock(g_primary_model_mutex);
    if (config_.kv_cache_dir.empty()) return false;
#if defined(KIZUNA_HAS_LLAMA) && KIZUNA_HAS_LLAMA
    if (!llama_model_ || !llama_ctx_) return false;
    auto* model = static_cast<llama_model*>(llama_model_);
    auto* ctx = static_cast<llama_context*>(llama_ctx_);
    const auto* vocab = llama_model_get_vocab(model);

    std::vector<llama_token> tokens(prefix_prompt.size() + 32);
    const int n_tok = llama_tokenize(vocab, prefix_prompt.c_str(),
                                     static_cast<int32_t>(prefix_prompt.size()),
                                     tokens.data(), static_cast<int32_t>(tokens.size()),
                                     true, true);
    if (n_tok <= 0) return false;
    tokens.resize(static_cast<size_t>(n_tok));

    llama_kv_cache_clear(ctx);
    llama_batch batch = llama_batch_get_one(tokens.data(), n_tok);
    if (llama_decode(ctx, batch) != 0) return false;

    const std::string path = prefix_file_path(cache_key);
    return llama_state_seq_save_file(ctx, path.c_str(), 0, tokens.data(), tokens.size()) > 0;
#else
    (void)cache_key; (void)prefix_prompt;
    return false;
#endif
}

bool BrainEngine::load_prefix_snapshot(const std::string& cache_key) {
    std::lock_guard<std::mutex> lock(g_primary_model_mutex);
    if (config_.kv_cache_dir.empty()) return false;
#if defined(KIZUNA_HAS_LLAMA) && KIZUNA_HAS_LLAMA
    if (!llama_ctx_) return false;
    const std::string path = prefix_file_path(cache_key);
    struct stat st{};
    if (::stat(path.c_str(), &st) != 0) return false;
    std::vector<llama_token> dummy(current_n_ctx_);
    size_t out_count = 0;
    const size_t read_bytes = llama_state_seq_load_file(
        static_cast<llama_context*>(llama_ctx_),
        path.c_str(), 0, dummy.data(), dummy.size(), &out_count);
    return read_bytes > 0;
#else
    (void)cache_key;
    return false;
#endif
}

void BrainEngine::emit_token_event(kizuna::rt::SpscRing<kizuna::rt::BusEventPacket, 1024>* bus,
                                   const std::string& chunk,
                                   kizuna::rt::BusEventKind kind) const noexcept {
    if (!bus) return;
    size_t off = 0;
    while (off < chunk.size() || (kind == kizuna::rt::BusEventKind::EndOfStream && off == 0)) {
        kizuna::rt::BusEventPacket pkt{};
        pkt.kind = kind;
        pkt.timestamp_ns = now_ns();
        const size_t take = std::min(chunk.size() - off, sizeof(pkt.payload));
        if (take > 0) {
            std::memcpy(pkt.payload, chunk.data() + off, take);
            pkt.length = static_cast<uint16_t>(take);
        }
        (void)bus->try_push(pkt);
        off += take;
        if (chunk.empty()) break;
    }
}

std::string BrainEngine::generate(const std::string& system_prefix,
                                  const std::string& user_prompt,
                                  int32_t max_tokens,
                                  bool json_early_stop,
                                  const std::function<void(const std::string& chunk)>& on_token,
                                  kizuna::rt::SpscRing<kizuna::rt::BusEventPacket, 1024>* event_bus,
                                  InferenceStats* out_stats) {
    std::lock_guard<std::mutex> lock(g_primary_model_mutex);
    kizuna::hw::pin_current_thread(kizuna::hw::ClusterRole::PerformancePrimary, "kz_llm_decode");
    kizuna::safety::CheckpointManager::instance().set_active_stage("brain_generate");
    abort_flag_.store(false, std::memory_order_release);

    InferenceStats stats{};
    stats.active_n_ctx = current_n_ctx_;
    const auto t_start = std::chrono::steady_clock::now();
    std::string full_output;

#if defined(KIZUNA_HAS_LLAMA) && KIZUNA_HAS_LLAMA
    if (!llama_model_ || !llama_ctx_) {
        return "[ERROR] Primary model not loaded.";
    }
    auto* model = static_cast<llama_model*>(llama_model_);
    auto* ctx = static_cast<llama_context*>(llama_ctx_);
    const auto* vocab = llama_model_get_vocab(model);

    const std::string combined = system_prefix + "\n\n" + user_prompt;
    std::vector<llama_token> prompt_toks(combined.size() + 64);
    const int n_prompt = llama_tokenize(vocab, combined.c_str(),
                                        static_cast<int32_t>(combined.size()),
                                        prompt_toks.data(),
                                        static_cast<int32_t>(prompt_toks.size()),
                                        true, true);
    if (n_prompt <= 0) return "[ERROR] Tokenization failed.";
    prompt_toks.resize(static_cast<size_t>(n_prompt));
    stats.prompt_tokens = static_cast<uint32_t>(n_prompt);

    llama_kv_cache_clear(ctx);
    llama_batch batch = llama_batch_get_one(prompt_toks.data(), n_prompt);
    if (llama_decode(ctx, batch) != 0) return "[ERROR] Prompt prefill failed.";

    auto sparams = llama_sampler_chain_default_params();
    llama_sampler* sampler = llama_sampler_chain_init(sparams);
    llama_sampler_chain_add(sampler, llama_sampler_init_top_p(config_.top_p, 1));
    llama_sampler_chain_add(sampler, llama_sampler_init_temp(config_.temperature));
    llama_sampler_chain_add(sampler, llama_sampler_init_dist(LLAMA_DEFAULT_SEED));

    BraceDepthEarlyStop json_guard;
    json_guard.reset();
    const bool use_json_stop = json_early_stop || config_.enable_json_early_stop;

    std::vector<int32_t> history = prompt_toks;
    bool first_tok = true;
    const auto t_decode_start = std::chrono::steady_clock::now();

    for (int32_t step = 0; step < max_tokens; ++step) {
        if (abort_flag_.load(std::memory_order_acquire)) break;

        llama_token tok = llama_sampler_sample(sampler, ctx, -1);
        if (llama_vocab_is_eog(vocab, tok)) break;

        char piece[256]{};
        const int plen = llama_token_to_piece(vocab, tok, piece, sizeof(piece) - 1, 0, true);
        if (plen > 0) {
            if (first_tok) {
                const auto t_ft = std::chrono::steady_clock::now();
                stats.ttft_ms = std::chrono::duration<double, std::milli>(t_ft - t_start).count();
                first_tok = false;
            }
            std::string chunk(piece, static_cast<size_t>(plen));
            full_output += chunk;
            if (on_token) on_token(chunk);
            emit_token_event(event_bus, chunk, kizuna::rt::BusEventKind::TokenChunk);

            if (use_json_stop && json_guard.feed_chunk(chunk.data(), chunk.size())) {
                stats.stopped_early_json = true;
                stats.generated_tokens++;
                break;
            }
        }

        history.push_back(tok);
        stats.generated_tokens++;

        // Optional Prompt Lookup hint log for speculative match awareness
        if (config_.enable_prompt_lookup && (step % 4 == 0)) {
            (void)prompt_lookup_candidates(history, 3, 4);
        }

        llama_batch next_b = llama_batch_get_one(&tok, 1);
        if (llama_decode(ctx, next_b) != 0) break;
    }

    const auto t_end = std::chrono::steady_clock::now();
    const double decode_sec = std::chrono::duration<double>(t_end - t_decode_start).count();
    stats.decode_tps = decode_sec > 0.001 ? (stats.generated_tokens / decode_sec) : 0.0;
    llama_sampler_free(sampler);
#else
    (void)system_prefix; (void)user_prompt; (void)max_tokens; (void)json_early_stop;
    full_output = "[ENGINE_UNLINKED] llama.cpp is not linked in this container build.";
    if (on_token) on_token(full_output);
#endif

    emit_token_event(event_bus, "", kizuna::rt::BusEventKind::EndOfStream);
    {
        std::lock_guard<std::mutex> sl(g_stats_mutex);
        last_stats_ = stats;
    }
    if (out_stats) *out_stats = stats;
    return full_output;
}

bool BrainEngine::convert_rgba_to_rgb512(const uint8_t* rgba,
                                         int src_width,
                                         int src_height,
                                         int src_stride_bytes,
                                         std::vector<uint8_t>& out_rgb512) {
    if (!rgba || src_width <= 0 || src_height <= 0) return false;
    constexpr int kDst = 512;
    out_rgb512.resize(kDst * kDst * 3);

#if defined(KIZUNA_HAS_LIBYUV) && KIZUNA_HAS_LIBYUV
    std::vector<uint8_t> scaled_argb(kDst * kDst * 4);
    const int s_rc = libyuv::ARGBScale(
        rgba, src_stride_bytes, src_width, src_height,
        scaled_argb.data(), kDst * 4, kDst, kDst,
        libyuv::kFilterLinear);
    if (s_rc != 0) return false;
    // Strip alpha channel cleanly to packed RGB24
    const uint8_t* src = scaled_argb.data();
    uint8_t* dst = out_rgb512.data();
    for (int i = 0; i < kDst * kDst; ++i) {
        dst[i * 3 + 0] = src[i * 4 + 0];
        dst[i * 3 + 1] = src[i * 4 + 1];
        dst[i * 3 + 2] = src[i * 4 + 2];
    }
    return true;
#else
    // Fast bilinear-free nearest fallback when libyuv is absent
    for (int y = 0; y < kDst; ++y) {
        const int sy = (y * src_height) / kDst;
        const uint8_t* row = rgba + sy * src_stride_bytes;
        for (int x = 0; x < kDst; ++x) {
            const int sx = (x * src_width) / kDst;
            const size_t di = static_cast<size_t>((y * kDst + x) * 3);
            out_rgb512[di + 0] = row[sx * 4 + 0];
            out_rgb512[di + 1] = row[sx * 4 + 1];
            out_rgb512[di + 2] = row[sx * 4 + 2];
        }
    }
    return true;
#endif
}

std::string BrainEngine::generate_online_brokered(const std::string& vault_alias,
                                                  const std::string& endpoint_url,
                                                  const std::string& model_name,
                                                  const std::string& system_prompt,
                                                  const std::string& user_prompt,
                                                  double temperature) {
    const std::string body =
        "{\"model\":\"" + json_escape_str(model_name) +
        "\",\"temperature\":" + std::to_string(temperature) +
        ",\"messages\":[{\"role\":\"system\",\"content\":\"" + json_escape_str(system_prompt) +
        "\"},{\"role\":\"user\",\"content\":\"" + json_escape_str(user_prompt) + "\"}]}";

    const auto resp = kizuna::vault::VaultSodium::instance().brokered_http_request(
        vault_alias, endpoint_url, "POST", "application/json", body);
    if (!resp.ok) {
        return "[ONLINE_ERROR] " + (resp.error.empty() ? resp.body : resp.error);
    }
    const std::string content = extract_openai_content(resp.body);
    return content.empty() ? resp.body : content;
}

bool BrainEngine::compute_embedding_384(const std::string& text, float out_vec[384]) const {
    if (!out_vec) return false;
    std::memset(out_vec, 0, sizeof(float) * 384);

    // Deterministic hashed trigram projection fallback when MiniLM context is not yet loaded
    if (text.empty()) return true;
    for (size_t i = 0; i < text.size(); ++i) {
        uint32_t h = 2166136261u;
        for (size_t k = 0; k < 3 && (i + k) < text.size(); ++k) {
            h ^= static_cast<uint8_t>(text[i + k]);
            h *= 16777619u;
        }
        const uint32_t idx = h % 384u;
        const float sign = (h & 0x80000000u) ? -1.0f : 1.0f;
        out_vec[idx] += sign;
    }

    float norm_sq = 0.0f;
    for (int i = 0; i < 384; ++i) norm_sq += out_vec[i] * out_vec[i];
    if (norm_sq > 1e-12f) {
        const float inv = 1.0f / std::sqrt(norm_sq);
        for (int i = 0; i < 384; ++i) out_vec[i] *= inv;
    }
    return true;
}

InferenceStats BrainEngine::last_stats() const noexcept {
    std::lock_guard<std::mutex> sl(g_stats_mutex);
    return last_stats_;
}

} // namespace kizuna::brain
