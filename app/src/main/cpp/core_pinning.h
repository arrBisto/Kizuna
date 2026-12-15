#pragma once

// ==============================================================================
// KIZUNA v3.2 — core_pinning.h
// Hardware CPU Topology Affinity, Zero-Copy mmap, Page Eviction & Thermal Guard
// Target: ASUS ROG Phone 5s (Qualcomm Snapdragon 888+ / arm64-v8a)
//   - Cores 0..3: 4x Cortex-A55 @ 1.80GHz (Efficiency cluster / background)
//   - Cores 4..6: 3x Cortex-A78 @ 2.42GHz (Performance cluster)
//   - Core  7:    1x Cortex-X1  @ 2.995GHz (Prime cluster)
// ==============================================================================

#include <atomic>
#include <cerrno>
#include <cstddef>
#include <cstdint>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <fcntl.h>
#include <pthread.h>
#include <sched.h>
#include <string>
#include <sys/mman.h>
#include <sys/stat.h>
#include <unistd.h>

#ifdef __ANDROID__
#include <android/log.h>
#define KIZUNA_PIN_LOGI(...) __android_log_print(ANDROID_LOG_INFO, "KizunaPin", __VA_ARGS__)
#define KIZUNA_PIN_LOGW(...) __android_log_print(ANDROID_LOG_WARN, "KizunaPin", __VA_ARGS__)
#define KIZUNA_PIN_LOGE(...) __android_log_print(ANDROID_LOG_ERROR, "KizunaPin", __VA_ARGS__)
#else
#define KIZUNA_PIN_LOGI(...) do { std::fprintf(stderr, "[KizunaPin] "); std::fprintf(stderr, __VA_ARGS__); std::fprintf(stderr, "\n"); } while (0)
#define KIZUNA_PIN_LOGW(...) KIZUNA_PIN_LOGI(__VA_ARGS__)
#define KIZUNA_PIN_LOGE(...) KIZUNA_PIN_LOGI(__VA_ARGS__)
#endif

#ifndef MADV_HUGEPAGE
#define MADV_HUGEPAGE 14
#endif
#ifndef MADV_DONTNEED
#define MADV_DONTNEED 4
#endif

