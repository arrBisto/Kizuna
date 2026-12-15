// ==============================================================================
// KIZUNA v3.2 — vault_sodium.cpp
// Hardware-Sealed Blind Vault (Android Keystore TEE KEK + XChaCha20-Poly1305)
// ==============================================================================

#include "vault_sodium.h"

#include <algorithm>
#include <cctype>
#include <chrono>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <ctime>
#include <fcntl.h>
#include <mutex>
#include <sstream>
#include <sys/mman.h>
#include <sys/stat.h>
#include <unistd.h>

#if defined(KIZUNA_HAS_SODIUM) && KIZUNA_HAS_SODIUM
#include <sodium.h>
#endif

#if defined(KIZUNA_HAS_CURL) && KIZUNA_HAS_CURL
#include <curl/curl.h>
#endif

#ifdef __ANDROID__
#include <android/log.h>
#define KIZUNA_VLT_LOGI(...) __android_log_print(ANDROID_LOG_INFO, "KizunaVault", __VA_ARGS__)
#define KIZUNA_VLT_LOGE(...) __android_log_print(ANDROID_LOG_ERROR, "KizunaVault", __VA_ARGS__)
#else
#define KIZUNA_VLT_LOGI(...) do {} while (0)
#define KIZUNA_VLT_LOGE(...) do {} while (0)
#endif

