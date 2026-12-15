// ==============================================================================
// KIZUNA v3.2 — checkpoint_manager.cpp
// Crash-Proof sigaction Flight-Recorder, BLAKE3 Hashing & Atomic WAL Snapshots
// ==============================================================================

#include "checkpoint_manager.h"

#include <algorithm>
#include <array>
#include <atomic>
#include <cerrno>
#include <csignal>
#include <cstdio>
#include <cstring>
#include <ctime>
#include <fcntl.h>
#include <mutex>
#include <sstream>
#include <sys/stat.h>
#include <sys/syscall.h>
#include <ucontext.h>
#include <unistd.h>

#ifdef __ANDROID__
#include <android/log.h>
#define KIZUNA_CHK_LOGI(...) __android_log_print(ANDROID_LOG_INFO, "KizunaChk", __VA_ARGS__)
#define KIZUNA_CHK_LOGE(...) __android_log_print(ANDROID_LOG_ERROR, "KizunaChk", __VA_ARGS__)
#else
#define KIZUNA_CHK_LOGI(...) do {} while (0)
#define KIZUNA_CHK_LOGE(...) do {} while (0)
#endif

namespace kizuna::safety {

namespace {

// ------------------------------------------------------------------------------
// Self-contained BLAKE3 (Official spec, 32-byte digest, multi-chunk tree)
// ------------------------------------------------------------------------------
constexpr uint32_t kB3IV[8] = {
    0x6A09E667u, 0xBB67AE85u, 0x3C6EF372u, 0xA54FF53Au,
    0x510E527Fu, 0x9B05688Cu, 0x1F83D9ABu, 0x5BE0CD19u
};

constexpr uint8_t kB3MsgPerm[16] = {
    2, 6, 3, 10, 7, 0, 4, 13, 1, 11, 12, 5, 9, 14, 15, 8
};

constexpr uint32_t kB3FlagChunkStart = 1u << 0;
constexpr uint32_t kB3FlagChunkEnd   = 1u << 1;
constexpr uint32_t kB3FlagParent     = 1u << 2;
constexpr uint32_t kB3FlagRoot       = 1u << 3;
constexpr size_t   kB3BlockLen       = 64;
constexpr size_t   kB3ChunkLen       = 1024;

inline uint32_t rotr32(uint32_t x, uint32_t n) noexcept {
    return (x >> n) | (x << (32u - n));
}

inline uint32_t load_le32(const uint8_t* p) noexcept {
    return static_cast<uint32_t>(p[0]) |
           (static_cast<uint32_t>(p[1]) << 8) |
           (static_cast<uint32_t>(p[2]) << 16) |
           (static_cast<uint32_t>(p[3]) << 24);
}

inline void store_le32(uint8_t* p, uint32_t v) noexcept {
    p[0] = static_cast<uint8_t>(v & 0xFFu);
    p[1] = static_cast<uint8_t>((v >> 8) & 0xFFu);
    p[2] = static_cast<uint8_t>((v >> 16) & 0xFFu);
    p[3] = static_cast<uint8_t>((v >> 24) & 0xFFu);
}

inline void b3_g(uint32_t state[16], size_t a, size_t b, size_t c, size_t d, uint32_t mx, uint32_t my) noexcept {
    state[a] = state[a] + state[b] + mx;
    state[d] = rotr32(state[d] ^ state[a], 16);
    state[c] = state[c] + state[d];
    state[b] = rotr32(state[b] ^ state[c], 12);
    state[a] = state[a] + state[b] + my;
    state[d] = rotr32(state[d] ^ state[a], 8);
    state[c] = state[c] + state[d];
    state[b] = rotr32(state[b] ^ state[c], 7);
}

inline void b3_round(uint32_t state[16], const uint32_t m[16]) noexcept {
    b3_g(state, 0, 4,  8, 12, m[0],  m[1]);
    b3_g(state, 1, 5,  9, 13, m[2],  m[3]);
    b3_g(state, 2, 6, 10, 14, m[4],  m[5]);
    b3_g(state, 3, 7, 11, 15, m[6],  m[7]);
    b3_g(state, 0, 5, 10, 15, m[8],  m[9]);
    b3_g(state, 1, 6, 11, 12, m[10], m[11]);
    b3_g(state, 2, 7,  8, 13, m[12], m[13]);
    b3_g(state, 3, 4,  9, 14, m[14], m[15]);
}

inline void b3_permute(uint32_t m[16]) noexcept {
    uint32_t tmp[16];
    for (size_t i = 0; i < 16; ++i) {
        tmp[i] = m[kB3MsgPerm[i]];
    }
    std::memcpy(m, tmp, sizeof(tmp));
}

inline void b3_compress(const uint32_t cv[8],
                        const uint8_t block[64],
                        uint32_t block_len,
                        uint64_t counter,
                        uint32_t flags,
                        uint32_t out[16]) noexcept {
    uint32_t m[16];
    for (size_t i = 0; i < 16; ++i) {
        m[i] = load_le32(block + (i * 4));
    }
    for (size_t i = 0; i < 8; ++i) out[i] = cv[i];
    out[8]  = kB3IV[0];
    out[9]  = kB3IV[1];
    out[10] = kB3IV[2];
    out[11] = kB3IV[3];
    out[12] = static_cast<uint32_t>(counter & 0xFFFFFFFFull);
    out[13] = static_cast<uint32_t>(counter >> 32);
    out[14] = block_len;
    out[15] = flags;

    for (int r = 0; r < 7; ++r) {
        b3_round(out, m);
        if (r < 6) b3_permute(m);
    }
    for (size_t i = 0; i < 8; ++i) {
        out[i] ^= out[i + 8];
        out[i + 8] ^= cv[i];
    }
}

struct B3Hasher {
    uint32_t cv[8];
    uint64_t chunk_counter = 0;
    uint8_t  buf[64]{};
    uint8_t  buf_len = 0;
    uint8_t  blocks_compressed = 0;
    uint32_t cv_stack[54][8]{};
    uint8_t  cv_stack_len = 0;

