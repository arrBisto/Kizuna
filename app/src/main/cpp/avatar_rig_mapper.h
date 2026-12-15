#pragma once

// ==============================================================================
// KIZUNA v3.2 — avatar_rig_mapper.h
// Universal VRM / ARKit Blendshape Mapper & 144Hz Procedural Skeletal Physics
// ==============================================================================

#include "soul_matrix.h"
#include "voice_engine.h"

#include <cstdint>

namespace kizuna::avatar {

struct AvatarRigFrame {
    // VRM / ARKit core expression weights (0.0 .. 1.0)
    float expr_happy = 0.0f;
    float expr_angry = 0.0f;
    float expr_sad = 0.0f;
    float expr_relaxed = 0.0f;
    float expr_surprised = 0.0f;
    float expr_blink_left = 0.0f;
    float expr_blink_right = 0.0f;

    // Phoneme viseme lip-sync weights (0.0 .. 1.0)
    float viseme_aa = 0.0f;
    float viseme_ih = 0.0f;
    float viseme_ou = 0.0f;
    float viseme_ee = 0.0f;
    float viseme_oh = 0.0f;

    // Procedural 144Hz skeletal & eye micro-physics (degrees / normalized)
    float spine_breath_pitch_deg = 0.0f;
    float chest_expand_scale = 1.0f;
    float head_pitch_deg = 0.0f;
    float head_yaw_deg = 0.0f;
    float head_roll_deg = 0.0f;
    float eye_look_x = 0.0f; // -1.0 .. +1.0
    float eye_look_y = 0.0f; // -1.0 .. +1.0
    float shoulder_drop_offset = 0.0f;
};

class AvatarRigMapper {
public:
    static AvatarRigMapper& instance() noexcept;

    void reset() noexcept;
    void trigger_sigh_impulse() noexcept;
    void set_active_viseme(kizuna::voice::Viseme viseme, float weight) noexcept;
    void set_user_speaking(bool speaking, float mic_rms) noexcept;

    // Advances physics at arbitrary delta (engineered for 144Hz / ~6.94ms ticks)
    AvatarRigFrame step_physics(float dt_sec, const kizuna::soul::CompoundEvaluation& eval) noexcept;

    // Returns standardized VRM 1.0 or ARKit blendshape target name for an internal slot
    static const char* map_vrm_name(const char* slot_key) noexcept;
    static const char* map_arkit_name(const char* slot_key) noexcept;

private:
    AvatarRigMapper() noexcept = default;

    float time_sec_ = 0.0f;
    float next_blink_timer_ = 3.2f;
    float blink_phase_ = -1.0f;
    float next_saccade_timer_ = 1.1f;
    float target_eye_x_ = 0.0f;
    float target_eye_y_ = 0.0f;
    float current_eye_x_ = 0.0f;
    float current_eye_y_ = 0.0f;
    float sigh_impulse_ = 0.0f;
    float smooth_head_pitch_ = 0.0f;
    float smooth_head_yaw_ = 0.0f;
    float smooth_head_roll_ = 0.0f;

    kizuna::voice::Viseme active_viseme_ = kizuna::voice::Viseme::Sil;
    float active_viseme_weight_ = 0.0f;
    float smooth_visemes_[5]{};
    bool  user_speaking_ = false;
    float user_mic_rms_ = 0.0f;
    uint32_t rng_state_ = 0x9E3779B9u;

    float next_unit_float() noexcept;
};

} // namespace kizuna::avatar