namespace kizuna::vault {

namespace {

constexpr uint32_t kVaultMagic   = 0x4B5A5654u; // "KZVT"
constexpr uint32_t kVaultVersion = 1u;
constexpr size_t   kKeyBytes     = 32u;
constexpr size_t   kNonceBytes   = 24u;
constexpr size_t   kTagBytes     = 16u;

std::mutex g_vault_mutex;

void secure_zero(void* ptr, size_t len) noexcept {
    if (!ptr || len == 0) return;
#if defined(KIZUNA_HAS_SODIUM) && KIZUNA_HAS_SODIUM
    sodium_memzero(ptr, len);
#else
    volatile uint8_t* p = static_cast<volatile uint8_t*>(ptr);
    while (len--) *p++ = 0;
#endif
}

void wipe_string(std::string& s) noexcept {
    if (!s.empty()) {
        secure_zero(s.data(), s.size());
        s.clear();
        s.shrink_to_fit();
    }
}

void append_u32(std::vector<uint8_t>& out, uint32_t v) {
    out.push_back(static_cast<uint8_t>(v & 0xFFu));
    out.push_back(static_cast<uint8_t>((v >> 8) & 0xFFu));
    out.push_back(static_cast<uint8_t>((v >> 16) & 0xFFu));
    out.push_back(static_cast<uint8_t>((v >> 24) & 0xFFu));
}

void append_u64(std::vector<uint8_t>& out, uint64_t v) {
    for (int i = 0; i < 8; ++i) {
        out.push_back(static_cast<uint8_t>((v >> (i * 8)) & 0xFFu));
    }
}

void append_str(std::vector<uint8_t>& out, const std::string& s) {
    append_u32(out, static_cast<uint32_t>(s.size()));
    out.insert(out.end(), s.begin(), s.end());
}

bool read_u32(const uint8_t* data, size_t total, size_t& off, uint32_t& out) noexcept {
    if (off + 4 > total) return false;
    out = static_cast<uint32_t>(data[off]) |
          (static_cast<uint32_t>(data[off + 1]) << 8) |
          (static_cast<uint32_t>(data[off + 2]) << 16) |
          (static_cast<uint32_t>(data[off + 3]) << 24);
    off += 4;
    return true;
}

bool read_u64(const uint8_t* data, size_t total, size_t& off, uint64_t& out) noexcept {
    if (off + 8 > total) return false;
    out = 0;
    for (int i = 0; i < 8; ++i) {
        out |= (static_cast<uint64_t>(data[off + i]) << (i * 8));
    }
    off += 8;
    return true;
}

bool read_str(const uint8_t* data, size_t total, size_t& off, std::string& out) {
    uint32_t len = 0;
    if (!read_u32(data, total, off, len)) return false;
    if (len > (1024u * 1024u) || off + len > total) return false;
    out.assign(reinterpret_cast<const char*>(data + off), len);
    off += len;
    return true;
}

#if defined(KIZUNA_HAS_CURL) && KIZUNA_HAS_CURL
size_t curl_write_cb(char* ptr, size_t size, size_t nmemb, void* userdata) {
    const size_t total = size * nmemb;
    auto* buf = static_cast<std::string*>(userdata);
    // Cap response size at 16MB to protect mobile RAM budgets
    if (buf->size() + total > (16u * 1024u * 1024u)) {
        return 0;
    }
    buf->append(ptr, total);
    return total;
}

BrokeredHttpResponse execute_curl_request(const std::string& url,
                                          const std::string& method,
                                          const std::string& content_type,
                                          const std::string& body,
                                          const std::vector<std::string>& extra_headers,
                                          const std::string& auth_header_line,
                                          long timeout_ms) {
    BrokeredHttpResponse resp{};
    const auto t0 = std::chrono::steady_clock::now();

    CURL* curl = curl_easy_init();
    if (!curl) {
        resp.error = "curl_easy_init failed";
        return resp;
    }

    struct curl_slist* headers = nullptr;
    if (!content_type.empty()) {
        std::string ct = "Content-Type: " + content_type;
        headers = curl_slist_append(headers, ct.c_str());
    }
    for (const auto& h : extra_headers) {
        if (!h.empty()) {
            headers = curl_slist_append(headers, h.c_str());
        }
    }
    if (!auth_header_line.empty()) {
        headers = curl_slist_append(headers, auth_header_line.c_str());
    }

    curl_easy_setopt(curl, CURLOPT_URL, url.c_str());
    curl_easy_setopt(curl, CURLOPT_HTTPHEADER, headers);
    curl_easy_setopt(curl, CURLOPT_WRITEFUNCTION, &curl_write_cb);
    curl_easy_setopt(curl, CURLOPT_WRITEDATA, &resp.body);
    curl_easy_setopt(curl, CURLOPT_FOLLOWLOCATION, 0L); // Block silent redirects that could leak auth headers
    curl_easy_setopt(curl, CURLOPT_SSL_VERIFYPEER, 1L);
    curl_easy_setopt(curl, CURLOPT_SSL_VERIFYHOST, 2L);
    curl_easy_setopt(curl, CURLOPT_TIMEOUT_MS, timeout_ms > 0 ? timeout_ms : 30000L);
    curl_easy_setopt(curl, CURLOPT_USERAGENT, "KIZUNA/3.2 (ROG-Phone-5s; arm64-v8a)");

    if (method == "POST") {
        curl_easy_setopt(curl, CURLOPT_POST, 1L);
        curl_easy_setopt(curl, CURLOPT_POSTFIELDS, body.c_str());
        curl_easy_setopt(curl, CURLOPT_POSTFIELDSIZE, static_cast<long>(body.size()));
    } else if (method == "PUT" || method == "PATCH" || method == "DELETE") {
        curl_easy_setopt(curl, CURLOPT_CUSTOMREQUEST, method.c_str());
        if (!body.empty()) {
            curl_easy_setopt(curl, CURLOPT_POSTFIELDS, body.c_str());
            curl_easy_setopt(curl, CURLOPT_POSTFIELDSIZE, static_cast<long>(body.size()));
        }
    }

    const CURLcode rc = curl_easy_perform(curl);
    curl_easy_getinfo(curl, CURLINFO_RESPONSE_CODE, &resp.status_code);
    if (rc != CURLE_OK) {
        resp.error = curl_easy_strerror(rc);
        resp.ok = false;
    } else {
        resp.ok = (resp.status_code >= 200 && resp.status_code < 300);
    }

    if (headers) curl_slist_free_all(headers);
    curl_easy_cleanup(curl);

    const auto t1 = std::chrono::steady_clock::now();
    resp.latency_ms = std::chrono::duration<double, std::milli>(t1 - t0).count();
    return resp;
}
#endif

} // namespace

VaultSodium& VaultSodium::instance() noexcept {
    static VaultSodium inst;
    return inst;
}

VaultSodium::~VaultSodium() {
    lock_and_wipe();
}

std::string VaultSodium::normalize_alias(const std::string& raw) {
    std::string s = raw;
    if (s.rfind("vault://", 0) != 0) {
        s = "vault://" + s;
    }
    std::transform(s.begin(), s.end(), s.begin(),
                   [](unsigned char c) { return static_cast<char>(std::tolower(c)); });
    return s;
}

bool VaultSodium::is_valid_https_url(const std::string& url) {
    return url.size() > 8 && url.rfind("https://", 0) == 0;
}

std::string VaultSodium::extract_host(const std::string& url) {
    const size_t scheme_end = url.find("://");
    const size_t start = (scheme_end == std::string::npos) ? 0 : scheme_end + 3;
    size_t end = url.find_first_of("/:?", start);
    if (end == std::string::npos) end = url.size();
    std::string host = url.substr(start, end - start);
    std::transform(host.begin(), host.end(), host.begin(),
                   [](unsigned char c) { return static_cast<char>(std::tolower(c)); });
    return host;
}

bool VaultSodium::init(const std::string& files_dir,
                       const uint8_t* master_key_32,
                       size_t key_len) noexcept {
    std::lock_guard<std::mutex> lock(g_vault_mutex);
    if (!master_key_32 || key_len != kKeyBytes) {
        KIZUNA_VLT_LOGE("Vault init requires exact 32-byte Keystore TEE key");
        return false;
    }

#if defined(KIZUNA_HAS_SODIUM) && KIZUNA_HAS_SODIUM
    if (sodium_init() < 0) {
        KIZUNA_VLT_LOGE("sodium_init() failed");
        return false;
    }
    if (!master_key_) {
        master_key_ = static_cast<uint8_t*>(sodium_malloc(kKeyBytes));
    }
#else
    KIZUNA_VLT_LOGE("libsodium unavailable: refusing unencrypted vault storage");
    return false;
#endif

    if (!master_key_) return false;
    ::mlock(master_key_, kKeyBytes);
    std::memcpy(master_key_, master_key_32, kKeyBytes);

    vault_path_ = files_dir + "/vault.bin";
    unlocked_ = true;

    struct stat st{};
    if (::stat(vault_path_.c_str(), &st) == 0 && st.st_size > 0) {
        if (!load_locked_unlocked()) {
            KIZUNA_VLT_LOGE("Failed to decrypt existing vault.bin");
            // Keep locked on integrity failure to avoid overwriting valid encrypted state
            secure_zero(master_key_, kKeyBytes);
            unlocked_ = false;
            return false;
        }
    }

    KIZUNA_VLT_LOGI("Vault unlocked (%zu aliases)", records_.size());
    return true;
}

void VaultSodium::lock_and_wipe() noexcept {
    std::lock_guard<std::mutex> lock(g_vault_mutex);
    for (auto& rec : records_) {
        wipe_string(rec.secret_value);
    }
    records_.clear();
    if (master_key_) {
        secure_zero(master_key_, kKeyBytes);
#if defined(KIZUNA_HAS_SODIUM) && KIZUNA_HAS_SODIUM
        sodium_free(master_key_);
#else
        ::munlock(master_key_, kKeyBytes);
        std::free(master_key_);
#endif
        master_key_ = nullptr;
    }
    unlocked_ = false;
}

bool VaultSodium::is_unlocked() const noexcept {
    std::lock_guard<std::mutex> lock(g_vault_mutex);
    return unlocked_;
}

bool VaultSodium::load_locked_unlocked() noexcept {
#if defined(KIZUNA_HAS_SODIUM) && KIZUNA_HAS_SODIUM
    const int fd = ::open(vault_path_.c_str(), O_RDONLY | O_CLOEXEC);
    if (fd < 0) return false;

    struct stat st{};
    if (::fstat(fd, &st) != 0 || st.st_size < static_cast<off_t>(8 + kNonceBytes + kTagBytes)) {
        ::close(fd);
        return false;
    }

    std::vector<uint8_t> blob(static_cast<size_t>(st.st_size));
    size_t read_total = 0;
    while (read_total < blob.size()) {
        const ssize_t r = ::read(fd, blob.data() + read_total, blob.size() - read_total);
        if (r <= 0) {
            ::close(fd);
            return false;
        }
        read_total += static_cast<size_t>(r);
    }
    ::close(fd);

    size_t off = 0;
    uint32_t magic = 0, version = 0;
    if (!read_u32(blob.data(), blob.size(), off, magic) ||
        !read_u32(blob.data(), blob.size(), off, version) ||
        magic != kVaultMagic || version != kVaultVersion) {
        return false;
    }

    const uint8_t* nonce = blob.data() + off;
    off += kNonceBytes;
    const uint8_t* ct = blob.data() + off;
    const size_t ct_len = blob.size() - off;
    if (ct_len < kTagBytes) return false;

    const size_t pt_max = ct_len - kTagBytes;
    std::vector<uint8_t> plaintext(pt_max);
    unsigned long long pt_len = 0;

    const int rc = crypto_aead_xchacha20poly1305_ietf_decrypt(
        plaintext.data(), &pt_len,
        nullptr,
        ct, ct_len,
        blob.data(), 8, // Authenticate magic + version header as AAD
        nonce,
        master_key_);

    if (rc != 0) {
        secure_zero(plaintext.data(), plaintext.size());
        return false;
    }

    records_.clear();
    size_t p_off = 0;
    uint32_t count = 0;
    if (!read_u32(plaintext.data(), pt_len, p_off, count) || count > 4096u) {
        secure_zero(plaintext.data(), plaintext.size());
        return false;
    }

    for (uint32_t i = 0; i < count; ++i) {
        SecretRecord rec{};
        if (!read_str(plaintext.data(), pt_len, p_off, rec.alias) ||
            !read_str(plaintext.data(), pt_len, p_off, rec.header_name) ||
            !read_str(plaintext.data(), pt_len, p_off, rec.header_prefix) ||
            !read_str(plaintext.data(), pt_len, p_off, rec.allowed_host) ||
            !read_str(plaintext.data(), pt_len, p_off, rec.secret_value) ||
            !read_u64(plaintext.data(), pt_len, p_off, rec.updated_at_sec)) {
            wipe_string(rec.secret_value);
            secure_zero(plaintext.data(), plaintext.size());
            return false;
        }
        records_.push_back(std::move(rec));
    }

    secure_zero(plaintext.data(), plaintext.size());
    return true;
#else
    return false;
#endif
}

bool VaultSodium::save_locked_unlocked() const noexcept {
#if defined(KIZUNA_HAS_SODIUM) && KIZUNA_HAS_SODIUM
    if (!master_key_ || vault_path_.empty()) return false;

    std::vector<uint8_t> plaintext;
    plaintext.reserve(512 + records_.size() * 128);
    append_u32(plaintext, static_cast<uint32_t>(records_.size()));
    for (const auto& rec : records_) {
        append_str(plaintext, rec.alias);
        append_str(plaintext, rec.header_name);
        append_str(plaintext, rec.header_prefix);
        append_str(plaintext, rec.allowed_host);
        append_str(plaintext, rec.secret_value);
        append_u64(plaintext, rec.updated_at_sec);
    }

    uint8_t aad[8]{};
    std::vector<uint8_t> file_buf;
    append_u32(file_buf, kVaultMagic);
    append_u32(file_buf, kVaultVersion);
    std::memcpy(aad, file_buf.data(), 8);

    uint8_t nonce[kNonceBytes]{};
    randombytes_buf(nonce, kNonceBytes);
    file_buf.insert(file_buf.end(), nonce, nonce + kNonceBytes);

    const size_t ct_offset = file_buf.size();
    file_buf.resize(ct_offset + plaintext.size() + kTagBytes);
    unsigned long long ct_len = 0;

    crypto_aead_xchacha20poly1305_ietf_encrypt(
        file_buf.data() + ct_offset, &ct_len,
        plaintext.data(), plaintext.size(),
        aad, sizeof(aad),
        nullptr,
        nonce,
        master_key_);

    secure_zero(plaintext.data(), plaintext.size());
    file_buf.resize(ct_offset + static_cast<size_t>(ct_len));

    const std::string tmp_path = vault_path_ + ".tmp";
    const int fd = ::open(tmp_path.c_str(), O_WRONLY | O_CREAT | O_TRUNC | O_CLOEXEC, 0600);
    if (fd < 0) return false;

    size_t written = 0;
    while (written < file_buf.size()) {
        const ssize_t w = ::write(fd, file_buf.data() + written, file_buf.size() - written);
        if (w <= 0) {
            ::close(fd);
            ::unlink(tmp_path.c_str());
            return false;
        }
        written += static_cast<size_t>(w);
    }
    const bool synced = (::fsync(fd) == 0);
    ::close(fd);
    if (!synced || ::rename(tmp_path.c_str(), vault_path_.c_str()) != 0) {
        ::unlink(tmp_path.c_str());
        return false;
    }
    return true;
#else
    return false;
#endif
}

bool VaultSodium::store_secret(const std::string& alias,
                               const char* secret_utf8,
                               size_t secret_len,
                               const std::string& header_name,
                               const std::string& header_prefix,
                               const std::string& allowed_host) noexcept {
    std::lock_guard<std::mutex> lock(g_vault_mutex);
    if (!unlocked_ || !secret_utf8 || secret_len == 0) return false;

    const std::string norm = normalize_alias(alias);
    std::string host = allowed_host;
    std::transform(host.begin(), host.end(), host.begin(),
                   [](unsigned char c) { return static_cast<char>(std::tolower(c)); });

    const uint64_t now = static_cast<uint64_t>(::time(nullptr));
    auto it = std::find_if(records_.begin(), records_.end(),
                           [&](const SecretRecord& r) { return r.alias == norm; });
    if (it != records_.end()) {
        wipe_string(it->secret_value);
        it->secret_value.assign(secret_utf8, secret_len);
        it->header_name = header_name;
        it->header_prefix = header_prefix;
        it->allowed_host = host;
        it->updated_at_sec = now;
    } else {
        SecretRecord rec{};
        rec.alias = norm;
        rec.header_name = header_name;
        rec.header_prefix = header_prefix;
        rec.allowed_host = host;
        rec.secret_value.assign(secret_utf8, secret_len);
        rec.updated_at_sec = now;
        records_.push_back(std::move(rec));
    }
    return save_locked_unlocked();
}

bool VaultSodium::delete_secret(const std::string& alias) noexcept {
    std::lock_guard<std::mutex> lock(g_vault_mutex);
    if (!unlocked_) return false;
    const std::string norm = normalize_alias(alias);
    auto it = std::find_if(records_.begin(), records_.end(),
                           [&](const SecretRecord& r) { return r.alias == norm; });
    if (it == records_.end()) return false;
    wipe_string(it->secret_value);
    records_.erase(it);
    return save_locked_unlocked();
}

bool VaultSodium::has_alias(const std::string& alias) const noexcept {
    std::lock_guard<std::mutex> lock(g_vault_mutex);
    const std::string norm = normalize_alias(alias);
    return std::any_of(records_.begin(), records_.end(),
                       [&](const SecretRecord& r) { return r.alias == norm; });
}

std::vector<VaultAliasInfo> VaultSodium::list_aliases() const {
    std::lock_guard<std::mutex> lock(g_vault_mutex);
    std::vector<VaultAliasInfo> out;
    out.reserve(records_.size());
    for (const auto& r : records_) {
        out.push_back(VaultAliasInfo{
            r.alias, r.header_name, r.header_prefix, r.allowed_host, r.updated_at_sec
        });
    }
    return out;
}

bool VaultSodium::with_secret_scoped(
    const std::string& alias,
    const std::function<void(const char* secret, size_t len)>& fn) const {
    std::string temp_copy;
    {
        std::lock_guard<std::mutex> lock(g_vault_mutex);
        if (!unlocked_) return false;
        const std::string norm = normalize_alias(alias);
        auto it = std::find_if(records_.begin(), records_.end(),
                               [&](const SecretRecord& r) { return r.alias == norm; });
        if (it == records_.end()) return false;
        temp_copy = it->secret_value;
    }
    fn(temp_copy.data(), temp_copy.size());
    wipe_string(temp_copy);
    return true;
}

BrokeredHttpResponse VaultSodium::brokered_http_request(
    const std::string& vault_alias,
    const std::string& url,
    const std::string& method,
    const std::string& content_type,
    const std::string& body,
    const std::vector<std::string>& extra_headers,
    long timeout_ms) const {
    BrokeredHttpResponse resp{};
    if (!is_valid_https_url(url)) {
        resp.error = "Vault broker strictly requires https:// URL";
        return resp;
    }

    std::string auth_line;
    {
        std::lock_guard<std::mutex> lock(g_vault_mutex);
        if (!unlocked_) {
            resp.error = "Vault is locked";
            return resp;
        }
        const std::string norm = normalize_alias(vault_alias);
        auto it = std::find_if(records_.begin(), records_.end(),
                               [&](const SecretRecord& r) { return r.alias == norm; });
        if (it == records_.end()) {
            resp.error = "Vault alias not found: " + norm;
            return resp;
        }
        if (!it->allowed_host.empty()) {
            const std::string req_host = extract_host(url);
            if (req_host != it->allowed_host) {
                resp.error = "Host mismatch blocked by vault pin: " + req_host;
                return resp;
            }
        }
        auth_line.reserve(it->header_name.size() + it->header_prefix.size() + it->secret_value.size() + 4);
        auth_line = it->header_name + ": " + it->header_prefix + it->secret_value;
    }

#if defined(KIZUNA_HAS_CURL) && KIZUNA_HAS_CURL
    resp = execute_curl_request(url, method, content_type, body, extra_headers, auth_line, timeout_ms);
#else
    (void)method; (void)content_type; (void)body; (void)extra_headers; (void)timeout_ms;
    resp.error = "libcurl unavailable in this build";
#endif

    // Guarantee immediate plaintext header zeroization in RAM
    wipe_string(auth_line);
    return resp;
}

BrokeredHttpResponse VaultSodium::public_http_request(
    const std::string& url,
    const std::string& method,
    const std::string& content_type,
    const std::string& body,
    const std::vector<std::string>& extra_headers,
    long timeout_ms) {
#if defined(KIZUNA_HAS_CURL) && KIZUNA_HAS_CURL
    return execute_curl_request(url, method, content_type, body, extra_headers, "", timeout_ms);
#else
    (void)url; (void)method; (void)content_type; (void)body; (void)extra_headers; (void)timeout_ms;
    BrokeredHttpResponse resp{};
    resp.error = "libcurl unavailable in this build";
    return resp;
#endif
}

} // namespace kizuna::vault
