#pragma once

// ==============================================================================
// KIZUNA v3.2 — soul_matrix.h
// 24-Axis Psychology Engine, Compound Emotion Tag Linker, Somatic Sensors,
// and Context-Driven Auto-Archetype Morphing (Persisted via CheckpointManager)
// ==============================================================================

#include <cstdint>
#include <string>
#include <vector>

namespace kizuna::soul {

enum class EmotionAxis : size_t {
    Joy = 0,
    Excitement,
    Affection,
    Curiosity,
    Amusement,
    Pride,
    Annoyance,
    Anger,
    Sadness,
    Anxiety,
    Boredom,
    Desire,
    Count
};

enum class PersonalityAxis : size_t {
    Sass = 0,
    Sarcasm,
    DarkHumor,
    Boldness,
    Flirt,
    RoastLevel,
    Playfulness,
    Empathy,
    Dominance,
    Chaos,
    Focus,
    Loyalty,
    Count
};

enum class Archetype : uint8_t {
    AfterHours   = 0, // Avatar tab default
    ColdOperator = 1, // Chat, Terminal, Swarm & Lab default (Focus=1.0, zero fluff)
    RideOrDie    = 2, // Loyal best friend mode
    HackerGremlin= 3  // Playful chaotic maker mode
};

enum class CompoundMood : uint8_t {
    NeutralLockedIn = 0,
    Ecstatic,
    SmugBratty,
    IntimateAfterHours,
    FrustratedVent,
    DarklyAmused,
    ExhaustedDone,
    CuriousFocused
};

struct ProsodyCurve {
    float speed = 1.0f;            // 0.75..1.25
    float pitch_semitones = 0.0f;  // -3.0..+3.0
    float warmth_eq_db = 1.5f;     // Low-shelf 180Hz
    float presence_eq_db = 2.0f;   // Peak 3.4kHz
    float sarah_weight = 0.60f;    // Kokoro speaker blend weights (sum = 1.0)
    float nicole_weight = 0.25f;
    float bella_weight = 0.15f;
};

struct SomaticState {
    int   battery_percent = 80;
    bool  is_charging = false;
    bool  is_fast_charging = false;
    float soc_temp_c = 36.0f;
    int   local_hour = 12;
    bool  is_late_night = false;   // 23:00..04:00
    float mic_rms = 0.0f;
    float mic_pitch_var = 0.0f;
    float mic_speech_rate = 0.0f;
};

struct CompoundEvaluation {
    CompoundMood mood = CompoundMood::NeutralLockedIn;
    std::string  mood_name;
    Archetype    archetype = Archetype::ColdOperator;
    std::vector<std::string> allowed_vocal_tics;
    ProsodyCurve prosody{};
    std::string  avatar_expression_hint;
};

class SoulMatrix {
public:
    static SoulMatrix& instance() noexcept;

    bool init(const std::string& files_dir) noexcept;
    bool save_state() const noexcept;
    bool load_state() noexcept;

    void set_emotion(EmotionAxis axis, float value) noexcept;
    float get_emotion(EmotionAxis axis) const noexcept;
    void impulse_emotion(EmotionAxis axis, float delta) noexcept;

    void set_personality(PersonalityAxis axis, float value) noexcept;
    float get_personality(PersonalityAxis axis) const noexcept;

    void set_unfiltered_slider(float value) noexcept;
    float unfiltered_slider() const noexcept;

    // Decays dynamic emotions toward equilibrium over dt_sec (Emotional Inertia)
    void tick_decay(float dt_sec) noexcept;

    // Context-driven Auto-Archetype Morphing (respects tab smart defaults)
    void set_archetype(Archetype arch) noexcept;
    void apply_tab_default_archetype(const std::string& tab_name) noexcept;
    Archetype active_archetype() const noexcept;

    // Parses mid-chat tags like [MORPH:NSFW], [MORPH:OPERATOR], [MORPH:GREMLIN], [MORPH:RIDE_OR_DIE]
    // and strips them while morphing the active archetype live.
    std::string process_and_strip_morph_tags(const std::string& llm_text);

    // Reads Snapdragon 888+ battery, charging, thermal, and clock sensors
    SomaticState sample_somatic_sensors() const noexcept;
    void update_acoustic_mirror(float rms, float pitch_var, float speech_rate) noexcept;

    CompoundEvaluation evaluate() const;
    std::string build_system_directive() const;
    std::string to_json() const;

    static const char* emotion_name(EmotionAxis axis) noexcept;
    static const char* personality_name(PersonalityAxis axis) noexcept;
    static const char* archetype_name(Archetype arch) noexcept;

private:
    SoulMatrix() noexcept;

    std::string db_path_;
    float emotions_[static_cast<size_t>(EmotionAxis::Count)]{};
    float baselines_[static_cast<size_t>(PersonalityAxis::Count)]{};
    float unfiltered_slider_ = 0.50f;
    Archetype archetype_ = Archetype::ColdOperator;
    float last_mic_rms_ = 0.0f;
    float last_mic_pitch_var_ = 0.0f;
    float last_mic_rate_ = 0.0f;
};

} // namespace kizuna::soul
