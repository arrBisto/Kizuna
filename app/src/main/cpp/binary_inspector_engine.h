#pragma once

// ==============================================================================
// KIZUNA v3.2 — binary_inspector_engine.h
// STRICTLY READ-ONLY Build Diagnostics & ELF/DWARF Inspector
// Inspects compiled C++, Rust, and Godot GDExtension (.so) libraries via
// Rust goblin/object (librog_rust_core.a), Capstone disassembly, SHA-256,
// BLAKE3 checksums, Shannon entropy, and hex/ASCII viewing.
// ==============================================================================

#include <cstddef>
#include <cstdint>
#include <string>

namespace kizuna::inspector {

struct DisasmResult {
    bool        ok = false;
    std::string text;
    size_t      instruction_count = 0;
    std::string error;
};

class BinaryInspectorEngine {
public:
    static BinaryInspectorEngine& instance() noexcept;

    // Read-only ELF/DWARF JSON report via librog_rust_core.a (goblin + object)
    std::string inspect_elf_file_json(const std::string& path) const;

    // Read-only ARM64 / ARM / x86_64 disassembly view via Capstone
    DisasmResult disassemble_buffer(const uint8_t* bytes,
                                    size_t len,
                                    const std::string& arch = "arm64",
                                    uint64_t base_addr = 0x1000,
                                    size_t max_instructions = 64) const;

    // Read-only formatted hex + ASCII view of a file slice
    std::string hex_dump_file(const std::string& path, uint64_t offset, size_t length = 256) const;

    // Computes Shannon entropy [0.0..8.0] for checking section compression/packing
    double compute_file_entropy(const std::string& path) const;

    // Verifies BLAKE3 & SHA-256 integrity digests of a compiled artifact
    std::string compute_digests_json(const std::string& path) const;

private:
    BinaryInspectorEngine() = default;
};

} // namespace kizuna::inspector
