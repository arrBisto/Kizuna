// ==============================================================================
// KIZUNA v3.2 — math_physics_engine.cpp
// Z3 Theorem Prover, ExprTk Runtime Evaluator, Eigen3 3D Quaternions & OpenSSL BIGNUM
// ==============================================================================

#include "math_physics_engine.h"

#include <algorithm>
#include <cctype>
#include <chrono>
#include <cmath>
#include <sstream>

#if defined(KIZUNA_HAS_EXPRTK) && KIZUNA_HAS_EXPRTK
#include <exprtk.hpp>
#endif

#if defined(KIZUNA_HAS_Z3) && KIZUNA_HAS_Z3
#include <z3++.h>
#endif

#if defined(KIZUNA_HAS_EIGEN3) && KIZUNA_HAS_EIGEN3
#include <Eigen/Dense>
#include <Eigen/Geometry>
#endif

#if defined(KIZUNA_HAS_CRYPTO) && KIZUNA_HAS_CRYPTO
#include <openssl/bn.h>
#endif

namespace kizuna::math {

namespace {

constexpr double kPi = 3.14159265358979323846;

// Complete recursive-descent evaluator fallback supporting + - * / ^ ( ) and common math funcs
class MiniExprParser {
public:
    MiniExprParser(const std::string& src, const std::unordered_map<std::string, double>& vars)
        : s_(src), vars_(vars) {}

    bool parse(double& out, std::string& err) {
        out = parse_expr();
        skip_ws();
        if (!error_.empty()) {
            err = error_;
            return false;
        }
        if (pos_ != s_.size()) {
            err = "Unexpected token at pos " + std::to_string(pos_);
            return false;
        }
        return true;
    }

private:
    void skip_ws() {
        while (pos_ < s_.size() && std::isspace(static_cast<unsigned char>(s_[pos_]))) ++pos_;
    }

    double parse_expr() {
        double v = parse_term();
        for (;;) {
            skip_ws();
            if (pos_ < s_.size() && (s_[pos_] == '+' || s_[pos_] == '-')) {
                const char op = s_[pos_++];
                const double rhs = parse_term();
                v = (op == '+') ? (v + rhs) : (v - rhs);
            } else {
                break;
            }
        }
        return v;
    }

    double parse_term() {
        double v = parse_pow();
        for (;;) {
            skip_ws();
            if (pos_ < s_.size() && (s_[pos_] == '*' || s_[pos_] == '/')) {
                const char op = s_[pos_++];
                const double rhs = parse_pow();
                if (op == '/') {
                    if (std::fabs(rhs) < 1e-18) { error_ = "Division by zero"; return 0.0; }
                    v /= rhs;
                } else {
                    v *= rhs;
                }
            } else {
                break;
            }
        }
        return v;
    }

    double parse_pow() {
        const double base = parse_unary();
        skip_ws();
        if (pos_ < s_.size() && s_[pos_] == '^') {
            ++pos_;
            return std::pow(base, parse_pow());
        }
        return base;
    }

    double parse_unary() {
        skip_ws();
        if (pos_ < s_.size() && s_[pos_] == '-') { ++pos_; return -parse_unary(); }
        if (pos_ < s_.size() && s_[pos_] == '+') { ++pos_; return parse_unary(); }
        return parse_primary();
    }

    double parse_primary() {
        skip_ws();
        if (pos_ >= s_.size()) { error_ = "Unexpected end of expression"; return 0.0; }
        if (s_[pos_] == '(') {
            ++pos_;
            const double v = parse_expr();
            skip_ws();
            if (pos_ >= s_.size() || s_[pos_] != ')') { error_ = "Missing ')'"; return 0.0; }
            ++pos_;
            return v;
        }
        if (std::isdigit(static_cast<unsigned char>(s_[pos_])) || s_[pos_] == '.') {
            const char* start = s_.c_str() + pos_;
            char* end = nullptr;
            const double v = std::strtod(start, &end);
            pos_ = static_cast<size_t>(end - s_.c_str());
            return v;
        }
        if (std::isalpha(static_cast<unsigned char>(s_[pos_])) || s_[pos_] == '_') {
            const size_t start = pos_;
            while (pos_ < s_.size() && (std::isalnum(static_cast<unsigned char>(s_[pos_])) || s_[pos_] == '_')) {
                ++pos_;
            }
            const std::string ident = s_.substr(start, pos_ - start);
            skip_ws();
            if (pos_ < s_.size() && s_[pos_] == '(') {
                ++pos_;
                const double arg = parse_expr();
                skip_ws();
                if (pos_ >= s_.size() || s_[pos_] != ')') { error_ = "Missing ')' after function call"; return 0.0; }
                ++pos_;
                if (ident == "sin") return std::sin(arg);
                if (ident == "cos") return std::cos(arg);
                if (ident == "tan") return std::tan(arg);
                if (ident == "sqrt") return std::sqrt(arg);
                if (ident == "abs") return std::fabs(arg);
                if (ident == "log") return std::log(arg);
                if (ident == "exp") return std::exp(arg);
                if (ident == "floor") return std::floor(arg);
                if (ident == "ceil") return std::ceil(arg);
                error_ = "Unknown function: " + ident;
                return 0.0;
            }
            if (ident == "pi") return kPi;
            if (ident == "e") return 2.71828182845904523536;
            auto it = vars_.find(ident);
            if (it != vars_.end()) return it->second;
            error_ = "Unknown identifier: " + ident;
            return 0.0;
        }
        error_ = "Invalid character";
        return 0.0;
    }

