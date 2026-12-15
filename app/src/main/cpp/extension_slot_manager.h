#pragma once

// ==============================================================================
// KIZUNA v3.2 — extension_slot_manager.h
// Scans applicationInfo.nativeLibraryDir for bundled libkizuna_ext_*.so modules
// and exposes the brokered zero-secret KizunaHostApi.
// ==============================================================================

#include "kizuna_ext_abi.h"

#include <string>
#include <vector>

namespace kizuna::ext {

struct LoadedExtensionInfo {
    std::string ext_id;
    std::string display_name;
    std::string version;
    std::string description;
    std::string so_path;
    uint32_t    domain_mask = 0;
    bool        enabled = true;
};

class ExtensionSlotManager {
public:
    static ExtensionSlotManager& instance() noexcept;

    // Scans ONLY the read-only nativeLibraryDir supplied by Android runtime.
    size_t scan_and_load_bundled(const std::string& native_library_dir);
    void shutdown_all() noexcept;

    bool set_enabled(const std::string& ext_id, bool enabled);
    bool exec_extension(const std::string& ext_id,
                        const std::string& action_json,
                        std::string& out_json);

    std::vector<LoadedExtensionInfo> list_extensions() const;
    std::string list_extensions_json() const;

private:
    ExtensionSlotManager() = default;
    ~ExtensionSlotManager();

    struct HandleRecord {
        LoadedExtensionInfo info;
        void*               dl_handle = nullptr;
        KizunaExtExecFn     exec_fn = nullptr;
        KizunaExtShutdownFn shutdown_fn = nullptr;
    };

    std::vector<HandleRecord> loaded_;
    KizunaHostApi host_api_{};
};

} // namespace kizuna::ext
