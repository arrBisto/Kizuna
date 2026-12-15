#pragma once

// ==============================================================================
// KIZUNA v3.2 — container_manager.h
// Standard Debian 12 ARM64 Developer proot Workstation, Isolated Build/Test Sandbox,
// Custom Rootfs Importer (.tar.xz / .tar.gz / HTTPS URL) & 6-Step First-Boot Wizard
// ==============================================================================

#include <cstdint>
#include <functional>
#include <string>
#include <vector>

namespace kizuna::container {

struct ContainerProfile {
    std::string id;
    std::string display_name;
    std::string rootfs_path;
    bool        allow_network = true;
    bool        mount_sdcard = false;
    bool        read_only_host = true;
    int32_t     memory_limit_mb = 2048;
    int32_t     cpu_limit_sec = 120;
};

struct CommandExecResult {
    bool        ok = false;
    int         exit_code = -1;
    std::string output;
    std::string error;
};

using SetupProgressCallback = std::function<void(int percent, const std::string& step_label, const std::string& detail)>;

struct SetupOptions {
    bool seed_assets = true;
    bool install_debian_rootfs = true;
    bool install_dev_toolchains = true;
    bool install_blender_godot_ecc = true;
    bool download_avatar_and_voices = true;
    bool index_rag_and_cache = true;
};

class ContainerManager {
public:
    static ContainerManager& instance() noexcept;

    bool init(const std::string& files_dir, const std::string& native_library_dir) noexcept;

    // 6-step automated First-Boot Setup Wizard pipeline (runs on Efficiency Cores 0–3)
    bool run_first_boot_setup(const SetupOptions& opts, SetupProgressCallback on_progress);

    // Executes a command inside main Debian 12 workstation or resource-capped Build Sandbox
    CommandExecResult exec_in_container(const std::string& container_id,
                                        const std::string& shell_command,
                                        int timeout_sec = 60);

    // Custom ARM64 Rootfs Importer (.tar.xz / .tar.gz local archive via libarchive)
    bool import_rootfs_archive(const std::string& archive_path,
                               const std::string& container_id,
                               const std::string& display_name,
                               bool allow_network,
                               bool mount_sdcard,
                               std::string& out_error);

    // Downloads an archive/asset over HTTPS via libcurl
    bool download_file_https(const std::string& url,
                             const std::string& dest_path,
                             std::string& out_error) const;

    // Resets the isolated build/test sandbox cleanly
    bool reset_build_sandbox();

    std::vector<ContainerProfile> list_containers() const;
    std::string list_containers_json() const;
    std::vector<std::string> scan_local_gguf_models(const std::string& download_dir) const;

private:
    ContainerManager() = default;
    bool extract_archive_libarchive(const std::string& archive_path,
                                    const std::string& dest_dir,
                                    std::string& out_error) const;
    void write_resolv_conf(const std::string& rootfs_dir) const;

    std::string files_dir_;
    std::string native_lib_dir_;
    std::string proot_bin_path_;
    std::vector<ContainerProfile> containers_;
};

} // namespace kizuna::container
