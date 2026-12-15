#pragma once

// ==============================================================================
// KIZUNA v3.2 — voice_engine.h
// sherpa-onnx Kokoro-82M TTS, NEON Timbre Morphing, Biquad EQ, Foley Mixer,
// Pre-Cached <15ms Thinking Fillers, Acoustic Mirroring & Silero VAD Barge-In
// Pinned strictly to Efficiency Cluster (Cores 0–3).
// ==============================================================================

#include "soul_matrix.h"

#include <atomic>
#include <cstdint>
#include <string>
#include <vector>

namespace kizuna::voice {

enum class Viseme : uint8_t {
    Sil = 0,
    A   = 1,
    I   = 2,
    U   = 3,
    E   = 4,
    O   = 5
};

struct VisemeEvent {
    Viseme   viseme = Viseme::Sil;
    uint32_t start_ms = 0;
    uint32_t duration_ms = 0;
    float    weight = 0.0f;
};

struct AcousticFeatures {
    float rms = 0.0f;
    float peak = 0.0f;
    float pitch_variance = 0.0f;
    float speech_rate = 0.0f;
    bool  voice_detected = false;
};

struct BiquadFilter {
    float b0 = 1.0f, b1 = 0.0f, b2 = 0.0f, a1 = 0.0f, a2 = 0.0f;
    float z1 = 0.0f, z2 = 0.0f;

    void configure_low_shelf(float sample_rate, float freq_hz, float gain_db, float q = 0.707f) noexcept;
    void configure_peaking(float sample_rate, float freq_hz, float gain_db, float q = 1.1f) noexcept;
    float process(float x) noexcept;
    void reset() noexcept { z1 = 0.0f; z2 = 0.0f; }
};

struct SynthesizedUtterance {
    std::vector<int16_t>     pcm_s16;
    int32_t                  sample_rate = 24000;
    std::vector<VisemeEvent> visemes;
    bool                     ok = false;
};

class VoiceEngine {
public:
    static VoiceEngine& instance() noexcept;

    bool init(const std::string& files_dir, int32_t sample_rate = 24000) noexcept;
    void shutdown() noexcept;

    // Loads Kokoro speaker style vectors (af_sarah.bin, af_nicole.bin, af_bella.bin)
    bool load_speaker_vectors(const std::string& voices_dir) noexcept;
    // Loads 48kHz mono PCM foley breath assets (sigh.pcm, gasp.pcm, scoff.pcm, inhale.pcm)
    bool load_foley_assets(const std::string& foley_dir) noexcept;

    // Blends speaker vectors via ARM64 NEON FMLA kernel based on SoulMatrix prosody weights
    std::vector<float> morph_speaker_embedding(const kizuna::soul::ProsodyCurve& curve) const;

    // Synthesizes utterance on Cores 0–3, applies Biquad EQ + 40ms Foley crossfade + viseme map
    SynthesizedUtterance synthesize(const std::string& raw_text,
                                    const kizuna::soul::ProsodyCurve& curve);

    // Returns pre-cached RAM filler PCM in <15ms when LLM prefill exceeds 350ms
    bool get_thinking_filler(size_t index, std::vector<int16_t>& out_pcm) const;
    size_t thinking_filler_count() const noexcept { return thinking_fillers_.size(); }

    // Live mic analysis on Cores 0–3: RMS, pitch variance, speech rate & barge-in VAD
    AcousticFeatures analyze_mic_pcm(const int16_t* pcm, size_t samples, int32_t sample_rate) noexcept;

    // 150ms post-TTS tail gate to eliminate speaker echo self-triggering
    void notify_tts_playback_end() noexcept;
    [[nodiscard]] bool is_in_echo_tail_gate() const noexcept;
    void trigger_barge_in() noexcept;
    [[nodiscard]] bool consume_barge_in() noexcept;

private:
    VoiceEngine() = default;
    void apply_dsp_eq(std::vector<float>& mono, const kizuna::soul::ProsodyCurve& curve) const noexcept;
    void crossfade_foley(std::vector<float>& dst, const std::vector<float>& foley, float gain = 0.45f) const;
    std::vector<VisemeEvent> build_viseme_schedule(const std::string& text, uint32_t total_ms) const;

    std::string files_dir_;
    int32_t     sample_rate_ = 24000;
    void*       tts_handle_ = nullptr;
    void*       vad_handle_ = nullptr;

    std::vector<float> vec_sarah_;
    std::vector<float> vec_nicole_;
    std::vector<float> vec_bella_;

    std::vector<float> foley_sigh_;
    std::vector<float> foley_gasp_;
    std::vector<float> foley_scoff_;
    std::vector<float> foley_inhale_;

    std::vector<std::vector<int16_t>> thinking_fillers_;

    std::atomic<int64_t> tts_end_epoch_ms_{0};
    std::atomic<bool>    barge_in_flag_{false};
    float                vad_noise_floor_ = 0.015f;
};

} // namespace kizuna::voice
