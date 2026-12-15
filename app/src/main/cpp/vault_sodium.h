#pragma once

// ==============================================================================
// KIZUNA v3.2 — vault_sodium.h
// Hardware-Sealed Blind Vault (Android Keystore TEE KEK + XChaCha20-Poly1305)
// ZERO-SECRET BOUNDARY:
//   - LLM, Lua plugins, and bundled native extensions ONLY ever see alias strings
//     such as "vault://github_oauth" or "vault://deepseek_key".
//   - Decrypted secrets live briefly in mlock()'d RAM inside librog_brain.so,
//     are injected into HTTPS headers inside libcurl, and wiped via sodium_memzero().
// ==============================================================================

#include <cstddef>
#include <cstdint>
#include <functional>
#include <string>
#include <vector>

namespace kizuna::vault {

struct VaultAliasInfo {
    std::string alias;
    std::string header_name;   // e.g. "Authorization"
    std::string header_prefix; // e.g. "Bearer "
    std::string allowed_host;  // Optional host pin (e.g. "api.github.com")
    uint64_t    updated_at_sec = 0;
};

struct BrokeredHttpResponse {
    long        status_code = 0;
    std::string body;
    std::string error;
    double      latency_ms = 0.0;
    bool        ok = false;
};

class VaultSodium {
public:
    static VaultSodium& instance() noexcept;

    // Initializes vault.bin storage using a 32-byte Keystore-sealed master key (KEK).
    // The master key is copied into mlock()'d memory and should be wiped by caller afterwards.
    bool init(const std::string& files_dir, const uint8_t* master_key_32, size_t key_len) noexcept;
    void lock_and_wipe() noexcept;
    [[nodiscard]] bool is_unlocked() const noexcept;

    // Stores or updates a secret under a normalized alias (e.g. "vault://deepseek_key").
    // header_name defaults to "Authorization", header_prefix defaults to "Bearer ".
    bool store_secret(const std::string& alias,
                      const char* secret_utf8,
                      size_t secret_len,
                      const std::string& header_name = "Authorization",
                      const std::string& header_prefix = "Bearer ",
                      const std::string& allowed_host = "") noexcept;

    bool delete_secret(const std::string& alias) noexcept;
    bool has_alias(const std::string& alias) const noexcept;
    std::vector<VaultAliasInfo> list_aliases() const;

    // Blind brokered HTTPS proxy: injects the secret TLS header inside libcurl
    // while strictly preventing plaintext from leaving VaultSodium.
    // Enforces https:// scheme and optional allowed_host pinning.
    BrokeredHttpResponse brokered_http_request(
        const std::string& vault_alias,
        const std::string& url,
        const std::string& method = "POST",
        const std::string& content_type = "application/json",
        const std::string& body = "",
        const std::vector<std::string>& extra_headers = {},
        long timeout_ms = 30000) const;

    // Unauthenticated HTTPS request helper (for OAuth Device Flow initiation/polling)
    static BrokeredHttpResponse public_http_request(
        const std::string& url,
        const std::string& method = "GET",
        const std::string& content_type = "application/json",
        const std::string& body = "",
        const std::vector<std::string>& extra_headers = {},
        long timeout_ms = 20000);

    // Strictly internal to librog_brain.so (e.g. libgit2 credential callback).
    // NEVER exposed via kizuna_ext_abi.h, JNI, Lua, or LLM tool outputs.
    bool with_secret_scoped(const std::string& alias,
                            const std::function<void(const char* secret, size_t len)>& fn) const;

    static std::string normalize_alias(const std::string& raw);
    static bool is_valid_https_url(const std::string& url);
    static std::string extract_host(const std::string& url);

private:
    VaultSodium() = default;
    ~VaultSodium();

    bool load_locked_unlocked() noexcept;
    bool save_locked_unlocked() const noexcept;

    struct SecretRecord {
        std::string alias;
        std::string header_name;
        std::string header_prefix;
        std::string allowed_host;
        std::string secret_value; // Held only in memory while unlocked; wiped via sodium_memzero
        uint64_t    updated_at_sec = 0;
    };

    std::string vault_path_;
    uint8_t*    master_key_ = nullptr; // mlock()'d 32-byte key
    bool        unlocked_ = false;
    std::vector<SecretRecord> records_;
};

} // namespace kizuna::vault
