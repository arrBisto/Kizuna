#pragma once

// ==============================================================================
// KIZUNA v3.2 — brain_engine.h
// Primary Hybrid Inference Engine (Cores 4–7 Pinned + Adreno 660 Vulkan Prefill)
// Features:
//   - Single-active primary model mutex + zero-copy mmap + POSIX_FADV_DONTNEED
//   - Q8_0 KV cache + flash_attn + adaptive n_ctx (2048 fast <-> 6144 deep)
//   - <60ms KV Prefix Snapshot caching on UFS 3.1
//   - Prompt Lookup N-gram speculation + optional draft model speculation
//   - Brace-Depth JSON Early-Stop Sampler for structured tool calls
//   - Zero-copy AndroidBitmap/RGBA -> 512x512 RGB vision resize via libyuv
//   - Online API fallback routed exclusively through VaultSodium brokered proxy
// ==============================================================================

#include "spsc_ring.h"

#include <atomic>
#include <cstdint>
#include <functional>
#include <string>
#include <vector>

namespace kizuna::brain {

enum class ContextProfile : uint8_t {
    FastVoiceAvatar = 0, // n_ctx = 2048 (35–45+ t/s)
    DeepCodeMath    = 1  // n_ctx = 6144 (Swarm / Math / Code / Transpile)
};

struct BrainConfig {
    std::string model_path;
    std::string draft_model_path;   // Optional Qwen2.5-0.5B draft speculation
    std::string mmproj_path;        // Optional Gemma-4-E4B vision projector
    std::string kv_cache_dir;       // UFS 3.1 prefix snapshot folder
    int32_t     n_gpu_layers = 8;   // 0..12 Adreno 660 Vulkan prefill layers
    int32_t     n_batch = 512;
    int32_t     fast_ctx = 2048;
    int32_t     deep_ctx = 6144;
    float       temperature = 0.85f;
    float       top_p = 0.92f;
    bool        enable_prompt_lookup = true;
    bool        enable_json_early_stop = false;
};

struct InferenceStats {
    double   ttft_ms = 0.0;
    double   decode_tps = 0.0;
    uint32_t prompt_tokens = 0;
    uint32_t generated_tokens = 0;
    int32_t  active_n_ctx = 2048;
    bool     prefix_cache_hit = false;
    bool     stopped_early_json = false;
};

// Tracks { / } nesting depth while respecting quoted JSON strings and escapes.
class BraceDepthEarlyStop {
public:
    void reset() noexcept {
        depth_ = 0;
        seen_open_ = false;
        in_string_ = false;
        escaped_ = false;
    }

    // Returns true the exact character depth drops back to 0 after seeing '{'
    bool feed_chunk(const char* text, size_t len) noexcept {
        for (size_t i = 0; i < len; ++i) {
            const char c = text[i];
            if (in_string_) {
                if (escaped_) {
                    escaped_ = false;
                } else if (c == '\\') {
                    escaped_ = true;
                } else if (c == '"') {
                    in_string_ = false;
                }
                continue;
            }
            if (c == '"') {
                in_string_ = true;
            } else if (c == '{') {
                ++depth_;
                seen_open_ = true;
            } else if (c == '}' && seen_open_) {
                --depth_;
                if (depth_ == 0) {
                    return true;
                }
            }
        }
        return false;
    }

private:
    int  depth_ = 0;
    bool seen_open_ = false;
    bool in_string_ = false;
    bool escaped_ = false;
};

class BrainEngine {
public:
    static BrainEngine& instance() noexcept;

    // Loads or swaps the single active primary model under mutex.
    // Outgoing model is unmapped and flushed with POSIX_FADV_DONTNEED.
    bool load_model(const BrainConfig& cfg);
    void unload_model() noexcept;
    [[nodiscard]] bool is_loaded() const noexcept;
    [[nodiscard]] std::string active_model_path() const;

    void set_context_profile(ContextProfile profile);
    void set_gpu_layers(int32_t layers);
    void request_abort() noexcept;

    // Saves/restores KV prefix state (System Prompt + Soul Matrix + Core Bond) on UFS 3.1
    bool save_prefix_snapshot(const std::string& cache_key, const std::string& prefix_prompt);
    bool load_prefix_snapshot(const std::string& cache_key);

    // Primary generation entry point (runs strictly pinned to Cores 4–7).
    // Streams chunks to callback and/or optional lock-free SPSC token bus.
    std::string generate(const std::string& system_prefix,
                         const std::string& user_prompt,
                         int32_t max_tokens,
                         bool json_early_stop,
                         const std::function<void(const std::string& chunk)>& on_token,
                         kizuna::rt::SpscRing<kizuna::rt::BusEventPacket, 1024>* event_bus = nullptr,
                         InferenceStats* out_stats = nullptr);

    // Zero-copy RGBA_8888 -> 512x512 RGB conversion via libyuv (<3ms on Snapdragon 888+)
    static bool convert_rgba_to_rgb512(const uint8_t* rgba,
                                       int src_width,
                                       int src_height,
                                       int src_stride_bytes,
                                       std::vector<uint8_t>& out_rgb512);

    // Routes an online chat completion through VaultSodium::brokered_http_request
    std::string generate_online_brokered(const std::string& vault_alias,
                                         const std::string& endpoint_url,
                                         const std::string& model_name,
                                         const std::string& system_prompt,
                                         const std::string& user_prompt,
                                         double temperature = 0.7);

    // Computes normalized embeddings on Cores 0–3 via MiniLM or deterministic fallback
    bool compute_embedding_384(const std::string& text, float out_vec[384]) const;

    InferenceStats last_stats() const noexcept;

private:
    BrainEngine() = default;
    ~BrainEngine();

    std::string prefix_file_path(const std::string& cache_key) const;
    void emit_token_event(kizuna::rt::SpscRing<kizuna::rt::BusEventPacket, 1024>* bus,
                          const std::string& chunk,
                          kizuna::rt::BusEventKind kind) const noexcept;

    BrainConfig config_{};
    void*       llama_model_ = nullptr;
    void*       llama_ctx_ = nullptr;
    void*       draft_model_ = nullptr;
    void*       draft_ctx_ = nullptr;
    int32_t     current_n_ctx_ = 2048;
    std::atomic<bool> abort_flag_{false};
    std::atomic<bool> loaded_{false};
    InferenceStats    last_stats_{};
};

} // namespace kizuna::brain