    B3Hasher() noexcept { std::memcpy(cv, kB3IV, sizeof(kB3IV)); }

    void push_cv(const uint32_t new_cv[8], uint64_t total_chunks) noexcept {
        uint32_t cur[8];
        std::memcpy(cur, new_cv, sizeof(cur));
        while ((total_chunks & 1ull) == 0ull && cv_stack_len > 0) {
            uint8_t parent_block[64];
            for (size_t i = 0; i < 8; ++i) {
                store_le32(parent_block + i * 4, cv_stack[cv_stack_len - 1][i]);
                store_le32(parent_block + (i + 8) * 4, cur[i]);
            }
            uint32_t out[16];
            b3_compress(kB3IV, parent_block, kB3BlockLen, 0, kB3FlagParent, out);
            std::memcpy(cur, out, sizeof(cur));
            --cv_stack_len;
            total_chunks >>= 1;
        }
        std::memcpy(cv_stack[cv_stack_len++], cur, sizeof(cur));
    }

    void update(const uint8_t* input, size_t len) noexcept {
        while (len > 0) {
            if (buf_len == kB3BlockLen) {
                if (blocks_compressed == (kB3ChunkLen / kB3BlockLen) - 1) {
                    // Finish current 1024-byte chunk because at least 1 more byte follows.
                    uint32_t out[16];
                    b3_compress(cv, buf, kB3BlockLen, chunk_counter, kB3FlagChunkEnd, out);
                    uint32_t chunk_cv[8];
                    std::memcpy(chunk_cv, out, sizeof(chunk_cv));
                    std::memcpy(cv, kB3IV, sizeof(cv));
                    buf_len = 0;
                    blocks_compressed = 0;
                    ++chunk_counter;
                    push_cv(chunk_cv, chunk_counter);
                } else {
                    const uint32_t flags = (blocks_compressed == 0) ? kB3FlagChunkStart : 0u;
                    uint32_t out[16];
                    b3_compress(cv, buf, kB3BlockLen, chunk_counter, flags, out);
                    std::memcpy(cv, out, sizeof(cv));
                    buf_len = 0;
                    ++blocks_compressed;
                }
            }
            const size_t take = std::min(len, static_cast<size_t>(kB3BlockLen - buf_len));
            std::memcpy(buf + buf_len, input, take);
            buf_len = static_cast<uint8_t>(buf_len + take);
            input += take;
            len -= take;
        }
    }