    const std::string& s_;
    const std::unordered_map<std::string, double>& vars_;
    size_t pos_ = 0;
    std::string error_;
};

} // namespace

MathPhysicsEngine& MathPhysicsEngine::instance() noexcept {
    static MathPhysicsEngine inst;
    return inst;
}

MathEvalResult MathPhysicsEngine::eval_expression(
    const std::string& expr,
    const std::unordered_map<std::string, double>& vars) const {
    const auto t0 = std::chrono::steady_clock::now();
    MathEvalResult res{};

#if defined(KIZUNA_HAS_EXPRTK) && KIZUNA_HAS_EXPRTK
    exprtk::symbol_table<double> sym;
    sym.add_constants();
    std::vector<double> storage;
    storage.reserve(vars.size());
    for (const auto& kv : vars) {
        storage.push_back(kv.second);
        sym.add_variable(kv.first, storage.back());
    }
    exprtk::expression<double> compiled;
    compiled.register_symbol_table(sym);
    exprtk::parser<double> parser;
    if (parser.compile(expr, compiled)) {
        res.value = compiled.value();
        res.ok = true;
    } else {
        res.error = parser.error();
    }
#else
    MiniExprParser parser(expr, vars);
    res.ok = parser.parse(res.value, res.error);
#endif

    const auto t1 = std::chrono::steady_clock::now();
    res.latency_ns = std::chrono::duration<double, std::nano>(t1 - t0).count();
    return res;
}

std::string MathPhysicsEngine::solve_smtlib2_z3(const std::string& smt_script, uint32_t timeout_ms) const {
#if defined(KIZUNA_HAS_Z3) && KIZUNA_HAS_Z3
    try {
        z3::context ctx;
        z3::solver solver(ctx);
        z3::params p(ctx);
        p.set("timeout", timeout_ms);
        solver.set(p);
        solver.from_string(smt_script.c_str());
        const z3::check_result status = solver.check();
        std::ostringstream oss;
        if (status == z3::sat) {
            oss << "{\"status\":\"sat\",\"model\":" << "\"" << solver.get_model().to_string() << "\"}";
        } else if (status == z3::unsat) {
            oss << "{\"status\":\"unsat\"}";
        } else {
            oss << "{\"status\":\"unknown\"}";
        }
        return oss.str();
    } catch (const z3::exception& ex) {
        return std::string("{\"status\":\"error\",\"detail\":\"") + ex.msg() + "\"}";
    }
#else
    (void)smt_script; (void)timeout_ms;
    return "{\"status\":\"unavailable\",\"detail\":\"Z3 library not linked in this build\"}";
#endif
}

Quat MathPhysicsEngine::euler_deg_to_quat(double roll_deg, double pitch_deg, double yaw_deg) const noexcept {
    const double r = roll_deg * kPi / 180.0;
    const double p = pitch_deg * kPi / 180.0;
    const double y = yaw_deg * kPi / 180.0;
#if defined(KIZUNA_HAS_EIGEN3) && KIZUNA_HAS_EIGEN3
    Eigen::Quaterniond q = Eigen::AngleAxisd(y, Eigen::Vector3d::UnitZ()) *
                           Eigen::AngleAxisd(p, Eigen::Vector3d::UnitY()) *
                           Eigen::AngleAxisd(r, Eigen::Vector3d::UnitX());
    q.normalize();
    return Quat{q.w(), q.x(), q.y(), q.z()};
#else
    const double cr = std::cos(r * 0.5), sr = std::sin(r * 0.5);
    const double cp = std::cos(p * 0.5), sp = std::sin(p * 0.5);
    const double cy = std::cos(y * 0.5), sy = std::sin(y * 0.5);
    return Quat{
        cr * cp * cy + sr * sp * sy,
        sr * cp * cy - cr * sp * sy,
        cr * sp * cy + sr * cp * sy,
        cr * cp * sy - sr * sp * cy
    };
#endif
}

Vec3 MathPhysicsEngine::rotate_vec_by_quat(const Quat& q, const Vec3& v) const noexcept {
#if defined(KIZUNA_HAS_EIGEN3) && KIZUNA_HAS_EIGEN3
    Eigen::Quaterniond eq(q.w, q.x, q.y, q.z);
    eq.normalize();
    Eigen::Vector3d rv = eq * Eigen::Vector3d(v.x, v.y, v.z);
    return Vec3{rv.x(), rv.y(), rv.z()};
#else
    // Hamilton product q * (0, v) * q^-1
    const double tx = 2.0 * (q.y * v.z - q.z * v.y);
    const double ty = 2.0 * (q.z * v.x - q.x * v.z);
    const double tz = 2.0 * (q.x * v.y - q.y * v.x);
    return Vec3{
        v.x + q.w * tx + (q.y * tz - q.z * ty),
        v.y + q.w * ty + (q.z * tx - q.x * tz),
        v.z + q.w * tz + (q.x * ty - q.y * tx)
    };
#endif
}

Quat MathPhysicsEngine::slerp(const Quat& a, const Quat& b, double t) const noexcept {
    t = std::clamp(t, 0.0, 1.0);
#if defined(KIZUNA_HAS_EIGEN3) && KIZUNA_HAS_EIGEN3
    Eigen::Quaterniond qa(a.w, a.x, a.y, a.z);
    Eigen::Quaterniond qb(b.w, b.x, b.y, b.z);
    Eigen::Quaterniond r = qa.normalized().slerp(t, qb.normalized());
    return Quat{r.w(), r.x(), r.y(), r.z()};
#else
    double dot = a.w * b.w + a.x * b.x + a.y * b.y + a.z * b.z;
    Quat bb = b;
    if (dot < 0.0) { dot = -dot; bb = {-b.w, -b.x, -b.y, -b.z}; }
    if (dot > 0.9995) {
        Quat r{a.w + t * (bb.w - a.w), a.x + t * (bb.x - a.x),
               a.y + t * (bb.y - a.y), a.z + t * (bb.z - a.z)};
        const double inv = 1.0 / std::sqrt(r.w * r.w + r.x * r.x + r.y * r.y + r.z * r.z);
        return Quat{r.w * inv, r.x * inv, r.y * inv, r.z * inv};
    }
    const double theta0 = std::acos(dot);
    const double theta = theta0 * t;
    const double s0 = std::cos(theta) - dot * std::sin(theta) / std::sin(theta0);
    const double s1 = std::sin(theta) / std::sin(theta0);
    return Quat{s0 * a.w + s1 * bb.w, s0 * a.x + s1 * bb.x,
                s0 * a.y + s1 * bb.y, s0 * a.z + s1 * bb.z};
#endif
}

std::string MathPhysicsEngine::bignum_mod_exp(const std::string& base_dec,
                                              const std::string& exp_dec,
                                              const std::string& mod_dec) const {
#if defined(KIZUNA_HAS_CRYPTO) && KIZUNA_HAS_CRYPTO
    BN_CTX* ctx = BN_CTX_new();
    BIGNUM *b = nullptr, *e = nullptr, *m = nullptr, *r = BN_new();
    BN_dec2bn(&b, base_dec.c_str());
    BN_dec2bn(&e, exp_dec.c_str());
    BN_dec2bn(&m, mod_dec.c_str());
    std::string out;
    if (b && e && m && !BN_is_zero(m) && BN_mod_exp(r, b, e, m, ctx) == 1) {
        char* str = BN_bn2dec(r);
        if (str) { out = str; OPENSSL_free(str); }
    }
    BN_free(b); BN_free(e); BN_free(m); BN_free(r); BN_CTX_free(ctx);
    return out;
#else
    (void)base_dec; (void)exp_dec; (void)mod_dec;
    return "error:openssl_bn_unavailable";
#endif
}

std::string MathPhysicsEngine::bignum_gcd(const std::string& a_dec, const std::string& b_dec) const {
#if defined(KIZUNA_HAS_CRYPTO) && KIZUNA_HAS_CRYPTO
    BN_CTX* ctx = BN_CTX_new();
    BIGNUM *a = nullptr, *b = nullptr, *r = BN_new();
    BN_dec2bn(&a, a_dec.c_str());
    BN_dec2bn(&b, b_dec.c_str());
    std::string out;
    if (a && b && BN_gcd(r, a, b, ctx) == 1) {
        char* str = BN_bn2dec(r);
        if (str) { out = str; OPENSSL_free(str); }
    }
    BN_free(a); BN_free(b); BN_free(r); BN_CTX_free(ctx);
    return out;
#else
    (void)a_dec; (void)b_dec;
    return "error:openssl_bn_unavailable";
#endif
}

bool MathPhysicsEngine::bignum_is_probable_prime(const std::string& n_dec) const {
#if defined(KIZUNA_HAS_CRYPTO) && KIZUNA_HAS_CRYPTO
    BN_CTX* ctx = BN_CTX_new();
    BIGNUM* n = nullptr;
    BN_dec2bn(&n, n_dec.c_str());
    const int is_prime = n ? BN_check_prime(n, ctx, nullptr) : 0;
    BN_free(n);
    BN_CTX_free(ctx);
    return is_prime == 1;
#else
    (void)n_dec;
    return false;
#endif
}

} // namespace kizuna::math
