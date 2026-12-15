// ==============================================================================
// KIZUNA v3.2 — binary_inspector_engine.cpp
// STRICTLY READ-ONLY Build Diagnostics & ELF/DWARF Inspector
// ==============================================================================

#include "binary_inspector_engine.h"
#include "checkpoint_manager.h"

#include <algorithm>
#include <cctype>
#include <cmath>
#include <cstdio>
#include <fcntl.h>
#include <sstream>
#include <sys/stat.h>
#include <unistd.h>
#include <vector>

#if defined(KIZUNA_HAS_CAPSTONE) && KIZUNA_HAS_CAPSTONE
#include <capstone/capstone.h>
#endif

#if defined(KIZUNA_HAS_CRYPTO) && KIZUNA_HAS_CRYPTO
#include <openssl/sha.h>
#endif

#if defined(KIZUNA_HAS_RUST_CORE) && KIZUNA_HAS_RUST_CORE
extern "C" {
    char*  kizuna_rust_inspect_elf_path(const char* path_ptr);
    double kizuna_rust_shannon_entropy(const uint8_t* data, size_t len);
    void   kizuna_rust_free_string(char* ptr);
}
#endif

namespace kizuna::inspector {

namespace {

double local_shannon_entropy(const uint8_t* data, size_t len) noexcept {
    if (!data || len == 0) return 0.0;
    uint64_t counts[256]{};
    for (size_t i = 0; i < len; ++i) counts[data[i]]++;
    const double total = static_cast<double>(len);
    double h = 0.0;
    for (uint64_t c : counts) {
        if (c > 0) {
            const double p = static_cast<double>(c) / total;
            h -= p * std::log2(p);
        }
    }
    return h;
}

std::vector<uint8_t> read_slice_readonly(const std::string& path, uint64_t offset, size_t max_len) {
    const int fd = ::open(path.c_str(), O_RDONLY | O_CLOEXEC);
    if (fd < 0) return {};
    if (offset > 0 && ::lseek(fd, static_cast<off_t>(offset), SEEK_SET) < 0) {
        ::close(fd);
        return {};
    }
    std::vector<uint8_t> buf(max_len);
    size_t got = 0;
    while (got < max_len) {
        const ssize_t r = ::read(fd, buf.data() + got, max_len - got);
        if (r <= 0) break;
        got += static_cast<size_t>(r);
    }
    ::close(fd);
    buf.resize(got);
    return buf;
}

} // namespace

BinaryInspectorEngine& BinaryInspectorEngine::instance() noexcept {
    static BinaryInspectorEngine inst;
    return inst;
}

std::string BinaryInspectorEngine::inspect_elf_file_json(const std::string& path) const {
#if defined(KIZUNA_HAS_RUST_CORE) && KIZUNA_HAS_RUST_CORE
    char* raw = kizuna_rust_inspect_elf_path(path.c_str());
    if (!raw) return "{\"error\":\"rust_inspect_null\"}";
    std::string json(raw);
    kizuna_rust_free_string(raw);
    return json;
#else
    const auto header = read_slice_readonly(path, 0, 64);
    if (header.size() < 20 || header[0] != 0x7F || header[1] != 'E' ||
        header[2] != 'L' || header[3] != 'F') {
        return "{\"error\":\"not_an_elf_or_unreadable\"}";
    }
    const bool is_64 = (header[4] == 2);
    const uint16_t e_machine = static_cast<uint16_t>(header[18]) |
                               (static_cast<uint16_t>(header[19]) << 8);
    const char* mach = (e_machine == 183) ? "aarch64" :
                       (e_machine == 40)  ? "arm" :
                       (e_machine == 62)  ? "x86_64" : "other";
    const std::string b3 = kizuna::safety::blake3_file_hex(path);
    std::ostringstream oss;
    oss << "{\"format\":\"ELF\",\"is_64bit\":" << (is_64 ? "true" : "false")
        << ",\"machine\":\"" << mach << "\",\"blake3\":\"" << b3
        << "\",\"note\":\"Full DWARF/symbol list activates when librog_rust_core.a is linked\"}";
    return oss.str();
#endif
}

DisasmResult BinaryInspectorEngine::disassemble_buffer(const uint8_t* bytes,
                                                       size_t len,
                                                       const std::string& arch,
                                                       uint64_t base_addr,
                                                       size_t max_instructions) const {
    DisasmResult res{};
    if (!bytes || len == 0) {
        res.error = "Empty buffer";
        return res;
    }

#if defined(KIZUNA_HAS_CAPSTONE) && KIZUNA_HAS_CAPSTONE
    csh handle = 0;
    cs_arch c_arch = CS_ARCH_ARM64;
    cs_mode c_mode = CS_MODE_ARM;
    if (arch == "arm") {
        c_arch = CS_ARCH_ARM;
        c_mode = CS_MODE_ARM;
    } else if (arch == "x86_64") {
        c_arch = CS_ARCH_X86;
        c_mode = CS_MODE_64;
    }
    if (cs_open(c_arch, c_mode, &handle) != CS_ERR_OK) {
        res.error = "cs_open failed";
        return res;
    }
    cs_insn* insn = nullptr;
    const size_t count = cs_disasm(handle, bytes, len, base_addr, max_instructions, &insn);
    std::ostringstream oss;
    for (size_t i = 0; i < count; ++i) {
        char line[256]{};
        std::snprintf(line, sizeof(line), "0x%08llx:  %-10s %s\n",
                      static_cast<unsigned long long>(insn[i].address),
                      insn[i].mnemonic,
                      insn[i].op_str);
        oss << line;
    }
    if (count > 0) cs_free(insn, count);
    cs_close(&handle);
    res.ok = true;
    res.instruction_count = count;
    res.text = oss.str();
#else
    (void)arch; (void)base_addr; (void)max_instructions;
    res.error = "Capstone not linked in this build";
#endif
    return res;
}

std::string BinaryInspectorEngine::hex_dump_file(const std::string& path,
                                                 uint64_t offset,
                                                 size_t length) const {
    const size_t clamped = std::min<size_t>(length, 4096);
    const auto data = read_slice_readonly(path, offset, clamped);
    if (data.empty()) return "[ERROR] Unable to read file slice";

    std::ostringstream oss;
    for (size_t i = 0; i < data.size(); i += 16) {
        char head[32]{};
        std::snprintf(head, sizeof(head), "%08llx  ", static_cast<unsigned long long>(offset + i));
        oss << head;
        std::string ascii;
        for (size_t j = 0; j < 16; ++j) {
            if (i + j < data.size()) {
                char byte_s[4]{};
                std::snprintf(byte_s, sizeof(byte_s), "%02x ", data[i + j]);
                oss << byte_s;
                const unsigned char ch = data[i + j];
                ascii.push_back(std::isprint(ch) ? static_cast<char>(ch) : '.');
            } else {
                oss << "   ";
            }
            if (j == 7) oss << " ";
        }
        oss << " |" << ascii << "|\n";
    }
    return oss.str();
}

double BinaryInspectorEngine::compute_file_entropy(const std::string& path) const {
    const auto data = read_slice_readonly(path, 0, 1024 * 1024);
    if (data.empty()) return 0.0;
#if defined(KIZUNA_HAS_RUST_CORE) && KIZUNA_HAS_RUST_CORE
    return kizuna_rust_shannon_entropy(data.data(), data.size());
#else
    return local_shannon_entropy(data.data(), data.size());
#endif
}

std::string BinaryInspectorEngine::compute_digests_json(const std::string& path) const {
    const std::string b3 = kizuna::safety::blake3_file_hex(path);
    std::string sha256_hex = "unavailable";

#if defined(KIZUNA_HAS_CRYPTO) && KIZUNA_HAS_CRYPTO
    const int fd = ::open(path.c_str(), O_RDONLY | O_CLOEXEC);
    if (fd >= 0) {
        SHA256_CTX ctx;
        SHA256_Init(&ctx);
        uint8_t buf[16384];
        ssize_t r;
        while ((r = ::read(fd, buf, sizeof(buf))) > 0) {
            SHA256_Update(&ctx, buf, static_cast<size_t>(r));
        }
        ::close(fd);
        uint8_t hash[SHA256_DIGEST_LENGTH]{};
        SHA256_Final(hash, &ctx);
        static constexpr char kHex[] = "0123456789abcdef";
        sha256_hex.resize(SHA256_DIGEST_LENGTH * 2);
        for (size_t i = 0; i < SHA256_DIGEST_LENGTH; ++i) {
            sha256_hex[i * 2] = kHex[(hash[i] >> 4) & 0x0F];
            sha256_hex[i * 2 + 1] = kHex[hash[i] & 0x0F];
        }
    }
#endif

    std::ostringstream oss;
    oss << "{\"blake3\":\"" << b3 << "\",\"sha256\":\"" << sha256_hex << "\"}";
    return oss.str();
}

} // namespace kizuna::inspector