    Blake3Digest finalize() const noexcept {
        uint8_t last_block[64]{};
        if (buf_len > 0) {
            std::memcpy(last_block, buf, buf_len);
        }
        uint32_t flags = kB3FlagChunkEnd | ((blocks_compressed == 0) ? kB3FlagChunkStart : 0u);
        uint32_t out[16];
        if (cv_stack_len == 0) {
            b3_compress(cv, last_block, buf_len, chunk_counter, flags | kB3FlagRoot, out);
        } else {
            b3_compress(cv, last_block, buf_len, chunk_counter, flags, out);
            uint32_t cur[8];
            std::memcpy(cur, out, sizeof(cur));
            for (int i = static_cast<int>(cv_stack_len) - 1; i >= 0; --i) {
                uint8_t parent_block[64];
                for (size_t j = 0; j < 8; ++j) {
                    store_le32(parent_block + j * 4, cv_stack[i][j]);
                    store_le32(parent_block + (j + 8) * 4, cur[j]);
                }
                const uint32_t pflags = kB3FlagParent | (i == 0 ? kB3FlagRoot : 0u);
                b3_compress(kB3IV, parent_block, kB3BlockLen, 0, pflags, out);
                std::memcpy(cur, out, sizeof(cur));
            }
        }
        Blake3Digest digest{};
        for (size_t i = 0; i < 8; ++i) {
            store_le32(digest.bytes + i * 4, out[i]);
        }
        return digest;
    }
};

std::string to_hex(const uint8_t* bytes, size_t len) {
    static constexpr char kHex[] = "0123456789abcdef";
    std::string out;
    out.resize(len * 2);
    for (size_t i = 0; i < len; ++i) {
        out[i * 2]     = kHex[(bytes[i] >> 4) & 0x0F];
        out[i * 2 + 1] = kHex[bytes[i] & 0x0F];
    }
    return out;
}

// ------------------------------------------------------------------------------
// Async-signal-safe global crash state (written strictly without malloc/locks)
// ------------------------------------------------------------------------------
constexpr uint32_t kCrashMagic = 0x4B5A4652u; // "KZFR"
constexpr size_t   kAltStackBytes = 64 * 1024;
constexpr size_t   kWalHeaderMagic = 0x4B5A574Cu; // "KZWL"

alignas(16) uint8_t g_sigaltstack_mem[kAltStackBytes]{};
char g_crash_path[512]{};
char g_active_stage[64]{"boot"};
char g_last_tool[64]{"none"};
std::atomic<bool> g_in_crash_handler{false};
struct sigaction g_prev_actions[32]{};
const int g_handled_signals[] = {SIGSEGV, SIGABRT, SIGBUS, SIGFPE, SIGILL};

struct WalHeader {
    uint32_t magic;
    uint32_t version;
    uint64_t payload_size;
    uint64_t timestamp_sec;
    uint8_t  digest[32];
};

bool ensure_dir_exists(const std::string& dir) noexcept {
    struct stat st{};
    if (::stat(dir.c_str(), &st) == 0) {
        return S_ISDIR(st.st_mode);
    }
    return ::mkdir(dir.c_str(), 0700) == 0 || errno == EEXIST;
}

bool write_all_fd(int fd, const void* buf, size_t len) noexcept {
    const auto* p = static_cast<const uint8_t*>(buf);
    size_t remaining = len;
    while (remaining > 0) {
        const ssize_t w = ::write(fd, p, remaining);
        if (w < 0) {
            if (errno == EINTR) continue;
            return false;
        }
        p += w;
        remaining -= static_cast<size_t>(w);
    }
    return true;
}

bool read_all_fd(int fd, void* buf, size_t len) noexcept {
    auto* p = static_cast<uint8_t*>(buf);
    size_t remaining = len;
    while (remaining > 0) {
        const ssize_t r = ::read(fd, p, remaining);
        if (r < 0) {
            if (errno == EINTR) continue;
            return false;
        }
        if (r == 0) return false;
        p += r;
        remaining -= static_cast<size_t>(r);
    }
    return true;
}

} // namespace

// ------------------------------------------------------------------------------
// Public BLAKE3 helpers
// ------------------------------------------------------------------------------
Blake3Digest blake3_hash(const void* data, size_t len) noexcept {
    B3Hasher h;
    if (data && len > 0) {
        h.update(static_cast<const uint8_t*>(data), len);
    }
    return h.finalize();
}

std::string blake3_hex(const void* data, size_t len) {
    const Blake3Digest d = blake3_hash(data, len);
    return to_hex(d.bytes, sizeof(d.bytes));
}

std::string blake3_file_hex(const std::string& path) {
    const int fd = ::open(path.c_str(), O_RDONLY | O_CLOEXEC);
    if (fd < 0) return {};
    B3Hasher h;
    uint8_t buf[16384];
    for (;;) {
        const ssize_t r = ::read(fd, buf, sizeof(buf));
        if (r < 0) {
            if (errno == EINTR) continue;
            ::close(fd);
            return {};
        }
        if (r == 0) break;
        h.update(buf, static_cast<size_t>(r));
    }
    ::close(fd);
    const Blake3Digest d = h.finalize();
    return to_hex(d.bytes, sizeof(d.bytes));
}

// ------------------------------------------------------------------------------
// CheckpointManager Implementation
// ------------------------------------------------------------------------------
CheckpointManager& CheckpointManager::instance() noexcept {
    static CheckpointManager inst;
    return inst;
}

bool CheckpointManager::init(const std::string& files_dir) noexcept {
    base_dir_ = files_dir + "/checkpoints";
    ensure_dir_exists(files_dir);
    if (!ensure_dir_exists(base_dir_)) {
        KIZUNA_CHK_LOGE("Failed to create checkpoint dir: %s", base_dir_.c_str());
        return false;
    }

    crash_file_path_ = base_dir_ + "/crash_flight_recorder.bin";
    std::strncpy(g_crash_path, crash_file_path_.c_str(), sizeof(g_crash_path) - 1);
    g_crash_path[sizeof(g_crash_path) - 1] = '\0';

    if (!handlers_installed_) {
        stack_t ss{};
        ss.ss_sp = g_sigaltstack_mem;
        ss.ss_size = sizeof(g_sigaltstack_mem);
        ss.ss_flags = 0;
        sigaltstack(&ss, nullptr);

        struct sigaction sa{};
        sa.sa_sigaction = &CheckpointManager::signal_handler;
        sigemptyset(&sa.sa_mask);
        sa.sa_flags = SA_SIGINFO | SA_ONSTACK;

        for (int sig : g_handled_signals) {
            if (sig > 0 && sig < 32) {
                sigaction(sig, &sa, &g_prev_actions[sig]);
            }
        }
        handlers_installed_ = true;
        KIZUNA_CHK_LOGI("Flight-recorder sigaction handlers armed (%s)", base_dir_.c_str());
    }
    return true;
}

void CheckpointManager::shutdown() noexcept {
    if (!handlers_installed_) return;
    for (int sig : g_handled_signals) {
        if (sig > 0 && sig < 32) {
            sigaction(sig, &g_prev_actions[sig], nullptr);
        }
    }
    handlers_installed_ = false;
}

void CheckpointManager::set_active_stage(const char* stage) noexcept {
    if (!stage) return;
    std::strncpy(g_active_stage, stage, sizeof(g_active_stage) - 1);
    g_active_stage[sizeof(g_active_stage) - 1] = '\0';
}

void CheckpointManager::set_last_tool(const char* tool_name) noexcept {
    if (!tool_name) return;
    std::strncpy(g_last_tool, tool_name, sizeof(g_last_tool) - 1);
    g_last_tool[sizeof(g_last_tool) - 1] = '\0';
}

void CheckpointManager::signal_handler(int sig, siginfo_t* info, void* ucontext_ptr) noexcept {
    if (g_in_crash_handler.exchange(true, std::memory_order_acq_rel)) {
        _exit(128 + sig);
    }

    CrashFlightRecord rec{};
    rec.magic = kCrashMagic;
    rec.version = 1;
    rec.signal_num = sig;
    rec.signal_code = info ? info->si_code : 0;
    rec.fault_addr = info ? reinterpret_cast<uint64_t>(info->si_addr) : 0ull;
    rec.timestamp_sec = static_cast<uint64_t>(::time(nullptr));
    rec.tid = static_cast<uint64_t>(::syscall(SYS_gettid));

#if defined(__aarch64__)
    if (ucontext_ptr) {
        auto* uc = static_cast<ucontext_t*>(ucontext_ptr);
        rec.pc_addr = static_cast<uint64_t>(uc->uc_mcontext.pc);
        rec.sp_addr = static_cast<uint64_t>(uc->uc_mcontext.sp);
        rec.lr_addr = static_cast<uint64_t>(uc->uc_mcontext.regs[30]);
    }
#else
    (void)ucontext_ptr;
#endif

    std::memcpy(rec.active_stage, g_active_stage, sizeof(rec.active_stage));
    std::memcpy(rec.last_tool, g_last_tool, sizeof(rec.last_tool));

    // Compute integrity digest strictly on the stack (async-signal-safe)
    const Blake3Digest d = blake3_hash(&rec, offsetof(CrashFlightRecord, digest));
    std::memcpy(rec.digest, d.bytes, sizeof(rec.digest));

    if (g_crash_path[0] != '\0') {
        const int fd = ::open(g_crash_path, O_WRONLY | O_CREAT | O_TRUNC | O_CLOEXEC, 0600);
        if (fd >= 0) {
            (void)write_all_fd(fd, &rec, sizeof(rec));
            ::fsync(fd);
            ::close(fd);
        }
    }

    // Chain to previous handler or default terminate
    if (sig > 0 && sig < 32 && g_prev_actions[sig].sa_handler != SIG_IGN &&
        g_prev_actions[sig].sa_handler != SIG_DFL && g_prev_actions[sig].sa_handler != nullptr) {
        sigaction(sig, &g_prev_actions[sig], nullptr);
        ::raise(sig);
    }
    _exit(128 + sig);
}

std::string CheckpointManager::snapshot_path(const std::string& slot_name) const {
    std::string safe;
    safe.reserve(slot_name.size());
    for (char c : slot_name) {
        if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') ||
            (c >= '0' && c <= '9') || c == '_' || c == '-') {
            safe.push_back(c);
        }
    }
    if (safe.empty()) safe = "last_good_state";
    return base_dir_ + "/" + safe + ".snap";
}