namespace kizuna::hw {

enum class ClusterRole : uint8_t {
    PerformancePrimary = 0, // Cores 4..7 (Cortex-A78 x3 + Cortex-X1 x1) — Single active primary LLM/Vision
    EfficiencyWorker   = 1, // Cores 0..3 (Cortex-A55 x4) — Qwen-0.5B, MiniLM, TTS/VAD, Lua, IO
    PrimeSingle        = 2  // Core 7 only (Cortex-X1) — Low-latency dispatch / prefill coordinator
};

struct CpuTopology {
    int total_cores = 8;
    int perf_start = 4;
    int perf_end = 7;
    int eff_start = 0;
    int eff_end = 3;
    int prime_core = 7;
};

inline CpuTopology detect_topology() noexcept {
    CpuTopology topo{};
    long n = sysconf(_SC_NPROCESSORS_CONF);
    if (n >= 8) {
        topo.total_cores = static_cast<int>(n);
        topo.eff_start = 0;
        topo.eff_end = 3;
        topo.perf_start = 4;
        topo.perf_end = topo.total_cores - 1;
        topo.prime_core = topo.total_cores - 1;
    } else if (n >= 4) {
        topo.total_cores = static_cast<int>(n);
        topo.eff_start = 0;
        topo.eff_end = (topo.total_cores / 2) - 1;
        topo.perf_start = topo.total_cores / 2;
        topo.perf_end = topo.total_cores - 1;
        topo.prime_core = topo.total_cores - 1;
    } else {
        topo.total_cores = static_cast<int>(n > 0 ? n : 1);
        topo.eff_start = 0;
        topo.eff_end = topo.total_cores - 1;
        topo.perf_start = 0;
        topo.perf_end = topo.total_cores - 1;
        topo.prime_core = topo.total_cores - 1;
    }
    return topo;
}

inline int pin_current_thread_to_mask(const cpu_set_t& mask, const char* label = nullptr) noexcept {
    const int rc = sched_setaffinity(0, sizeof(cpu_set_t), &mask);
    if (rc != 0) {
        const int err = errno;
        KIZUNA_PIN_LOGW("sched_setaffinity failed for %s: %s (%d)",
                        label ? label : "thread", std::strerror(err), err);
        return -err;
    }
    return 0;
}

inline int pin_current_thread(ClusterRole role, const char* thread_name = nullptr) noexcept {
    if (thread_name && thread_name[0] != '\0') {
        char truncated[16]{};
        std::strncpy(truncated, thread_name, sizeof(truncated) - 1);
        pthread_setname_np(pthread_self(), truncated);
    }

    const CpuTopology topo = detect_topology();
    cpu_set_t cpuset;
    CPU_ZERO(&cpuset);

    switch (role) {
        case ClusterRole::PerformancePrimary:
            for (int c = topo.perf_start; c <= topo.perf_end; ++c) {
                CPU_SET(c, &cpuset);
            }
            break;
        case ClusterRole::EfficiencyWorker:
            for (int c = topo.eff_start; c <= topo.eff_end; ++c) {
                CPU_SET(c, &cpuset);
            }
            break;
        case ClusterRole::PrimeSingle:
            CPU_SET(topo.prime_core, &cpuset);
            break;
    }

    const int rc = pin_current_thread_to_mask(cpuset, thread_name);
    if (rc == 0 && role == ClusterRole::EfficiencyWorker) {
        // Keep background workers cooperative under interactive UI/audio load
        setpriority(PRIO_PROCESS, 0, 4);
    }
    return rc;
}

inline int pin_worker_to_single_eff_core(int worker_index, const char* thread_name = nullptr) noexcept {
    if (thread_name && thread_name[0] != '\0') {
        char truncated[16]{};
        std::strncpy(truncated, thread_name, sizeof(truncated) - 1);
        pthread_setname_np(pthread_self(), truncated);
    }
    const CpuTopology topo = detect_topology();
    const int eff_count = (topo.eff_end - topo.eff_start) + 1;
    const int target_core = topo.eff_start + (worker_index >= 0 ? (worker_index % eff_count) : 0);

    cpu_set_t cpuset;
    CPU_ZERO(&cpuset);
    CPU_SET(target_core, &cpuset);
    return pin_current_thread_to_mask(cpuset, thread_name);
}

inline bool verify_current_affinity_excludes_eff_cluster() noexcept {
    const CpuTopology topo = detect_topology();
    if (topo.total_cores < 8) {
        return true;
    }
    cpu_set_t mask;
    CPU_ZERO(&mask);
    if (sched_getaffinity(0, sizeof(cpu_set_t), &mask) != 0) {
        return false;
    }
    for (int c = topo.eff_start; c <= topo.eff_end; ++c) {
        if (CPU_ISSET(c, &mask)) {
            return false;
        }
    }
    return true;
}

// ------------------------------------------------------------------------------
// Thermal & Battery Telemetry Reader (Snapdragon 888+ Watchdog)
// Scales Efficiency worker count 4 -> 3 when battery > 43.0°C.
// ------------------------------------------------------------------------------
inline float read_sysfs_millidegrees_celsius(const char* path) noexcept {
    const int fd = ::open(path, O_RDONLY | O_CLOEXEC);
    if (fd < 0) return -1.0f;
    char buf[64]{};
    const ssize_t n = ::read(fd, buf, sizeof(buf) - 1);
    ::close(fd);
    if (n <= 0) return -1.0f;
    const double val = std::strtod(buf, nullptr);
    if (val > 1000.0) return static_cast<float>(val / 1000.0);
    if (val > 100.0) return static_cast<float>(val / 10.0);
    return static_cast<float>(val);
}

inline float read_battery_temp_celsius() noexcept {
    float t = read_sysfs_millidegrees_celsius("/sys/class/power_supply/battery/temp");
    if (t > 0.0f && t < 120.0f) return t;
    t = read_sysfs_millidegrees_celsius("/sys/class/thermal/thermal_zone0/temp");
    return (t > 0.0f && t < 120.0f) ? t : 32.0f;
}

inline float read_soc_peak_temp_celsius() noexcept {
    float peak = 0.0f;
    char path[96]{};
    for (int i = 0; i < 16; ++i) {
        std::snprintf(path, sizeof(path), "/sys/class/thermal/thermal_zone%d/temp", i);
        const float t = read_sysfs_millidegrees_celsius(path);
        if (t > peak && t < 125.0f) {
            peak = t;
        }
    }
    return peak > 0.0f ? peak : read_battery_temp_celsius();
}

inline int recommended_bg_worker_threads() noexcept {
    const float batt_c = read_battery_temp_celsius();
    if (batt_c > 45.0f) return 2;
    if (batt_c > 43.0f) return 3;
    return 4;
}

inline int recommended_llm_perf_threads() noexcept {
    const float batt_c = read_battery_temp_celsius();
    const float soc_c = read_soc_peak_temp_celsius();
    if (batt_c > 46.0f || soc_c > 85.0f) return 2;
    if (batt_c > 44.0f || soc_c > 78.0f) return 3;
    return 4;
}

// ------------------------------------------------------------------------------
// Zero-Copy mmap RAII Region with Kernel Readahead & Swap Page Eviction
// Immediately calls posix_fadvise(POSIX_FADV_DONTNEED) after munmap() on close
// to evict clean file-backed pages in <2ms and prevent Android LMK kills.
// ------------------------------------------------------------------------------
class MmapModelRegion {
public:
    MmapModelRegion() = default;
    ~MmapModelRegion() { release(); }

    MmapModelRegion(const MmapModelRegion&) = delete;
    MmapModelRegion& operator=(const MmapModelRegion&) = delete;

    MmapModelRegion(MmapModelRegion&& other) noexcept
        : fd_(other.fd_), addr_(other.addr_), size_(other.size_), path_(std::move(other.path_)) {
        other.fd_ = -1;
        other.addr_ = nullptr;
        other.size_ = 0;
    }

