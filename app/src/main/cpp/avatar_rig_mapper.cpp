// ==============================================================================
// KIZUNA v3.2 — avatar_rig_mapper.cpp
// Universal VRM / ARKit Blendshape Mapper & 144Hz Procedural Skeletal Physics
// ==============================================================================

#include "avatar_rig_mapper.h"

#include <algorithm>
#include <cmath>
#include <cstring>

namespace kizuna::avatar {

namespace {

inline float lerp(float a, float b, float t) noexcept {
    return a + (b - a) * std::clamp(t, 0.0f, 1.0f);
}

constexpr float kTwoPi = 6.28318530718f;

} // namespace

AvatarRigMapper& AvatarRigMapper::instance() noexcept {
    static AvatarRigMapper inst;
    return inst;
}

void AvatarRigMapper::reset() noexcept {
    time_sec_ = 0.0f;
    next_blink_timer_ = 2.8f;
    blink_phase_ = -1.0f;
    next_saccade_timer_ = 1.0f;
    target_eye_x_ = target_eye_y_ = 0.0f;
    current_eye_x_ = current_eye_y_ = 0.0f;
    sigh_impulse_ = 0.0f;
    std::memset(smooth_visemes_, 0, sizeof(smooth_visemes_));
}

void AvatarRigMapper::trigger_sigh_impulse() noexcept {
    sigh_impulse_ = 1.0f;
}

void AvatarRigMapper::set_active_viseme(kizuna::voice::Viseme viseme, float weight) noexcept {
    active_viseme_ = viseme;
    active_viseme_weight_ = std::clamp(weight, 0.0f, 1.0f);
}

void AvatarRigMapper::set_user_speaking(bool speaking, float mic_rms) noexcept {
    user_speaking_ = speaking;
    user_mic_rms_ = std::clamp(mic_rms, 0.0f, 1.0f);
}

float AvatarRigMapper::next_unit_float() noexcept {
    // Fast xorshift32 PRNG (deterministic, allocation-free for 144Hz tick)
    uint32_t x = rng_state_;
    x ^= x << 13;
    x ^= x >> 17;
    x ^= x << 5;
    rng_state_ = x;
    return static_cast<float>(x & 0x00FFFFFFu) / static_cast<float>(0x01000000u);
}

AvatarRigFrame AvatarRigMapper::step_physics(float dt_sec,
                                             const kizuna::soul::CompoundEvaluation& eval) noexcept {
    const float dt = std::clamp(dt_sec, 0.001f, 0.050f);
    time_sec_ += dt;

    AvatarRigFrame f{};

    // 1. Compound mood -> base VRM/ARKit expression targets
    switch (eval.mood) {
        case kizuna::soul::CompoundMood::Ecstatic:
            f.expr_happy = 0.90f; f.expr_surprised = 0.20f; break;
        case kizuna::soul::CompoundMood::SmugBratty:
            f.expr_happy = 0.42f; f.expr_relaxed = 0.35f; break;
        case kizuna::soul::CompoundMood::IntimateAfterHours:
            f.expr_relaxed = 0.72f; f.expr_happy = 0.32f; break;
        case kizuna::soul::CompoundMood::FrustratedVent:
            f.expr_angry = 0.78f; break;
        case kizuna::soul::CompoundMood::DarklyAmused:
            f.expr_happy = 0.30f; f.expr_relaxed = 0.45f; break;
        case kizuna::soul::CompoundMood::ExhaustedDone:
            f.expr_sad = 0.35f; f.expr_relaxed = 0.50f; break;
        default:
            f.expr_relaxed = 0.20f; break;
    }

    // 2. Organic blinking (2.2s - 5.8s interval, 160ms full blink curve)
    next_blink_timer_ -= dt;
    if (next_blink_timer_ <= 0.0f && blink_phase_ < 0.0f) {
        blink_phase_ = 0.0f;
        next_blink_timer_ = 2.2f + next_unit_float() * 3.6f;
    }
    if (blink_phase_ >= 0.0f) {
        blink_phase_ += dt / 0.16f;
        if (blink_phase_ >= 1.0f) {
            blink_phase_ = -1.0f;
        } else {
            const float blink_w = std::sin(blink_phase_ * 3.14159265f);
            f.expr_blink_left = blink_w;
            f.expr_blink_right = blink_w;
        }
    }

    // 3. Saccadic eye micro-darts
    next_saccade_timer_ -= dt;
    if (next_saccade_timer_ <= 0.0f) {
        target_eye_x_ = (next_unit_float() * 2.0f - 1.0f) * (user_speaking_ ? 0.18f : 0.42f);
        target_eye_y_ = (next_unit_float() * 2.0f - 1.0f) * (user_speaking_ ? 0.12f : 0.25f);
        next_saccade_timer_ = 0.7f + next_unit_float() * 1.9f;
    }
    const float eye_rate = dt * 16.0f;
    current_eye_x_ = lerp(current_eye_x_, target_eye_x_, eye_rate);
    current_eye_y_ = lerp(current_eye_y_, target_eye_y_, eye_rate);
    f.eye_look_x = current_eye_x_;
    f.eye_look_y = current_eye_y_;

    // 4. Breathing cycle (faster when excited, deeper during sighs/after-hours)
    const float breath_hz = (eval.mood == kizuna::soul::CompoundMood::Ecstatic) ? 0.34f :
                            (eval.mood == kizuna::soul::CompoundMood::IntimateAfterHours) ? 0.20f : 0.25f;
    const float breath_wave = std::sin(kTwoPi * breath_hz * time_sec_);
    f.spine_breath_pitch_deg = breath_wave * 1.4f;
    f.chest_expand_scale = 1.0f + breath_wave * 0.018f;

    // 5. Sigh shoulder-drop impulse decay
    if (sigh_impulse_ > 0.001f) {
        f.shoulder_drop_offset = -0.025f * sigh_impulse_;
        f.spine_breath_pitch_deg -= 3.2f * sigh_impulse_;
        sigh_impulse_ *= std::exp(-dt * 2.4f);
    }

    // 6. Active-listening micro-nods & idle head tilt
    float goal_pitch = std::sin(time_sec_ * 0.55f) * 1.8f;
    float goal_yaw = std::sin(time_sec_ * 0.31f) * 2.6f;
    float goal_roll = std::sin(time_sec_ * 0.42f) * 2.1f;
    if (user_speaking_) {
        goal_pitch += std::sin(time_sec_ * 4.2f) * (2.5f + user_mic_rms_ * 4.0f);
        goal_roll += 3.5f;
    }
    smooth_head_pitch_ = lerp(smooth_head_pitch_, goal_pitch, dt * 6.0f);
    smooth_head_yaw_   = lerp(smooth_head_yaw_, goal_yaw, dt * 5.0f);
    smooth_head_roll_  = lerp(smooth_head_roll_, goal_roll, dt * 4.5f);
    f.head_pitch_deg = smooth_head_pitch_;
    f.head_yaw_deg = smooth_head_yaw_;
    f.head_roll_deg = smooth_head_roll_;

    // 7. Smooth 144Hz lip-sync viseme interpolation
    float viseme_targets[5]{};
    const int idx = static_cast<int>(active_viseme_) - 1;
    if (idx >= 0 && idx < 5) viseme_targets[idx] = active_viseme_weight_;
    const float v_alpha = dt * 22.0f;
    for (int i = 0; i < 5; ++i) {
        smooth_visemes_[i] = lerp(smooth_visemes_[i], viseme_targets[i], v_alpha);
    }
    f.viseme_aa = smooth_visemes_[0];
    f.viseme_ih = smooth_visemes_[1];
    f.viseme_ou = smooth_visemes_[2];
    f.viseme_ee = smooth_visemes_[3];
    f.viseme_oh = smooth_visemes_[4];

    return f;
}

const char* AvatarRigMapper::map_vrm_name(const char* slot_key) noexcept {
    if (!slot_key) return "neutral";
    if (std::strcmp(slot_key, "happy") == 0)     return "happy";
    if (std::strcmp(slot_key, "angry") == 0)     return "angry";
    if (std::strcmp(slot_key, "sad") == 0)       return "sad";
    if (std::strcmp(slot_key, "relaxed") == 0)   return "relaxed";
    if (std::strcmp(slot_key, "surprised") == 0) return "surprised";
    if (std::strcmp(slot_key, "blink_l") == 0)   return "blinkLeft";
    if (std::strcmp(slot_key, "blink_r") == 0)   return "blinkRight";
    if (std::strcmp(slot_key, "aa") == 0)        return "aa";
    if (std::strcmp(slot_key, "ih") == 0)        return "ih";
    if (std::strcmp(slot_key, "ou") == 0)        return "ou";
    if (std::strcmp(slot_key, "ee") == 0)        return "ee";
    if (std::strcmp(slot_key, "oh") == 0)        return "oh";
    return slot_key;
}

const char* AvatarRigMapper::map_arkit_name(const char* slot_key) noexcept {
    if (!slot_key) return "neutral";
    if (std::strcmp(slot_key, "happy") == 0)     return "mouthSmileLeft";
    if (std::strcmp(slot_key, "angry") == 0)     return "browDownLeft";
    if (std::strcmp(slot_key, "sad") == 0)       return "browInnerUp";
    if (std::strcmp(slot_key, "relaxed") == 0)   return "cheekSquintLeft";
    if (std::strcmp(slot_key, "surprised") == 0) return "jawOpen";
    if (std::strcmp(slot_key, "blink_l") == 0)   return "eyeBlinkLeft";
    if (std::strcmp(slot_key, "blink_r") == 0)   return "eyeBlinkRight";
    if (std::strcmp(slot_key, "aa") == 0)        return "jawOpen";
    if (std::strcmp(slot_key, "ih") == 0)        return "mouthStretchLeft";
    if (std::strcmp(slot_key, "ou") == 0)        return "mouthFunnel";
    if (std::strcmp(slot_key, "ee") == 0)        return "mouthSmileRight";
    if (std::strcmp(slot_key, "oh") == 0)        return "mouthPucker";
    return slot_key;
}

} // namespace kizuna::avatar
