#pragma once

// ==============================================================================
// KIZUNA v3.2 — spsc_ring.h
// Lock-Free Single-Producer / Single-Consumer (SPSC) Atomic Ring Buffers
// Engineered for <10ns cross-cluster streaming between Cores 4–7 and Cores 0–3.
// Zero locks, zero syscalls, cache-line padded (64B) to prevent false sharing.
// ==============================================================================

#include <array>
#include <atomic>
#include <cstddef>
#include <cstdint>
#include <cstring>
#include <type_traits>

namespace kizuna::rt {

inline constexpr size_t kCacheLineBytes = 64;

template <typename T, size_t Capacity>
class SpscRing {
    static_assert(Capacity >= 2, "SpscRing capacity must be >= 2");
    static_assert((Capacity & (Capacity - 1)) == 0, "SpscRing capacity must be a power of two");
    static_assert(std::is_trivially_copyable_v<T>, "SpscRing element type must be trivially copyable");

public:
    SpscRing() noexcept = default;
    SpscRing(const SpscRing&) = delete;
    SpscRing& operator=(const SpscRing&) = delete;

    [[nodiscard]] bool try_push(const T& item) noexcept {
        const size_t head = head_.load(std::memory_order_relaxed);
        const size_t next = (head + 1) & kMask;
        if (next == cached_tail_) {
            cached_tail_ = tail_.load(std::memory_order_acquire);
            if (next == cached_tail_) {
                dropped_count_.fetch_add(1, std::memory_order_relaxed);
                return false;
            }
        }
        buffer_[head] = item;
        head_.store(next, std::memory_order_release);
        return true;
    }

    [[nodiscard]] bool try_pop(T& out) noexcept {
        const size_t tail = tail_.load(std::memory_order_relaxed);
        if (tail == cached_head_) {
            cached_head_ = head_.load(std::memory_order_acquire);
            if (tail == cached_head_) {
                return false;
            }
        }
        out = buffer_[tail];
        tail_.store((tail + 1) & kMask, std::memory_order_release);
        return true;
    }

    size_t push_batch(const T* items, size_t count) noexcept {
        if (!items || count == 0) return 0;
        const size_t head = head_.load(std::memory_order_relaxed);
        const size_t tail = tail_.load(std::memory_order_acquire);
        const size_t avail = (tail - head - 1) & kMask;
        const size_t to_write = count < avail ? count : avail;
        for (size_t i = 0; i < to_write; ++i) {
            buffer_[(head + i) & kMask] = items[i];
        }
        head_.store((head + to_write) & kMask, std::memory_order_release);
        if (to_write < count) {
            dropped_count_.fetch_add(count - to_write, std::memory_order_relaxed);
        }
        return to_write;
    }

    size_t pop_batch(T* out, size_t max_count) noexcept {
        if (!out || max_count == 0) return 0;
        const size_t tail = tail_.load(std::memory_order_relaxed);
        const size_t head = head_.load(std::memory_order_acquire);
        const size_t avail = (head - tail) & kMask;
        const size_t to_read = max_count < avail ? max_count : avail;
        for (size_t i = 0; i < to_read; ++i) {
            out[i] = buffer_[(tail + i) & kMask];
        }
        tail_.store((tail + to_read) & kMask, std::memory_order_release);
        return to_read;
    }

    void reset() noexcept {
        head_.store(0, std::memory_order_release);
        tail_.store(0, std::memory_order_release);
        cached_head_ = 0;
        cached_tail_ = 0;
        dropped_count_.store(0, std::memory_order_relaxed);
    }

    [[nodiscard]] size_t size_approx() const noexcept {
        const size_t head = head_.load(std::memory_order_acquire);
        const size_t tail = tail_.load(std::memory_order_acquire);
        return (head - tail) & kMask;
    }

    [[nodiscard]] bool empty() const noexcept {
        return head_.load(std::memory_order_acquire) == tail_.load(std::memory_order_acquire);
    }

    [[nodiscard]] static constexpr size_t capacity() noexcept { return Capacity - 1; }
    [[nodiscard]] uint64_t dropped_count() const noexcept { return dropped_count_.load(std::memory_order_relaxed); }

private:
    static constexpr size_t kMask = Capacity - 1;

