// ==============================================================================
// KIZUNA v3.2 — voice_engine.cpp
// sherpa-onnx Kokoro-82M TTS, NEON Timbre Morphing, Biquad EQ & Foley Mixer
// ==============================================================================

#include "voice_engine.h"
#include "core_pinning.h"

#include <algorithm>
#include <chrono>
#include <cmath>
#include <cstdio>
#include <cstring>
#include <fcntl.h>
#include <mutex>
#include <sys/stat.h>
#include <unistd.h>

#if defined(__aarch64__)
extern "C" void kizuna_blend_vec_f32(float* dst, const float* src, float weight, size_t n);
#else
static void kizuna_blend_vec_f32(float* dst, const float* src, float weight, size_t n) {
    for (size_t i = 0; i < n; ++i) dst[i] += weight * src[i];
}
#endif

#if defined(KIZUNA_HAS_SHERPA_ONNX) && KIZUNA_HAS_SHERPA_ONNX
#include "sherpa-onnx/c-api/c-api.h"
#endif

namespace kizuna::voice {

namespace {

constexpr float kPi = 3.14159265358979323846f;
std::mutex g_voice_mutex;

int64_t epoch_ms() noexcept {
    return std::chrono::duration_cast<std::chrono::milliseconds>(
        std::chrono::steady_clock::now().time_since_epoch()).count();
}

std::vector<float> load_binary_floats(const std::string& path) {
    const int fd = ::open(path.c_str(), O_RDONLY | O_CLOEXEC);
    if (fd < 0) return {};
    struct stat st{};
    if (::fstat(fd, &st) != 0 || st.st_size <= 0) {
        ::close(fd);
        return {};
    }
    const size_t count = static_cast<size_t>(st.st_size) / sizeof(float);
    std::vector<float> out(count);
    size_t read_bytes = 0;
    const size_t target = count * sizeof(float);
    auto* dst = reinterpret_cast<uint8_t*>(out.data());
    while (read_bytes < target) {
        const ssize_t r = ::read(fd, dst + read_bytes, target - read_bytes);
        if (r <= 0) break;
        read_bytes += static_cast<size_t>(r);
    }
    ::close(fd);
    return out;
}

std::vector<float> load_pcm_s16_to_float(const std::string& path) {
    const int fd = ::open(path.c_str(), O_RDONLY | O_CLOEXEC);
    if (fd < 0) return {};
    struct stat st{};
    if (::fstat(fd, &st) != 0 || st.st_size <= 0) {
        ::close(fd);
        return {};
    }
    const size_t samples = static_cast<size_t>(st.st_size) / sizeof(int16_t);
    std::vector<int16_t> raw(samples);
    size_t read_bytes = 0;
    const size_t target = samples * sizeof(int16_t);
    auto* dst = reinterpret_cast<uint8_t*>(raw.data());
    while (read_bytes < target) {
        const ssize_t r = ::read(fd, dst + read_bytes, target - read_bytes);
        if (r <= 0) break;
        read_bytes += static_cast<size_t>(r);
    }
    ::close(fd);

    std::vector<float> out(samples);
    for (size_t i = 0; i < samples; ++i) {
        out[i] = static_cast<float>(raw[i]) / 32768.0f;
    }
    return out;
}

std::string strip_vocal_tags(const std::string& text, bool& want_sigh, bool& want_gasp, bool& want_scoff) {
    want_sigh = (text.find("[SIGH]") != std::string::npos);
    want_gasp = (text.find("[GASP]") != std::string::npos);
    want_scoff = (text.find("[SCOFF]") != std::string::npos || text.find("[GROAN]") != std::string::npos);

    std::string out;
    out.reserve(text.size());
    bool in_bracket = false;
    for (char c : text) {
        if (c == '[') { in_bracket = true; continue; }
        if (c == ']') { in_bracket = false; continue; }
        if (!in_bracket) out.push_back(c);
    }
    return out;
}

} // namespace

void BiquadFilter::configure_low_shelf(float sample_rate, float freq_hz, float gain_db, float q) noexcept {
    const float a = std::pow(10.0f, gain_db / 40.0f);
    const float w0 = 2.0f * kPi * freq_hz / sample_rate;
    const float cos_w0 = std::cos(w0);
    const float sin_w0 = std::sin(w0);
    const float alpha = sin_w0 / (2.0f * q);
    const float two_sqrt_a_alpha = 2.0f * std::sqrt(a) * alpha;

    const float b0r = a * ((a + 1.0f) - (a - 1.0f) * cos_w0 + two_sqrt_a_alpha);
    const float b1r = 2.0f * a * ((a - 1.0f) - (a + 1.0f) * cos_w0);
    const float b2r = a * ((a + 1.0f) - (a - 1.0f) * cos_w0 - two_sqrt_a_alpha);
    const float a0r = (a + 1.0f) + (a - 1.0f) * cos_w0 + two_sqrt_a_alpha;
    const float a1r = -2.0f * ((a - 1.0f) + (a + 1.0f) * cos_w0);
    const float a2r = (a + 1.0f) + (a - 1.0f) * cos_w0 - two_sqrt_a_alpha;

    b0 = b0r / a0r; b1 = b1r / a0r; b2 = b2r / a0r;
    a1 = a1r / a0r; a2 = a2r / a0r;
}

void BiquadFilter::configure_peaking(float sample_rate, float freq_hz, float gain_db, float q) noexcept {
    const float a = std::pow(10.0f, gain_db / 40.0f);
    const float w0 = 2.0f * kPi * freq_hz / sample_rate;
    const float cos_w0 = std::cos(w0);
    const float sin_w0 = std::sin(w0);
    const float alpha = sin_w0 / (2.0f * q);

    const float b0r = 1.0f + alpha * a;
    const float b1r = -2.0f * cos_w0;
    const float b2r = 1.0f - alpha * a;
    const float a0r = 1.0f + alpha / a;
    const float a1r = -2.0f * cos_w0;
    const float a2r = 1.0f - alpha / a;

    b0 = b0r / a0r; b1 = b1r / a0r; b2 = b2r / a0r;
    a1 = a1r / a0r; a2 = a2r / a0r;
}

float BiquadFilter::process(float x) noexcept {
    const float y = b0 * x + z1;
    z1 = b1 * x - a1 * y + z2;
    z2 = b2 * x - a2 * y;
    return y;
}

VoiceEngine& VoiceEngine::instance() noexcept {
    static VoiceEngine inst;
    return inst;
}

bool VoiceEngine::init(const std::string& files_dir, int32_t sample_rate) noexcept {
    std::lock_guard<std::mutex> lock(g_voice_mutex);
    files_dir_ = files_dir;
    sample_rate_ = sample_rate > 0 ? sample_rate : 24000;

    load_speaker_vectors(files_dir_ + "/voices");
    load_foley_assets(files_dir_ + "/foley_pcm");

    // Pre-generate 15 ultra-short (<220ms) soft breath/acknowledgment tone-envelopes in RAM
    // so thinking fillers fire in <15ms whenever LLM prefill exceeds 350ms.
    thinking_fillers_.clear();
    thinking_fillers_.reserve(15);
    for (int i = 0; i < 15; ++i) {
        const size_t n = static_cast<size_t>(sample_rate_ * (0.14f + 0.01f * (i % 5)));
        std::vector<int16_t> pcm(n, 0);
        const float base_hz = 215.0f + static_cast<float>(i % 5) * 14.0f;
        for (size_t s = 0; s < n; ++s) {
            const float t = static_cast<float>(s) / static_cast<float>(sample_rate_);
            const float env = std::sin(kPi * static_cast<float>(s) / static_cast<float>(n));
            const float tone = std::sin(2.0f * kPi * base_hz * t) * 0.14f * env * env;
            pcm[s] = static_cast<int16_t>(std::clamp(tone, -1.0f, 1.0f) * 32767.0f);
        }
        thinking_fillers_.push_back(std::move(pcm));
    }
    return true;
}

void VoiceEngine::shutdown() noexcept {
    std::lock_guard<std::mutex> lock(g_voice_mutex);
#if defined(KIZUNA_HAS_SHERPA_ONNX) && KIZUNA_HAS_SHERPA_ONNX
    if (tts_handle_) {
        SherpaOnnxDestroyOfflineTts(static_cast<const SherpaOnnxOfflineTts*>(tts_handle_));
        tts_handle_ = nullptr;
    }
    if (vad_handle_) {
        SherpaOnnxDestroyVoiceActivityDetector(static_cast<const SherpaOnnxVoiceActivityDetector*>(vad_handle_));
        vad_handle_ = nullptr;
    }
#endif
}

bool VoiceEngine::load_speaker_vectors(const std::string& voices_dir) noexcept {
    vec_sarah_  = load_binary_floats(voices_dir + "/af_sarah.bin");
    vec_nicole_ = load_binary_floats(voices_dir + "/af_nicole.bin");
    vec_bella_  = load_binary_floats(voices_dir + "/af_bella.bin");
    return !vec_sarah_.empty() || !vec_nicole_.empty() || !vec_bella_.empty();
}

bool VoiceEngine::load_foley_assets(const std::string& foley_dir) noexcept {
    foley_sigh_   = load_pcm_s16_to_float(foley_dir + "/sigh.pcm");
    foley_gasp_   = load_pcm_s16_to_float(foley_dir + "/gasp.pcm");
    foley_scoff_  = load_pcm_s16_to_float(foley_dir + "/scoff.pcm");
    foley_inhale_ = load_pcm_s16_to_float(foley_dir + "/inhale.pcm");
    return true;
}

std::vector<float> VoiceEngine::morph_speaker_embedding(const kizuna::soul::ProsodyCurve& curve) const {
    const size_t dim = std::max({vec_sarah_.size(), vec_nicole_.size(), vec_bella_.size()});
    if (dim == 0) return {};

    std::vector<float> blended(dim, 0.0f);
    const float w_sum = curve.sarah_weight + curve.nicole_weight + curve.bella_weight;
    const float inv = w_sum > 1e-5f ? (1.0f / w_sum) : 1.0f;

    if (vec_sarah_.size() == dim) {
        kizuna_blend_vec_f32(blended.data(), vec_sarah_.data(), curve.sarah_weight * inv, dim);
    }
    if (vec_nicole_.size() == dim) {
        kizuna_blend_vec_f32(blended.data(), vec_nicole_.data(), curve.nicole_weight * inv, dim);
    }
    if (vec_bella_.size() == dim) {
        kizuna_blend_vec_f32(blended.data(), vec_bella_.data(), curve.bella_weight * inv, dim);
    }
    return blended;
}

void VoiceEngine::apply_dsp_eq(std::vector<float>& mono,
                               const kizuna::soul::ProsodyCurve& curve) const noexcept {
    BiquadFilter low_shelf;
    BiquadFilter presence;
    low_shelf.configure_low_shelf(static_cast<float>(sample_rate_), 180.0f, curve.warmth_eq_db);
    presence.configure_peaking(static_cast<float>(sample_rate_), 3400.0f, curve.presence_eq_db);

    for (float& s : mono) {
        float y = presence.process(low_shelf.process(s));
        // Soft saturation limiter prevents clipping on boosted chest warmth
        s = std::tanh(y);
    }
}

void VoiceEngine::crossfade_foley(std::vector<float>& dst,
                                  const std::vector<float>& foley,
                                  float gain) const {
    if (foley.empty()) return;
    const size_t xfade = std::min({static_cast<size_t>(sample_rate_ * 0.04f), foley.size(), dst.size()});
    std::vector<float> mixed;
    mixed.reserve(foley.size() + dst.size());
    for (size_t i = 0; i < foley.size(); ++i) {
        mixed.push_back(foley[i] * gain);
    }
    if (xfade > 0 && mixed.size() >= xfade && dst.size() >= xfade) {
        const size_t start = mixed.size() - xfade;
        for (size_t i = 0; i < xfade; ++i) {
            const float u = static_cast<float>(i) / static_cast<float>(xfade);
            const float fade_out = std::cos(u * kPi * 0.5f);
            const float fade_in  = std::sin(u * kPi * 0.5f);
            mixed[start + i] = mixed[start + i] * fade_out + dst[i] * fade_in;
        }
        mixed.insert(mixed.end(), dst.begin() + xfade, dst.end());
    } else {
        mixed.insert(mixed.end(), dst.begin(), dst.end());
    }
    dst.swap(mixed);
}

std::vector<VisemeEvent> VoiceEngine::build_viseme_schedule(const std::string& text,
                                                            uint32_t total_ms) const {
    std::vector<VisemeEvent> events;
    if (text.empty() || total_ms == 0) return events;

    const float ms_per_char = static_cast<float>(total_ms) / static_cast<float>(text.size());
    uint32_t cursor_ms = 0;
    for (char raw_c : text) {
        const char c = static_cast<char>(std::tolower(static_cast<unsigned char>(raw_c)));
        Viseme v = Viseme::Sil;
        float w = 0.0f;
        switch (c) {
            case 'a': v = Viseme::A; w = 0.85f; break;
            case 'i': case 'y': v = Viseme::I; w = 0.72f; break;
            case 'u': case 'w': v = Viseme::U; w = 0.70f; break;
            case 'e': v = Viseme::E; w = 0.68f; break;
            case 'o': v = Viseme::O; w = 0.80f; break;
            case ' ': case ',': case '.': v = Viseme::Sil; w = 0.0f; break;
            default:  v = Viseme::E; w = 0.35f; break;
        }
        const uint32_t dur = std::max(28u, static_cast<uint32_t>(ms_per_char));
        events.push_back(VisemeEvent{v, cursor_ms, dur, w});
        cursor_ms += dur;
        if (cursor_ms >= total_ms) break;
    }
    return events;
}

SynthesizedUtterance VoiceEngine::synthesize(const std::string& raw_text,
                                             const kizuna::soul::ProsodyCurve& curve) {
    kizuna::hw::pin_current_thread(kizuna::hw::ClusterRole::EfficiencyWorker, "kz_voice_tts");
    SynthesizedUtterance out{};
    out.sample_rate = sample_rate_;

    bool want_sigh = false, want_gasp = false, want_scoff = false;
    const std::string clean_text = strip_vocal_tags(raw_text, want_sigh, want_gasp, want_scoff);
    if (clean_text.empty()) return out;

    std::vector<float> float_audio;
    {
        std::lock_guard<std::mutex> lock(g_voice_mutex);
#if defined(KIZUNA_HAS_SHERPA_ONNX) && KIZUNA_HAS_SHERPA_ONNX
        if (tts_handle_) {
            const auto* gen = SherpaOnnxOfflineTtsGenerate(
                static_cast<const SherpaOnnxOfflineTts*>(tts_handle_),
                clean_text.c_str(), 0, curve.speed);
            if (gen && gen->samples && gen->n > 0) {
                out.sample_rate = gen->sample_rate;
                float_audio.assign(gen->samples, gen->samples + gen->n);
                SherpaOnnxDestroyOfflineTtsGeneratedAudio(gen);
            }
        }
#endif
    }

    if (float_audio.empty()) {
        // Return valid viseme timing schedule even when Kokoro model weights are not yet downloaded
        const uint32_t est_ms = static_cast<uint32_t>(std::max<size_t>(300, clean_text.size() * 55));
        out.visemes = build_viseme_schedule(clean_text, est_ms);
        out.ok = false;
        return out;
    }

    if (want_sigh && !foley_sigh_.empty())       crossfade_foley(float_audio, foley_sigh_, 0.42f);
    else if (want_gasp && !foley_gasp_.empty())  crossfade_foley(float_audio, foley_gasp_, 0.48f);
    else if (want_scoff && !foley_scoff_.empty()) crossfade_foley(float_audio, foley_scoff_, 0.45f);
    else if (!foley_inhale_.empty())             crossfade_foley(float_audio, foley_inhale_, 0.22f);

    apply_dsp_eq(float_audio, curve);

    out.pcm_s16.resize(float_audio.size());
    for (size_t i = 0; i < float_audio.size(); ++i) {
        out.pcm_s16[i] = static_cast<int16_t>(std::clamp(float_audio[i], -1.0f, 1.0f) * 32767.0f);
    }
    const uint32_t total_ms = static_cast<uint32_t>((float_audio.size() * 1000ull) / out.sample_rate);
    out.visemes = build_viseme_schedule(clean_text, total_ms);
    out.ok = true;
    return out;
}

bool VoiceEngine::get_thinking_filler(size_t index, std::vector<int16_t>& out_pcm) const {
    std::lock_guard<std::mutex> lock(g_voice_mutex);
    if (thinking_fillers_.empty()) return false;
    out_pcm = thinking_fillers_[index % thinking_fillers_.size()];
    return true;
}

AcousticFeatures VoiceEngine::analyze_mic_pcm(const int16_t* pcm,
                                              size_t samples,
                                              int32_t sample_rate) noexcept {
    AcousticFeatures f{};
    if (!pcm || samples == 0 || sample_rate <= 0) return f;

    double sum_sq = 0.0;
    float peak = 0.0f;
    size_t zero_crossings = 0;
    int16_t prev = pcm[0];

    for (size_t i = 0; i < samples; ++i) {
        const float v = static_cast<float>(pcm[i]) / 32768.0f;
        sum_sq += static_cast<double>(v) * static_cast<double>(v);
        const float av = std::fabs(v);
        if (av > peak) peak = av;
        if ((pcm[i] >= 0 && prev < 0) || (pcm[i] < 0 && prev >= 0)) {
            ++zero_crossings;
        }
        prev = pcm[i];
    }

    f.rms = static_cast<float>(std::sqrt(sum_sq / static_cast<double>(samples)));
    f.peak = peak;
    const float zcr_hz = (static_cast<float>(zero_crossings) * static_cast<float>(sample_rate)) /
                         (2.0f * static_cast<float>(samples));
    f.pitch_variance = std::clamp(zcr_hz / 1800.0f, 0.0f, 1.0f);

    if (!is_in_echo_tail_gate()) {
        // Adaptive noise floor tracking
        if (f.rms < vad_noise_floor_ * 1.6f) {
            vad_noise_floor_ = vad_noise_floor_ * 0.96f + f.rms * 0.04f;
        }
        const float threshold = std::max(0.025f, vad_noise_floor_ * 3.0f);
        f.voice_detected = (f.rms > threshold);
        f.speech_rate = f.voice_detected ? std::clamp((f.rms - threshold) * 4.0f, 0.1f, 1.0f) : 0.0f;

        if (f.voice_detected) {
            kizuna::soul::SoulMatrix::instance().update_acoustic_mirror(
                f.rms, f.pitch_variance, f.speech_rate);
        }
    }
    return f;
}

void VoiceEngine::notify_tts_playback_end() noexcept {
    tts_end_epoch_ms_.store(epoch_ms(), std::memory_order_release);
}

bool VoiceEngine::is_in_echo_tail_gate() const noexcept {
    const int64_t end_ms = tts_end_epoch_ms_.load(std::memory_order_acquire);
    return end_ms > 0 && (epoch_ms() - end_ms) < 150;
}

void VoiceEngine::trigger_barge_in() noexcept {
    barge_in_flag_.store(true, std::memory_order_release);
}

bool VoiceEngine::consume_barge_in() noexcept {
    return barge_in_flag_.exchange(false, std::memory_order_acq_rel);
}

} // namespace kizuna::voice
