// ==============================================================================
// KIZUNA v3.2 — extension_slot_manager.cpp
// Scans applicationInfo.nativeLibraryDir for bundled libkizuna_ext_*.so modules
// ==============================================================================

#include "extension_slot_manager.h"
#include "hippocampus_rag.h"
#include "swarm_scheduler.h"
#include "vault_sodium.h"

#include <algorithm>
#include <cstring>
#include <dirent.h>
#include <dlfcn.h>
#include <mutex>
#include <sstream>

#ifdef __ANDROID__
#include <android/log.h>
#define KIZUNA_EXT_LOGI(...) __android_log_print(ANDROID_LOG_INFO, "KizunaExt", __VA_ARGS__)
#define KIZUNA_EXT_LOGW(...) __android_log_print(ANDROID_LOG_WARN, "KizunaExt", __VA_ARGS__)
#else
#define KIZUNA_EXT_LOGI(...) do {} while (0)
#define KIZUNA_EXT_LOGW(...) do {} while (0)
#endif

namespace kizuna::ext {

namespace {

std::mutex g_ext_mutex;

bool starts_with(const std::string& s, const std::string& p) {
    return s.size() >= p.size() && s.compare(0, p.size(), p) == 0;
}

bool ends_with(const std::string& s, const std::string& suf) {
    return s.size() >= suf.size() && s.compare(s.size() - suf.size(), suf.size(), suf) == 0;
}

int host_scratchpad_write(void* /*ctx*/, const char* slot_type, const char* key, const char* val) {
    if (!slot_type || !key || !val) return -1;
    return kizuna::swarm::SwarmScheduler::instance().write_blackboard_slot(slot_type, key, val) ? 0 : -1;
}

int host_rag_query(void* /*ctx*/, const char* query, uint32_t domain_mask,
                   uint32_t top_k, char* out_buf, size_t out_cap) {
    if (!query || !out_buf || out_cap == 0) return -1;
    const auto hits = kizuna::memory::HippocampusRag::instance().search_hybrid(
        query, domain_mask, std::min<size_t>(top_k, 10));
    std::ostringstream oss;
    oss << "[";
    for (size_t i = 0; i < hits.size(); ++i) {
        if (i > 0) oss << ",";
        oss << "{\"title\":\"" << hits[i].title << "\",\"score\":" << hits[i].fused_score << "}";
    }
    oss << "]";
    const std::string json = oss.str();
    const size_t copy_len = std::min(json.size(), out_cap - 1);
    std::memcpy(out_buf, json.data(), copy_len);
    out_buf[copy_len] = '\0';
    return static_cast<int>(copy_len);
}

int host_spsc_emit(void* /*ctx*/, uint16_t kind, const uint8_t* data, uint16_t len) {
    if (!data && len > 0) return -1;
    return kizuna::swarm::SwarmScheduler::instance().emit_bus_event(kind, data, len) ? 0 : -1;
}

int host_brokered_http(void* /*ctx*/,
                       const char* vault_alias,
                       const char* url,
                       const char* method,
                       const char* content_type,
                       const char* body_utf8,
                       char* out_body_buf,
                       size_t out_body_cap,
                       int32_t* out_http_status) {
    if (!vault_alias || !url) return -1;
    const auto resp = kizuna::vault::VaultSodium::instance().brokered_http_request(
        vault_alias,
        url,
        method ? method : "POST",
        content_type ? content_type : "application/json",
        body_utf8 ? body_utf8 : "");
    if (out_http_status) *out_http_status = static_cast<int32_t>(resp.status_code);
    if (out_body_buf && out_body_cap > 0) {
        const std::string& src = resp.ok ? resp.body : (resp.error.empty() ? resp.body : resp.error);
        const size_t copy_len = std::min(src.size(), out_body_cap - 1);
        std::memcpy(out_body_buf, src.data(), copy_len);
        out_body_buf[copy_len] = '\0';
    }
    return resp.ok ? 0 : -2;
}

void host_log_msg(void* /*ctx*/, int level, const char* msg) {
    if (!msg) return;
    if (level >= 2) KIZUNA_EXT_LOGW("[EXT] %s", msg);
    else KIZUNA_EXT_LOGI("[EXT] %s", msg);
}

} // namespace

ExtensionSlotManager& ExtensionSlotManager::instance() noexcept {
    static ExtensionSlotManager inst;
    return inst;
}

ExtensionSlotManager::~ExtensionSlotManager() {
    shutdown_all();
}

size_t ExtensionSlotManager::scan_and_load_bundled(const std::string& native_library_dir) {
    shutdown_all();
    if (native_library_dir.empty()) return 0;

    std::lock_guard<std::mutex> lock(g_ext_mutex);
    host_api_.abi_version = KIZUNA_EXT_ABI_VERSION;
    host_api_.host_ctx = this;
    host_api_.scratchpad_write = &host_scratchpad_write;
    host_api_.rag_query = &host_rag_query;
    host_api_.spsc_emit = &host_spsc_emit;
    host_api_.brokered_http_request = &host_brokered_http;
    host_api_.log_message = &host_log_msg;

    DIR* dir = ::opendir(native_library_dir.c_str());
    if (!dir) return 0;

    size_t count = 0;
    struct dirent* ent = nullptr;
    while ((ent = ::readdir(dir)) != nullptr) {
        const std::string fname = ent->d_name;
        // Strict allow-pattern: only bundled libkizuna_ext_*.so inside read-only nativeLibraryDir
        if (!starts_with(fname, "libkizuna_ext_") || !ends_with(fname, ".so")) {
            continue;
        }
        const std::string full_path = native_library_dir + "/" + fname;
        void* handle = ::dlopen(full_path.c_str(), RTLD_NOW | RTLD_LOCAL);
        if (!handle) {
            KIZUNA_EXT_LOGW("dlopen failed for %s: %s", fname.c_str(), ::dlerror());
            continue;
        }

        auto manifest_fn = reinterpret_cast<KizunaExtManifestFn>(::dlsym(handle, "kizuna_ext_manifest"));
        auto init_fn     = reinterpret_cast<KizunaExtInitFn>(::dlsym(handle, "kizuna_ext_init"));
        auto exec_fn     = reinterpret_cast<KizunaExtExecFn>(::dlsym(handle, "kizuna_ext_exec"));
        auto shutdown_fn = reinterpret_cast<KizunaExtShutdownFn>(::dlsym(handle, "kizuna_ext_shutdown"));

        if (!manifest_fn || !init_fn || !exec_fn || !shutdown_fn) {
            KIZUNA_EXT_LOGW("Extension %s missing required C-ABI symbols", fname.c_str());
            ::dlclose(handle);
            continue;
        }

        const KizunaExtManifest* mf = manifest_fn();
        if (!mf || mf->abi_version != KIZUNA_EXT_ABI_VERSION || !mf->ext_id) {
            KIZUNA_EXT_LOGW("Extension %s ABI version mismatch", fname.c_str());
            ::dlclose(handle);
            continue;
        }

        if (init_fn(&host_api_) != 0) {
            KIZUNA_EXT_LOGW("Extension %s init failed", mf->ext_id);
            ::dlclose(handle);
            continue;
        }

        HandleRecord rec{};
        rec.info.ext_id = mf->ext_id;
        rec.info.display_name = mf->display_name ? mf->display_name : mf->ext_id;
        rec.info.version = mf->version ? mf->version : "1.0.0";
        rec.info.description = mf->description ? mf->description : "";
        rec.info.so_path = full_path;
        rec.info.domain_mask = mf->domain_mask;
        rec.info.enabled = true;
        rec.dl_handle = handle;
        rec.exec_fn = exec_fn;
        rec.shutdown_fn = shutdown_fn;
        loaded_.push_back(std::move(rec));
        ++count;
        KIZUNA_EXT_LOGI("Loaded bundled extension %s (%s)", mf->ext_id, fname.c_str());
    }
    ::closedir(dir);
    return count;
}

void ExtensionSlotManager::shutdown_all() noexcept {
    std::lock_guard<std::mutex> lock(g_ext_mutex);
    for (auto& rec : loaded_) {
        if (rec.shutdown_fn) rec.shutdown_fn();
        if (rec.dl_handle) ::dlclose(rec.dl_handle);
    }
    loaded_.clear();
}

bool ExtensionSlotManager::set_enabled(const std::string& ext_id, bool enabled) {
    std::lock_guard<std::mutex> lock(g_ext_mutex);
    for (auto& rec : loaded_) {
        if (rec.info.ext_id == ext_id) {
            rec.info.enabled = enabled;
            return true;
        }
    }
    return false;
}

bool ExtensionSlotManager::exec_extension(const std::string& ext_id,
                                          const std::string& action_json,
                                          std::string& out_json) {
    std::lock_guard<std::mutex> lock(g_ext_mutex);
    for (auto& rec : loaded_) {
        if (rec.info.ext_id == ext_id) {
            if (!rec.info.enabled || !rec.exec_fn) {
                out_json = "{\"error\":\"extension_disabled\"}";
                return false;
            }
            std::vector<char> buf(64 * 1024, '\0');
            const int rc = rec.exec_fn(action_json.c_str(), buf.data(), buf.size());
            out_json.assign(buf.data());
            return rc == 0;
        }
    }
    out_json = "{\"error\":\"extension_not_found\"}";
    return false;
}

std::vector<LoadedExtensionInfo> ExtensionSlotManager::list_extensions() const {
    std::lock_guard<std::mutex> lock(g_ext_mutex);
    std::vector<LoadedExtensionInfo> out;
    out.reserve(loaded_.size());
    for (const auto& rec : loaded_) out.push_back(rec.info);
    return out;
}

std::string ExtensionSlotManager::list_extensions_json() const {
    const auto list = list_extensions();
    std::ostringstream oss;
    oss << "[";
    for (size_t i = 0; i < list.size(); ++i) {
        if (i > 0) oss << ",";
        const auto& e = list[i];
        oss << "{\"id\":\"" << e.ext_id
            << "\",\"name\":\"" << e.display_name
            << "\",\"version\":\"" << e.version
            << "\",\"description\":\"" << e.description
            << "\",\"enabled\":" << (e.enabled ? "true" : "false") << "}";
    }
    oss << "]";
    return oss.str();
}

} // namespace kizuna::ext
