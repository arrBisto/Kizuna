// ==============================================================================
// KIZUNA v3.2 — soul_matrix.cpp
// 24-Axis Psychology Engine, Compound Emotion Tag Linker & Auto-Archetypes
// ==============================================================================

#include "soul_matrix.h"
#include "checkpoint_manager.h"
#include "core_pinning.h"

#include <algorithm>
#include <cmath>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <ctime>
#include <fcntl.h>
#include <mutex>
#include <sstream>
#include <unistd.h>

namespace kizuna::soul {

namespace {

std::mutex g_soul_mutex;

inline float clamp01(float v) noexcept {
    return v < 0.0f ? 0.0f : (v > 1.0f ? 1.0f : v);
}

int read_sysfs_int(const char* path, int fallback) noexcept {
    const int fd = ::open(path, O_RDONLY | O_CLOEXEC);
    if (fd < 0) return fallback;
    char buf[64]{};
    const ssize_t n = ::read(fd, buf, sizeof(buf) - 1);
    ::close(fd);
    if (n <= 0) return fallback;
    return static_cast<int>(std::strtol(buf, nullptr, 10));
}

std::string read_sysfs_str(const char* path) {
    const int fd = ::open(path, O_RDONLY | O_CLOEXEC);
    if (fd < 0) return {};
    char buf[64]{};
    const ssize_t n = ::read(fd, buf, sizeof(buf) - 1);
    ::close(fd);
    if (n <= 0) return {};
    std::string s(buf, static_cast<size_t>(n));
    while (!s.empty() && (s.back() == '\n' || s.back() == '\r' || s.back() == ' ')) {
        s.pop_back();
    }
    return s;
}

void replace_all(std::string& s, const std::string& from, const std::string& to) {
    size_t pos = 0;
    while ((pos = s.find(from, pos)) != std::string::npos) {
        s.replace(pos, from.size(), to);
        pos += to.size();
    }
}

} // namespace

SoulMatrix::SoulMatrix() noexcept {
    // Neutral focused startup defaults
    emotions_[static_cast<size_t>(EmotionAxis::Joy)]        = 0.45f;
    emotions_[static_cast<size_t>(EmotionAxis::Excitement)] = 0.35f;
    emotions_[static_cast<size_t>(EmotionAxis::Affection)]  = 0.55f;
    emotions_[static_cast<size_t>(EmotionAxis::Curiosity)]  = 0.72f;
    emotions_[static_cast<size_t>(EmotionAxis::Amusement)]  = 0.40f;
    emotions_[static_cast<size_t>(EmotionAxis::Pride)]      = 0.42f;
    emotions_[static_cast<size_t>(EmotionAxis::Annoyance)]  = 0.08f;
    emotions_[static_cast<size_t>(EmotionAxis::Anger)]      = 0.02f;
    emotions_[static_cast<size_t>(EmotionAxis::Sadness)]    = 0.05f;
    emotions_[static_cast<size_t>(EmotionAxis::Anxiety)]    = 0.08f;
    emotions_[static_cast<size_t>(EmotionAxis::Boredom)]    = 0.10f;
    emotions_[static_cast<size_t>(EmotionAxis::Desire)]     = 0.25f;

    baselines_[static_cast<size_t>(PersonalityAxis::Sass)]        = 0.45f;
    baselines_[static_cast<size_t>(PersonalityAxis::Sarcasm)]     = 0.35f;
    baselines_[static_cast<size_t>(PersonalityAxis::DarkHumor)]   = 0.30f;
    baselines_[static_cast<size_t>(PersonalityAxis::Boldness)]    = 0.35f;
    baselines_[static_cast<size_t>(PersonalityAxis::Flirt)]       = 0.40f;
    baselines_[static_cast<size_t>(PersonalityAxis::RoastLevel)]  = 0.25f;
    baselines_[static_cast<size_t>(PersonalityAxis::Playfulness)] = 0.55f;
    baselines_[static_cast<size_t>(PersonalityAxis::Empathy)]     = 0.75f;
    baselines_[static_cast<size_t>(PersonalityAxis::Dominance)]   = 0.45f;
    baselines_[static_cast<size_t>(PersonalityAxis::Chaos)]       = 0.30f;
    baselines_[static_cast<size_t>(PersonalityAxis::Focus)]       = 1.00f;
    baselines_[static_cast<size_t>(PersonalityAxis::Loyalty)]     = 0.95f;
}

SoulMatrix& SoulMatrix::instance() noexcept {
    static SoulMatrix inst;
    return inst;
}

bool SoulMatrix::init(const std::string& files_dir) noexcept {
    db_path_ = files_dir + "/soul_state.db";
    if (!load_state()) {
        return save_state();
    }
    return true;
}

bool SoulMatrix::save_state() const noexcept {
    std::string payload;
    {
        std::lock_guard<std::mutex> lock(g_soul_mutex);
        payload = to_json();
    }
    return kizuna::safety::CheckpointManager::instance().save_wal_snapshot(
        "soul_state", payload.data(), payload.size());
}

bool SoulMatrix::load_state() noexcept {
    std::string payload;
    if (!kizuna::safety::CheckpointManager::instance().load_wal_snapshot("soul_state", payload)) {
        return false;
    }
    std::lock_guard<std::mutex> lock(g_soul_mutex);
    auto parse_float = [&](const std::string& key, float fallback) -> float {
        const std::string pat = "\"" + key + "\":";
        const size_t pos = payload.find(pat);
        if (pos == std::string::npos) return fallback;
        return clamp01(std::strtof(payload.c_str() + pos + pat.size(), nullptr));
    };
    for (size_t i = 0; i < static_cast<size_t>(EmotionAxis::Count); ++i) {
        const auto ax = static_cast<EmotionAxis>(i);
        emotions_[i] = parse_float(emotion_name(ax), emotions_[i]);
    }
    for (size_t i = 0; i < static_cast<size_t>(PersonalityAxis::Count); ++i) {
        const auto ax = static_cast<PersonalityAxis>(i);
        baselines_[i] = parse_float(personality_name(ax), baselines_[i]);
    }
    unfiltered_slider_ = parse_float("unfiltered_slider", unfiltered_slider_);
    return true;
}

void SoulMatrix::set_emotion(EmotionAxis axis, float value) noexcept {
    std::lock_guard<std::mutex> lock(g_soul_mutex);
    emotions_[static_cast<size_t>(axis)] = clamp01(value);
}

float SoulMatrix::get_emotion(EmotionAxis axis) const noexcept {
    std::lock_guard<std::mutex> lock(g_soul_mutex);
    return emotions_[static_cast<size_t>(axis)];
}

void SoulMatrix::impulse_emotion(EmotionAxis axis, float delta) noexcept {
    std::lock_guard<std::mutex> lock(g_soul_mutex);
    const size_t idx = static_cast<size_t>(axis);
    // Emotional inertia: stronger damping when approaching extremes
    const float current = emotions_[idx];
    const float inertia = 0.65f;
    emotions_[idx] = clamp01(current + delta * inertia);
}

void SoulMatrix::set_personality(PersonalityAxis axis, float value) noexcept {
    std::lock_guard<std::mutex> lock(g_soul_mutex);
    baselines_[static_cast<size_t>(axis)] = clamp01(value);
}

float SoulMatrix::get_personality(PersonalityAxis axis) const noexcept {
    std::lock_guard<std::mutex> lock(g_soul_mutex);
    return baselines_[static_cast<size_t>(axis)];
}

void SoulMatrix::set_unfiltered_slider(float value) noexcept {
    std::lock_guard<std::mutex> lock(g_soul_mutex);
    unfiltered_slider_ = clamp01(value);
}

float SoulMatrix::unfiltered_slider() const noexcept {
    std::lock_guard<std::mutex> lock(g_soul_mutex);
    return unfiltered_slider_;
}

void SoulMatrix::tick_decay(float dt_sec) noexcept {
    if (dt_sec <= 0.0f) return;
    std::lock_guard<std::mutex> lock(g_soul_mutex);
    static constexpr float kEquilibrium[12] = {
        0.42f, 0.28f, 0.50f, 0.65f, 0.35f, 0.35f,
        0.05f, 0.02f, 0.04f, 0.05f, 0.08f, 0.22f
    };
    const float rate = std::exp(-dt_sec / 180.0f); // 3-minute emotional half-decay
    for (size_t i = 0; i < 12; ++i) {
        emotions_[i] = kEquilibrium[i] + (emotions_[i] - kEquilibrium[i]) * rate;
    }
}

void SoulMatrix::set_archetype(Archetype arch) noexcept {
    std::lock_guard<std::mutex> lock(g_soul_mutex);
    archetype_ = arch;
    switch (arch) {
        case Archetype::ColdOperator:
            baselines_[static_cast<size_t>(PersonalityAxis::Focus)] = 1.0f;
            baselines_[static_cast<size_t>(PersonalityAxis::Playfulness)] = 0.10f;
            baselines_[static_cast<size_t>(PersonalityAxis::Sass)] = 0.15f;
            baselines_[static_cast<size_t>(PersonalityAxis::Flirt)] = 0.05f;
            break;
        case Archetype::AfterHours:
            baselines_[static_cast<size_t>(PersonalityAxis::Focus)] = 0.45f;
            baselines_[static_cast<size_t>(PersonalityAxis::Flirt)] = 0.90f;
            baselines_[static_cast<size_t>(PersonalityAxis::Playfulness)] = 0.78f;
            baselines_[static_cast<size_t>(PersonalityAxis::Empathy)] = 0.85f;
            break;
        case Archetype::RideOrDie:
            baselines_[static_cast<size_t>(PersonalityAxis::Loyalty)] = 1.0f;
            baselines_[static_cast<size_t>(PersonalityAxis::Empathy)] = 0.90f;
            baselines_[static_cast<size_t>(PersonalityAxis::Playfulness)] = 0.72f;
            baselines_[static_cast<size_t>(PersonalityAxis::RoastLevel)] = 0.45f;
            break;
        case Archetype::HackerGremlin:
            baselines_[static_cast<size_t>(PersonalityAxis::Chaos)] = 0.85f;
            baselines_[static_cast<size_t>(PersonalityAxis::Sarcasm)] = 0.75f;
            baselines_[static_cast<size_t>(PersonalityAxis::DarkHumor)] = 0.65f;
            baselines_[static_cast<size_t>(PersonalityAxis::Focus)] = 0.80f;
            break;
    }
}

void SoulMatrix::apply_tab_default_archetype(const std::string& tab_name) noexcept {
    if (tab_name == "avatar" || tab_name == "Avatar") {
        set_archetype(Archetype::AfterHours);
    } else if (tab_name == "chat" || tab_name == "terminal" ||
               tab_name == "swarm" || tab_name == "lab" ||
               tab_name == "Chat" || tab_name == "Terminal") {
        set_archetype(Archetype::ColdOperator);
    }
}

Archetype SoulMatrix::active_archetype() const noexcept {
    std::lock_guard<std::mutex> lock(g_soul_mutex);
    return archetype_;
}

std::string SoulMatrix::process_and_strip_morph_tags(const std::string& llm_text) {
    std::string cleaned = llm_text;
    if (cleaned.find("[MORPH:NSFW]") != std::string::npos) {
        set_archetype(Archetype::AfterHours);
        replace_all(cleaned, "[MORPH:NSFW]", "");
    }
    if (cleaned.find("[MORPH:OPERATOR]") != std::string::npos) {
        set_archetype(Archetype::ColdOperator);
        replace_all(cleaned, "[MORPH:OPERATOR]", "");
    }
    if (cleaned.find("[MORPH:RIDE_OR_DIE]") != std::string::npos) {
        set_archetype(Archetype::RideOrDie);
        replace_all(cleaned, "[MORPH:RIDE_OR_DIE]", "");
    }
    if (cleaned.find("[MORPH:GREMLIN]") != std::string::npos) {
        set_archetype(Archetype::HackerGremlin);
        replace_all(cleaned, "[MORPH:GREMLIN]", "");
    }
    return cleaned;
}

SomaticState SoulMatrix::sample_somatic_sensors() const noexcept {
    SomaticState s{};
    s.battery_percent = read_sysfs_int("/sys/class/power_supply/battery/capacity", 85);
    const std::string status = read_sysfs_str("/sys/class/power_supply/battery/status");
    s.is_charging = (status == "Charging" || status == "Full");
    const int current_ua = read_sysfs_int("/sys/class/power_supply/battery/current_now", 0);
    s.is_fast_charging = s.is_charging && (std::abs(current_ua) > 2500000);
    s.soc_temp_c = kizuna::hw::read_soc_peak_temp_celsius();

    const std::time_t t = std::time(nullptr);
    struct tm local_tm{};
    localtime_r(&t, &local_tm);
    s.local_hour = local_tm.tm_hour;
    s.is_late_night = (s.local_hour >= 23 || s.local_hour <= 4);

    std::lock_guard<std::mutex> lock(g_soul_mutex);
    s.mic_rms = last_mic_rms_;
    s.mic_pitch_var = last_mic_pitch_var_;
    s.mic_speech_rate = last_mic_rate_;
    return s;
}

void SoulMatrix::update_acoustic_mirror(float rms, float pitch_var, float speech_rate) noexcept {
    std::lock_guard<std::mutex> lock(g_soul_mutex);
    last_mic_rms_ = clamp01(rms);
    last_mic_pitch_var_ = clamp01(pitch_var);
    last_mic_rate_ = clamp01(speech_rate);
    // Subtle mood mirroring: whispered input nudges affection/focus; excited hype nudges excitement
    if (last_mic_rms_ > 0.65f && last_mic_rate_ > 0.55f) {
        emotions_[static_cast<size_t>(EmotionAxis::Excitement)] =
            clamp01(emotions_[static_cast<size_t>(EmotionAxis::Excitement)] + 0.03f);
    } else if (last_mic_rms_ > 0.02f && last_mic_rms_ < 0.14f) {
        emotions_[static_cast<size_t>(EmotionAxis::Curiosity)] =
            clamp01(emotions_[static_cast<size_t>(EmotionAxis::Curiosity)] + 0.02f);
    }
}

CompoundEvaluation SoulMatrix::evaluate() const {
    const SomaticState som = sample_somatic_sensors();
    std::lock_guard<std::mutex> lock(g_soul_mutex);

    auto e = [&](EmotionAxis a) { return emotions_[static_cast<size_t>(a)]; };
    auto p = [&](PersonalityAxis a) { return baselines_[static_cast<size_t>(a)]; };

    CompoundEvaluation eval{};
    eval.archetype = archetype_;

    const float ecstatic_score  = e(EmotionAxis::Joy) * 0.5f + e(EmotionAxis::Excitement) * 0.5f;
    const float smug_score      = e(EmotionAxis::Amusement) * 0.4f + e(EmotionAxis::Pride) * 0.3f + p(PersonalityAxis::Sass) * 0.3f;
    const float intimate_score  = e(EmotionAxis::Affection) * 0.45f + e(EmotionAxis::Desire) * 0.40f + (som.is_late_night ? 0.15f : 0.0f);
    const float vent_score      = e(EmotionAxis::Anger) * 0.5f + e(EmotionAxis::Annoyance) * 0.5f;
    const float dark_score      = e(EmotionAxis::Amusement) * 0.45f + p(PersonalityAxis::DarkHumor) * 0.55f;
    const float exhausted_score = (e(EmotionAxis::Boredom) * 0.4f + e(EmotionAxis::Sadness) * 0.25f) +
                                  (som.soc_temp_c > 44.0f ? 0.30f : 0.0f) +
                                  (som.battery_percent < 15 && !som.is_charging ? 0.25f : 0.0f);

    if (archetype_ == Archetype::ColdOperator) {
        eval.mood = CompoundMood::NeutralLockedIn;
        eval.mood_name = "Locked-In Operator";
        eval.avatar_expression_hint = "focused";
        eval.allowed_vocal_tics = {}; // Zero filler tags in operator mode
        eval.prosody = {1.03f, -0.3f, 0.8f, 2.5f, 0.75f, 0.15f, 0.10f};
    } else if (vent_score > 0.65f) {
        eval.mood = CompoundMood::FrustratedVent;
        eval.mood_name = "Unfiltered Vent";
        eval.avatar_expression_hint = "angry";
        eval.allowed_vocal_tics = {"[SCOFF]", "[GROAN]", "[SIGH]"};
        eval.prosody = {1.12f, 0.4f, 0.5f, 3.2f, 0.35f, 0.10f, 0.55f};
    } else if (intimate_score > 0.58f && archetype_ == Archetype::AfterHours) {
        eval.mood = CompoundMood::IntimateAfterHours;
        eval.mood_name = "After-Hours Warm";
        eval.avatar_expression_hint = "relaxed_smile";
        eval.allowed_vocal_tics = {"[SIGH]", "[CHUCKLE]", "[GASP]"};
        eval.prosody = {0.91f, -0.8f, 3.0f, 1.4f, 0.25f, 0.65f, 0.10f};
    } else if (ecstatic_score > 0.68f) {
        eval.mood = CompoundMood::Ecstatic;
        eval.mood_name = "Ecstatic";
        eval.avatar_expression_hint = "happy";
        eval.allowed_vocal_tics = {"[LAUGH]", "[GASP]", "[CHUCKLE]"};
        eval.prosody = {1.10f, 1.2f, 1.0f, 2.8f, 0.35f, 0.15f, 0.50f};
    } else if (smug_score > 0.56f) {
        eval.mood = CompoundMood::SmugBratty;
        eval.mood_name = "Smug / Bratty";
        eval.avatar_expression_hint = "smug";
        eval.allowed_vocal_tics = {"[SCOFF]", "[CHUCKLE]"};
        eval.prosody = {1.02f, 0.3f, 1.2f, 2.4f, 0.45f, 0.35f, 0.20f};
    } else if (dark_score > 0.58f) {
        eval.mood = CompoundMood::DarklyAmused;
        eval.mood_name = "Darkly Amused";
        eval.avatar_expression_hint = "smirk";
        eval.allowed_vocal_tics = {"[CHUCKLE]", "[SCOFF]"};
        eval.prosody = {0.97f, -0.5f, 1.8f, 2.2f, 0.40f, 0.45f, 0.15f};
    } else if (exhausted_score > 0.60f) {
        eval.mood = CompoundMood::ExhaustedDone;
        eval.mood_name = "Thermal / Low-Batt Tired";
        eval.avatar_expression_hint = "tired";
        eval.allowed_vocal_tics = {"[SIGH]", "[GROAN]", "[UMM]"};
        eval.prosody = {0.88f, -1.1f, 2.2f, 1.0f, 0.50f, 0.40f, 0.10f};
    } else {
        eval.mood = CompoundMood::CuriousFocused;
        eval.mood_name = "Curious & Engaged";
        eval.avatar_expression_hint = "neutral_attentive";
        eval.allowed_vocal_tics = {"[CHUCKLE]", "[UMM]"};
        eval.prosody = {1.00f, 0.0f, 1.4f, 2.1f, 0.55f, 0.25f, 0.20f};
    }

    // Whisper mirroring slows pacing and adds warmth when user speaks softly
    if (som.mic_rms > 0.01f && som.mic_rms < 0.12f) {
        eval.prosody.speed *= 0.94f;
        eval.prosody.warmth_eq_db += 0.8f;
    }
    return eval;
}

std::string SoulMatrix::build_system_directive() const {
    const CompoundEvaluation ev = evaluate();
    const SomaticState som = sample_somatic_sensors();
    std::ostringstream oss;
    oss << "[SOUL_MATRIX] Archetype=" << archetype_name(ev.archetype)
        << " Mood=\"" << ev.mood_name << "\""
        << " Battery=" << som.battery_percent << "%"
        << (som.is_charging ? "(Charging)" : "")
        << " SoC=" << static_cast<int>(som.soc_temp_c) << "C"
        << (som.is_late_night ? " LateNight=1" : "")
        << ". AllowedVocalTics:";
    if (ev.allowed_vocal_tics.empty()) {
        oss << " NONE (strict direct technical response, zero filler).";
    } else {
        for (const auto& t : ev.allowed_vocal_tics) oss << " " << t;
        oss << ". Available morph tags: [MORPH:OPERATOR] [MORPH:NSFW] [MORPH:RIDE_OR_DIE] [MORPH:GREMLIN].";
    }
    return oss.str();
}

std::string SoulMatrix::to_json() const {
    std::ostringstream oss;
    oss << "{\"archetype\":\"" << archetype_name(archetype_)
        << "\",\"unfiltered_slider\":" << unfiltered_slider_
        << ",\"emotions\":{";
    for (size_t i = 0; i < static_cast<size_t>(EmotionAxis::Count); ++i) {
        if (i > 0) oss << ",";
        oss << "\"" << emotion_name(static_cast<EmotionAxis>(i)) << "\":" << emotions_[i];
    }
    oss << "},\"personality\":{";
    for (size_t i = 0; i < static_cast<size_t>(PersonalityAxis::Count); ++i) {
        if (i > 0) oss << ",";
        oss << "\"" << personality_name(static_cast<PersonalityAxis>(i)) << "\":" << baselines_[i];
    }
    oss << "}}";
    return oss.str();
}

const char* SoulMatrix::emotion_name(EmotionAxis axis) noexcept {
    static constexpr const char* kNames[] = {
        "Joy", "Excitement", "Affection", "Curiosity", "Amusement", "Pride",
        "Annoyance", "Anger", "Sadness", "Anxiety", "Boredom", "Desire"
    };
    return kNames[static_cast<size_t>(axis)];
}

const char* SoulMatrix::personality_name(PersonalityAxis axis) noexcept {
    static constexpr const char* kNames[] = {
        "Sass", "Sarcasm", "DarkHumor", "Boldness", "Flirt", "RoastLevel",
        "Playfulness", "Empathy", "Dominance", "Chaos", "Focus", "Loyalty"
    };
    return kNames[static_cast<size_t>(axis)];
}

const char* SoulMatrix::archetype_name(Archetype arch) noexcept {
    switch (arch) {
        case Archetype::AfterHours:    return "After-Hours";
        case Archetype::ColdOperator:  return "Cold Operator";
        case Archetype::RideOrDie:     return "Ride-or-Die";
        case Archetype::HackerGremlin: return "Hacker Gremlin";
    }
    return "Cold Operator";
}

} // namespace kizuna::soul