bool CheckpointManager::save_wal_snapshot(const std::string& slot_name,
                                          const void* payload,
                                          size_t len,
                                          std::string* out_blake3_hex) noexcept {
    if (base_dir_.empty()) return false;
    const std::string final_path = snapshot_path(slot_name);
    const std::string tmp_path = final_path + ".tmp";

    WalHeader hdr{};
    hdr.magic = static_cast<uint32_t>(kWalHeaderMagic);
    hdr.version = 1;
    hdr.payload_size = static_cast<uint64_t>(len);
    hdr.timestamp_sec = static_cast<uint64_t>(::time(nullptr));
    const Blake3Digest d = blake3_hash(payload, len);
    std::memcpy(hdr.digest, d.bytes, sizeof(hdr.digest));

    const int fd = ::open(tmp_path.c_str(), O_WRONLY | O_CREAT | O_TRUNC | O_CLOEXEC, 0600);
    if (fd < 0) return false;

    const bool ok = write_all_fd(fd, &hdr, sizeof(hdr)) &&
                    (len == 0 || write_all_fd(fd, payload, len)) &&
                    (::fsync(fd) == 0);
    ::close(fd);
    if (!ok) {
        ::unlink(tmp_path.c_str());
        return false;
    }

    if (::rename(tmp_path.c_str(), final_path.c_str()) != 0) {
        ::unlink(tmp_path.c_str());
        return false;
    }

    const int dir_fd = ::open(base_dir_.c_str(), O_RDONLY | O_DIRECTORY | O_CLOEXEC);
    if (dir_fd >= 0) {
        ::fsync(dir_fd);
        ::close(dir_fd);
    }

    if (out_blake3_hex) {
        *out_blake3_hex = to_hex(d.bytes, sizeof(d.bytes));
    }
    return true;
}

