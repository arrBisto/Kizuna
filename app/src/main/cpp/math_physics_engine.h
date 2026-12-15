#pragma once

// ==============================================================================
// KIZUNA v3.2 — math_physics_engine.h
// Z3 Theorem Prover, ExprTk Runtime Evaluator, Eigen3 3D Quaternions & OpenSSL BIGNUM
// ==============================================================================

#include <string>
#include <unordered_map>
#include <vector>

namespace kizuna::math {

struct MathEvalResult {
    bool        ok = false;
    double      value = 0.0;
    double      latency_ns = 0.0;
    std::string error;
};

struct Vec3 {
    double x = 0.0, y = 0.0, z = 0.0;
};

struct Quat {
    double w = 1.0, x = 0.0, y = 0.0, z = 0.0;
};

class MathPhysicsEngine {
public:
    static MathPhysicsEngine& instance() noexcept;

    // Evaluates runtime mathematical expression (uses ExprTk when linked, exact parser otherwise)
    MathEvalResult eval_expression(const std::string& expr,
                                   const std::unordered_map<std::string, double>& vars = {}) const;

    // Solves an SMT-LIB2 constraint problem via Z3 Theorem Prover (returns JSON status & model)
    std::string solve_smtlib2_z3(const std::string& smt_script, uint32_t timeout_ms = 5000) const;

    // 3D Rigid-body quaternion math (Eigen3 NEON accelerated when linked)
    Quat euler_deg_to_quat(double roll_deg, double pitch_deg, double yaw_deg) const noexcept;
    Vec3 rotate_vec_by_quat(const Quat& q, const Vec3& v) const noexcept;
    Quat slerp(const Quat& a, const Quat& b, double t) const noexcept;

    // Arbitrary-precision modular arithmetic via OpenSSL BIGNUM
    std::string bignum_mod_exp(const std::string& base_dec,
                               const std::string& exp_dec,
                               const std::string& mod_dec) const;
    std::string bignum_gcd(const std::string& a_dec, const std::string& b_dec) const;
    bool bignum_is_probable_prime(const std::string& n_dec) const;

private:
    MathPhysicsEngine() = default;
};

} // namespace kizuna::math