    alignas(kCacheLineBytes) std::atomic<size_t> head_{0};
    size_t cached_tail_{0};

    alignas(kCacheLineBytes) std::atomic<size_t> tail_{0};
    size_t cached_head_{0};

    alignas(kCacheLineBytes) std::atomic<uint64_t> dropped_count_{0};
    alignas(kCacheLineBytes) std::array<T, Capacity> buffer_{};
};

// ------------------------------------------------------------------------------
// Variable-length lock-free byte ring (PCM audio, streamed UTF-8 tokens, IPC)
// ------------------------------------------------------------------------------
template <size_t CapacityBytes>
class SpscByteRing {
    static_assert(CapacityBytes >= 64, "SpscByteRing capacity must be >= 64");
    static_assert((CapacityBytes & (CapacityBytes - 1)) == 0, "CapacityBytes must be power of two");

public:
    SpscByteRing() noexcept = default;
    SpscByteRing(const SpscByteRing&) = delete;
    SpscByteRing& operator=(const SpscByteRing&) = delete;

    size_t write(const uint8_t* data, size_t len) noexcept {
        if (!data || len == 0) return 0;
        const size_t head = head_.load(std::memory_order_relaxed);
        const size_t tail = tail_.load(std::memory_order_acquire);
        const size_t free_space = (tail - head - 1) & kMask;
        const size_t to_write = len < free_space ? len : free_space;
        if (to_write == 0) return 0;

        const size_t first = (CapacityBytes - head) < to_write ? (CapacityBytes - head) : to_write;
        std::memcpy(buffer_.data() + head, data, first);
        if (to_write > first) {
            std::memcpy(buffer_.data(), data + first, to_write - first);
        }
        head_.store((head + to_write) & kMask, std::memory_order_release);
        return to_write;
    }

    size_t read(uint8_t* out, size_t max_len) noexcept {
        if (!out || max_len == 0) return 0;
        const size_t tail = tail_.load(std::memory_order_relaxed);
        const size_t head = head_.load(std::memory_order_acquire);
        const size_t avail = (head - tail) & kMask;
        const size_t to_read = max_len < avail ? max_len : avail;
        if (to_read == 0) return 0;

        const size_t first = (CapacityBytes - tail) < to_read ? (CapacityBytes - tail) : to_read;
        std::memcpy(out, buffer_.data() + tail, first);
        if (to_read > first) {
            std::memcpy(out + first, buffer_.data(), to_read - first);
        }
        tail_.store((tail + to_read) & kMask, std::memory_order_release);
        return to_read;
    }

    void reset() noexcept {
        head_.store(0, std::memory_order_release);
        tail_.store(0, std::memory_order_release);
    }

    [[nodiscard]] size_t readable_bytes() const noexcept {
        const size_t head = head_.load(std::memory_order_acquire);
        const size_t tail = tail_.load(std::memory_order_acquire);
        return (head - tail) & kMask;
    }

    [[nodiscard]] static constexpr size_t capacity() noexcept { return CapacityBytes - 1; }

private:
    static constexpr size_t kMask = CapacityBytes - 1;

    alignas(kCacheLineBytes) std::atomic<size_t> head_{0};
    alignas(kCacheLineBytes) std::atomic<size_t> tail_{0};
    alignas(kCacheLineBytes) std::array<uint8_t, CapacityBytes> buffer_{};
};

// Standard cross-cluster event payloads (POD / trivially copyable)
enum class BusEventKind : uint16_t {
    TokenChunk       = 1,
    ToolCallJson     = 2,
    AudioViseme      = 3,
    EmotionPulse     = 4,
    MemoryConsolidate= 5,
    ExtensionEvent   = 6,
    ThermalAlert     = 7,
    EndOfStream      = 8
};

struct BusEventPacket {
    BusEventKind kind{BusEventKind::TokenChunk};
    uint16_t length{0};
    uint32_t domain_mask{0};
    uint64_t timestamp_ns{0};
    uint8_t payload[240]{};
};

static_assert(sizeof(BusEventPacket) == 256, "BusEventPacket should align to 256 bytes");

} // namespace kizuna::rt