bool CheckpointManager::load_wal_snapshot(const std::string& slot_name,
                                          std::string& out_payload,
                                          std::string* out_blake3_hex) noexcept {
    out_payload.clear();
    if (base_dir_.empty()) return false;
    const std::string final_path = snapshot_path(slot_name);
    const int fd = ::open(final_path.c_str(), O_RDONLY | O_CLOEXEC);
    if (fd < 0) return false;

    WalHeader hdr{};
    if (!read_all_fd(fd, &hdr, sizeof(hdr)) || hdr.magic != static_cast<uint32_t>(kWalHeaderMagic)) {
        ::close(fd);
        return false;
    }

    if (hdr.payload_size > (256ull * 1024ull * 1024ull)) {
        ::close(fd);
        return false;
    }

    out_payload.resize(static_cast<size_t>(hdr.payload_size));
    const bool read_ok = (hdr.payload_size == 0) ||
                         read_all_fd(fd, out_payload.data(), static_cast<size_t>(hdr.payload_size));
    ::close(fd);
    if (!read_ok) {
        out_payload.clear();
        return false;
    }

    const Blake3Digest computed = blake3_hash(out_payload.data(), out_payload.size());
    if (std::memcmp(computed.bytes, hdr.digest, sizeof(hdr.digest)) != 0) {
        KIZUNA_CHK_LOGE("WAL snapshot BLAKE3 mismatch on %s", final_path.c_str());
        out_payload.clear();
        return false;
    }
    if (out_blake3_hex) {
        *out_blake3_hex = to_hex(computed.bytes, sizeof(computed.bytes));
    }
    return true;
}