    MmapModelRegion& operator=(MmapModelRegion&& other) noexcept {
        if (this != &other) {
            release();
            fd_ = other.fd_;
            addr_ = other.addr_;
            size_ = other.size_;
            path_ = std::move(other.path_);
            other.fd_ = -1;
            other.addr_ = nullptr;
            other.size_ = 0;
        }
        return *this;
    }

    bool open_and_map(const std::string& file_path, bool populate = true, bool writable = false) noexcept {
        release();
        const int open_flags = (writable ? O_RDWR : O_RDONLY) | O_CLOEXEC;
        const int fd = ::open(file_path.c_str(), open_flags);
        if (fd < 0) {
            KIZUNA_PIN_LOGE("open(%s) failed: %s", file_path.c_str(), std::strerror(errno));
            return false;
        }

        struct stat st{};
        if (::fstat(fd, &st) != 0 || st.st_size <= 0) {
            KIZUNA_PIN_LOGE("fstat(%s) invalid size", file_path.c_str());
            ::close(fd);
            return false;
        }

        const size_t len = static_cast<size_t>(st.st_size);
        const int prot = writable ? (PROT_READ | PROT_WRITE) : PROT_READ;
        int flags = MAP_SHARED;
        if (populate) {
            flags |= MAP_POPULATE;
        }

        void* ptr = ::mmap(nullptr, len, prot, flags, fd, 0);
        if (ptr == MAP_FAILED) {
            // Fallback without MAP_POPULATE if memory pressure rejects eager fault-in
            ptr = ::mmap(nullptr, len, prot, MAP_SHARED, fd, 0);
        }
        if (ptr == MAP_FAILED) {
            KIZUNA_PIN_LOGE("mmap(%s, %zu) failed: %s", file_path.c_str(), len, std::strerror(errno));
            ::close(fd);
            return false;
        }

        // Kernel hints: sequential readahead + Transparent Huge Pages for 4GB+ GGUF models
        ::madvise(ptr, len, MADV_WILLNEED | MADV_HUGEPAGE);
#ifdef POSIX_FADV_WILLNEED
        ::posix_fadvise(fd, 0, static_cast<off_t>(len), POSIX_FADV_WILLNEED);
#endif

        fd_ = fd;
        addr_ = ptr;
        size_ = len;
        path_ = file_path;
        return true;
    }

    void evict_pages_only() noexcept {
        if (addr_ && size_ > 0) {
            ::madvise(addr_, size_, MADV_DONTNEED);
        }
        if (fd_ >= 0 && size_ > 0) {
            ::posix_fadvise(fd_, 0, static_cast<off_t>(size_), POSIX_FADV_DONTNEED);
        }
    }

    void release() noexcept {
        if (addr_ && size_ > 0) {
            ::madvise(addr_, size_, MADV_DONTNEED);
            ::munmap(addr_, size_);
            addr_ = nullptr;
        }
        if (fd_ >= 0) {
            if (size_ > 0) {
                const int adv_rc = ::posix_fadvise(fd_, 0, static_cast<off_t>(size_), POSIX_FADV_DONTNEED);
                if (adv_rc != 0) {
                    KIZUNA_PIN_LOGW("posix_fadvise(DONTNEED) returned %d for %s", adv_rc, path_.c_str());
                }
            }
            ::close(fd_);
            fd_ = -1;
        }
        size_ = 0;
        path_.clear();
    }

    [[nodiscard]] bool is_mapped() const noexcept { return addr_ != nullptr && size_ > 0; }
    [[nodiscard]] void* data() const noexcept { return addr_; }
    [[nodiscard]] const uint8_t* bytes() const noexcept { return static_cast<const uint8_t*>(addr_); }
    [[nodiscard]] size_t size() const noexcept { return size_; }
    [[nodiscard]] int fd() const noexcept { return fd_; }
    [[nodiscard]] const std::string& path() const noexcept { return path_; }

private:
    int fd_ = -1;
    void* addr_ = nullptr;
    size_t size_ = 0;
    std::string path_;
};

// Direct helper for outgoing llama.cpp model files managed externally
inline void flush_file_page_cache(const std::string& path) noexcept {
    const int fd = ::open(path.c_str(), O_RDONLY | O_CLOEXEC);
    if (fd < 0) return;
    struct stat st{};
    if (::fstat(fd, &st) == 0 && st.st_size > 0) {
        ::posix_fadvise(fd, 0, st.st_size, POSIX_FADV_DONTNEED);
    }
    ::close(fd);
}

inline int64_t read_process_rss_kb() noexcept {
    FILE* fp = std::fopen("/proc/self/status", "r");
    if (!fp) return -1;
    char line[256]{};
    int64_t rss_kb = -1;
    while (std::fgets(line, sizeof(line), fp)) {
        if (std::strncmp(line, "VmRSS:", 6) == 0) {
            rss_kb = std::strtoll(line + 6, nullptr, 10);
            break;
        }
    }
    std::fclose(fp);
    return rss_kb;
}

} // namespace kizuna::hw