bool CheckpointManager::has_pending_crash_report() const noexcept {
    if (crash_file_path_.empty()) return false;
    struct stat st{};
    return ::stat(crash_file_path_.c_str(), &st) == 0 && st.st_size == static_cast<off_t>(sizeof(CrashFlightRecord));
}

bool CheckpointManager::consume_crash_report(CrashFlightRecord& out_record) noexcept {
    if (crash_file_path_.empty()) return false;
    const int fd = ::open(crash_file_path_.c_str(), O_RDONLY | O_CLOEXEC);
    if (fd < 0) return false;
    const bool ok = read_all_fd(fd, &out_record, sizeof(out_record));
    ::close(fd);
    ::unlink(crash_file_path_.c_str());
    if (!ok || out_record.magic != kCrashMagic) return false;

    const Blake3Digest verify = blake3_hash(&out_record, offsetof(CrashFlightRecord, digest));
    return std::memcmp(verify.bytes, out_record.digest, sizeof(out_record.digest)) == 0;
}

std::string CheckpointManager::format_crash_gotcha_rule(const CrashFlightRecord& rec) const {
    char buf[384]{};
    std::snprintf(buf, sizeof(buf),
                  "AVOID CRASH: sig=%d code=%d stage='%s' tool='%s' fault=0x%llx pc=0x%llx lr=0x%llx -> restore last_good_state.snap",
                  rec.signal_num,
                  rec.signal_code,
                  rec.active_stage,
                  rec.last_tool,
                  static_cast<unsigned long long>(rec.fault_addr),
                  static_cast<unsigned long long>(rec.pc_addr),
                  static_cast<unsigned long long>(rec.lr_addr));
    return std::string(buf);
}

} // namespace kizuna::safety
