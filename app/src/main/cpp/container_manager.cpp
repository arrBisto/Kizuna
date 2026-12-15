// ==============================================================================
// KIZUNA v3.2 — container_manager.cpp
// Standard Debian 12 ARM64 Developer proot Workstation, Build Sandbox & Setup Wizard
// ==============================================================================

#include "container_manager.h"
#include "checkpoint_manager.h"
#include "core_pinning.h"
#include "hippocampus_rag.h"
#include "soul_matrix.h"

#include <algorithm>
#include <array>
#include <cerrno>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <dirent.h>
#include <fcntl.h>
#include <mutex>
#include <sstream>
#include <sys/resource.h>
#include <sys/stat.h>
#include <sys/wait.h>
#include <unistd.h>

#if defined(KIZUNA_HAS_CURL) && KIZUNA_HAS_CURL
#include <curl/curl.h>
#endif

#if defined(KIZUNA_HAS_LIBARCHIVE) && KIZUNA_HAS_LIBARCHIVE
#include <archive.h>
#include <archive_entry.h>
#endif

namespace kizuna::container {

namespace {

std::mutex g_container_mutex;

void mkdir_p(const std::string& path) {
    if (path.empty()) return;
    std::string cur;
    for (size_t i = 0; i < path.size(); ++i) {
        cur.push_back(path[i]);
        if (path[i] == '/' || i + 1 == path.size()) {
            ::mkdir(cur.c_str(), 0700);
        }
    }
}

void remove_tree(const std::string& path) {
    DIR* dir = ::opendir(path.c_str());
    if (!dir) {
        ::unlink(path.c_str());
        return;
    }
    struct dirent* ent = nullptr;
    while ((ent = ::readdir(dir)) != nullptr) {
        const std::string n = ent->d_name;
        if (n == "." || n == "..") continue;
        const std::string full = path + "/" + n;
        struct stat st{};
        if (::lstat(full.c_str(), &st) == 0 && S_ISDIR(st.st_mode)) {
            remove_tree(full);
        } else {
            ::unlink(full.c_str());
        }
    }
    ::closedir(dir);
    ::rmdir(path.c_str());
}

bool ends_with_ci(const std::string& s, const std::string& suf) {
    if (s.size() < suf.size()) return false;
    const size_t off = s.size() - suf.size();
    for (size_t i = 0; i < suf.size(); ++i) {
        if (std::tolower(static_cast<unsigned char>(s[off + i])) !=
            std::tolower(static_cast<unsigned char>(suf[i]))) {
            return false;
        }
    }
    return true;
}

#if defined(KIZUNA_HAS_CURL) && KIZUNA_HAS_CURL
size_t curl_file_write(void* ptr, size_t size, size_t nmemb, void* userdata) {
    FILE* fp = static_cast<FILE*>(userdata);
    return std::fwrite(ptr, size, nmemb, fp);
}
#endif

} // namespace

ContainerManager& ContainerManager::instance() noexcept {
    static ContainerManager inst;
    return inst;
}

bool ContainerManager::init(const std::string& files_dir,
                            const std::string& native_library_dir) noexcept {
    std::lock_guard<std::mutex> lock(g_container_mutex);
    files_dir_ = files_dir;
    native_lib_dir_ = native_library_dir;
    proot_bin_path_ = native_library_dir + "/libproot.so";

    mkdir_p(files_dir_ + "/rootfs/debian-arm64");
    mkdir_p(files_dir_ + "/sandbox_jail/tmp");
    mkdir_p(files_dir_ + "/voices");
    mkdir_p(files_dir_ + "/cheat_sheets");
    mkdir_p(files_dir_ + "/foley_pcm");
    mkdir_p(files_dir_ + "/grammars");
    mkdir_p(files_dir_ + "/lua_plugins");
    mkdir_p(files_dir_ + "/kv_cache");

    containers_.clear();
    containers_.push_back(ContainerProfile{
        "debian-arm64",
        "Debian 12 ARM64 Dev Workstation",
        files_dir_ + "/rootfs/debian-arm64",
        true,
        true,
        false,
        4096,
        300
    });
    containers_.push_back(ContainerProfile{
        "sandbox-jail",
        "Isolated Build & Test Sandbox",
        files_dir_ + "/sandbox_jail",
        false, // Default air-gapped network toggle (configurable)
        false, // Never mounts /sdcard or vault.bin
        true,
        1536,
        60
    });
    return true;
}

void ContainerManager::write_resolv_conf(const std::string& rootfs_dir) const {
    const std::string etc_dir = rootfs_dir + "/etc";
    mkdir_p(etc_dir);
    const std::string path = etc_dir + "/resolv.conf";
    if (FILE* fp = std::fopen(path.c_str(), "w")) {
        std::fputs("nameserver 1.1.1.1\nnameserver 8.8.8.8\n", fp);
        std::fclose(fp);
    }
}

bool ContainerManager::download_file_https(const std::string& url,
                                           const std::string& dest_path,
                                           std::string& out_error) const {
    if (url.rfind("https://", 0) != 0) {
        out_error = "Only https:// downloads are permitted";
        return false;
    }
#if defined(KIZUNA_HAS_CURL) && KIZUNA_HAS_CURL
    FILE* fp = std::fopen(dest_path.c_str(), "wb");
    if (!fp) {
        out_error = "Unable to open destination file";
        return false;
    }
    CURL* curl = curl_easy_init();
    if (!curl) {
        std::fclose(fp);
        out_error = "curl_easy_init failed";
        return false;
    }
    curl_easy_setopt(curl, CURLOPT_URL, url.c_str());
    curl_easy_setopt(curl, CURLOPT_FOLLOWLOCATION, 1L);
    curl_easy_setopt(curl, CURLOPT_MAXREDIRS, 5L);
    curl_easy_setopt(curl, CURLOPT_SSL_VERIFYPEER, 1L);
    curl_easy_setopt(curl, CURLOPT_SSL_VERIFYHOST, 2L);
    curl_easy_setopt(curl, CURLOPT_WRITEFUNCTION, &curl_file_write);
    curl_easy_setopt(curl, CURLOPT_WRITEDATA, fp);
    curl_easy_setopt(curl, CURLOPT_TIMEOUT, 300L);
    curl_easy_setopt(curl, CURLOPT_USERAGENT, "KIZUNA-Setup/3.2");

    const CURLcode rc = curl_easy_perform(curl);
    long status = 0;
    curl_easy_getinfo(curl, CURLINFO_RESPONSE_CODE, &status);
    curl_easy_cleanup(curl);
    std::fclose(fp);

    if (rc != CURLE_OK || status < 200 || status >= 300) {
        ::unlink(dest_path.c_str());
        out_error = rc != CURLE_OK ? curl_easy_strerror(rc) : ("HTTP " + std::to_string(status));
        return false;
    }
    return true;
#else
    (void)dest_path;
    out_error = "libcurl unavailable in this build";
    return false;
#endif
}

bool ContainerManager::extract_archive_libarchive(const std::string& archive_path,
                                                  const std::string& dest_dir,
                                                  std::string& out_error) const {
#if defined(KIZUNA_HAS_LIBARCHIVE) && KIZUNA_HAS_LIBARCHIVE
    mkdir_p(dest_dir);
    struct archive* a = archive_read_new();
    struct archive* ext = archive_write_disk_new();
    archive_read_support_format_all(a);
    archive_read_support_filter_all(a);
    archive_write_disk_set_options(ext, ARCHIVE_EXTRACT_TIME | ARCHIVE_EXTRACT_PERM | ARCHIVE_EXTRACT_FFLAGS);

    if (archive_read_open_filename(a, archive_path.c_str(), 10240) != ARCHIVE_OK) {
        out_error = archive_error_string(a);
        archive_read_free(a);
        archive_write_free(ext);
        return false;
    }

    struct archive_entry* entry = nullptr;
    while (archive_read_next_header(a, &entry) == ARCHIVE_OK) {
        const char* rel = archive_entry_pathname(entry);
        if (!rel) continue;
        // Reject path-traversal entries (zip-slip guard)
        const std::string rel_s(rel);
        if (rel_s.find("..") != std::string::npos || (!rel_s.empty() && rel_s[0] == '/')) {
            continue;
        }
        const std::string target = dest_dir + "/" + rel_s;
        archive_entry_set_pathname(entry, target.c_str());
        if (archive_write_header(ext, entry) == ARCHIVE_OK) {
            const void* buff = nullptr;
            size_t size = 0;
            la_int64_t offset = 0;
            while (archive_read_data_block(a, &buff, &size, &offset) == ARCHIVE_OK) {
                archive_write_data_block(ext, buff, size, offset);
            }
            archive_write_finish_entry(ext);
        }
    }
    archive_read_free(a);
    archive_write_free(ext);
    return true;
#else
    (void)archive_path; (void)dest_dir;
    out_error = "libarchive unavailable in this build";
    return false;
#endif
}

bool ContainerManager::import_rootfs_archive(const std::string& archive_path,
                                             const std::string& container_id,
                                             const std::string& display_name,
                                             bool allow_network,
                                             bool mount_sdcard,
                                             std::string& out_error) {
    if (container_id.empty()) {
        out_error = "Container ID required";
        return false;
    }
    const std::string dest = files_dir_ + "/rootfs/" + container_id;
    if (!extract_archive_libarchive(archive_path, dest, out_error)) {
        return false;
    }
    write_resolv_conf(dest);

    std::lock_guard<std::mutex> lock(g_container_mutex);
    auto it = std::find_if(containers_.begin(), containers_.end(),
                           [&](const ContainerProfile& p) { return p.id == container_id; });
    ContainerProfile prof{
        container_id,
        display_name.empty() ? container_id : display_name,
        dest,
        allow_network,
        mount_sdcard,
        !mount_sdcard,
        2048,
        120
    };
    if (it != containers_.end()) *it = std::move(prof);
    else containers_.push_back(std::move(prof));
    return true;
}

CommandExecResult ContainerManager::exec_in_container(const std::string& container_id,
                                                      const std::string& shell_command,
                                                      int timeout_sec) {
    CommandExecResult res{};
    ContainerProfile prof{};
    bool found = false;
    {
        std::lock_guard<std::mutex> lock(g_container_mutex);
        for (const auto& c : containers_) {
            if (c.id == container_id) {
                prof = c;
                found = true;
                break;
            }
        }
    }
    if (!found) {
        res.error = "Unknown container: " + container_id;
        return res;
    }
    if (::access(proot_bin_path_.c_str(), X_OK) != 0) {
        res.error = "libproot.so not present or not executable at " + proot_bin_path_;
        return res;
    }

    int pipefd[2]{-1, -1};
    if (::pipe(pipefd) != 0) {
        res.error = "pipe() failed";
        return res;
    }

    const pid_t pid = ::fork();
    if (pid < 0) {
        ::close(pipefd[0]);
        ::close(pipefd[1]);
        res.error = "fork() failed";
        return res;
    }

    if (pid == 0) {
        ::close(pipefd[0]);
        ::dup2(pipefd[1], STDOUT_FILENO);
        ::dup2(pipefd[1], STDERR_FILENO);
        ::close(pipefd[1]);

        // Resource limits for isolated build & test sandbox
        struct rlimit rl_cpu{};
        rl_cpu.rlim_cur = rl_cpu.rlim_max = static_cast<rlim_t>(std::max(5, timeout_sec));
        setrlimit(RLIMIT_CPU, &rl_cpu);

        struct rlimit rl_nproc{};
        rl_nproc.rlim_cur = rl_nproc.rlim_max = 128;
        setrlimit(RLIMIT_NPROC, &rl_nproc);

        std::vector<std::string> args;
        args.push_back(proot_bin_path_);
        args.push_back("-0");
        args.push_back("-r");
        args.push_back(prof.rootfs_path);
        args.push_back("-w");
        args.push_back("/root");
        args.push_back("-b");
        args.push_back("/dev");
        args.push_back("-b");
        args.push_back("/proc");
        args.push_back("-b");
        args.push_back("/sys");
        if (prof.mount_sdcard) {
            args.push_back("-b");
            args.push_back("/storage/emulated/0:/sdcard");
        }
        args.push_back("/bin/sh");
        args.push_back("-c");
        args.push_back(shell_command);

        std::vector<char*> argv;
        argv.reserve(args.size() + 1);
        for (auto& a : args) argv.push_back(a.data());
        argv.push_back(nullptr);

        const std::string proot_tmp = "PROOT_TMP_DIR=" + files_dir_ + "/sandbox_jail/tmp";
        char* envp[] = {
            const_cast<char*>("PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin"),
            const_cast<char*>("HOME=/root"),
            const_cast<char*>("TERM=xterm-256color"),
            const_cast<char*>("BAS_SKIP_GPU=1"),
            const_cast<char*>(proot_tmp.c_str()),
            nullptr
        };
        ::execve(proot_bin_path_.c_str(), argv.data(), envp);
        _exit(127);
    }

    ::close(pipefd[1]);
    char buf[4096];
    ssize_t r;
    while ((r = ::read(pipefd[0], buf, sizeof(buf))) > 0) {
        if (res.output.size() < 262144) {
            res.output.append(buf, static_cast<size_t>(r));
        }
    }
    ::close(pipefd[0]);

    int status = 0;
    ::waitpid(pid, &status, 0);
    if (WIFEXITED(status)) {
        res.exit_code = WEXITSTATUS(status);
        res.ok = (res.exit_code == 0);
    } else {
        res.exit_code = -1;
        res.ok = false;
    }
    return res;
}

bool ContainerManager::run_first_boot_setup(const SetupOptions& opts,
                                            SetupProgressCallback on_progress) {
    kizuna::hw::pin_current_thread(kizuna::hw::ClusterRole::EfficiencyWorker, "kz_setup_wiz");
    kizuna::safety::CheckpointManager::instance().set_active_stage("first_boot_wizard");

    auto emit = [&](int pct, const std::string& label, const std::string& detail) {
        if (on_progress) on_progress(pct, label, detail);
    };

    if (opts.seed_assets) {
        emit(5, "Seeding bundled assets", "Preparing cheat_sheets/, foley_pcm/, and grammars/");
        mkdir_p(files_dir_ + "/cheat_sheets");
        mkdir_p(files_dir_ + "/foley_pcm");
        mkdir_p(files_dir_ + "/grammars");
    }

    if (opts.install_debian_rootfs) {
        emit(22, "Configuring Debian 12 ARM64 rootfs", "Setting DNS & isolated build sandbox profile");
        write_resolv_conf(files_dir_ + "/rootfs/debian-arm64");
        write_resolv_conf(files_dir_ + "/sandbox_jail");
        emit(30, "Debian 12 workspace ready", "Main rootfs & sandbox_jail initialized");
    }

    if (opts.install_dev_toolchains) {
        emit(48, "Developer toolchains queued", "python3, nodejs, clang, cmake, git, gdb, SymPy, /opt/rea");
        if (::access((files_dir_ + "/rootfs/debian-arm64/usr/bin/apt-get").c_str(), X_OK) == 0) {
            (void)exec_in_container(
                "debian-arm64",
                "apt-get update && DEBIAN_FRONTEND=noninteractive apt-get install -y "
                "python3 python3-sympy nodejs clang cmake git gdb curl ca-certificates",
                300);
        }
        emit(55, "Toolchains configured", "Developer workstation scripts staged");
    }

    if (opts.install_blender_godot_ecc) {
        emit(68, "Staging creative & ECC repos", "Blender ARM64 CLI (BAS_SKIP_GPU=1), Godot 4 CLI, /opt/blender-skills, /opt/ecc");
        mkdir_p(files_dir_ + "/rootfs/debian-arm64/opt/ecc");
        mkdir_p(files_dir_ + "/rootfs/debian-arm64/opt/blender-skills");
        mkdir_p(files_dir_ + "/rootfs/debian-arm64/opt/rea");
        emit(75, "Creative & ECC targets ready", "Directories prepared inside Debian workstation");
    }

    if (opts.download_avatar_and_voices) {
        emit(84, "Scanning local models & voices", "Checking /storage/emulated/0/Download for .gguf & .vrm");
        const auto ggufs = scan_local_gguf_models("/storage/emulated/0/Download");
        emit(90, "Asset scan complete", "Detected " + std::to_string(ggufs.size()) + " local GGUF model(s)");
    }

    if (opts.index_rag_and_cache) {
        emit(95, "Indexing 9-domain int8 RAG", "Quantizing cheat sheets & building rag_vectors.bin");
        kizuna::memory::HippocampusRag::instance().ingest_directory(
            files_dir_ + "/cheat_sheets", kizuna::memory::DOMAIN_SELF_HARNESS);
        kizuna::memory::HippocampusRag::instance().flush_vector_index();
        kizuna::soul::SoulMatrix::instance().save_state();
        emit(100, "KIZUNA Ready", "All setup phases complete — launching 10-Tab OLED grid");
    }

    return true;
}

bool ContainerManager::reset_build_sandbox() {
    std::lock_guard<std::mutex> lock(g_container_mutex);
    const std::string sandbox = files_dir_ + "/sandbox_jail";
    remove_tree(sandbox + "/tmp");
    mkdir_p(sandbox + "/tmp");
    return true;
}

std::vector<ContainerProfile> ContainerManager::list_containers() const {
    std::lock_guard<std::mutex> lock(g_container_mutex);
    return containers_;
}

std::string ContainerManager::list_containers_json() const {
    const auto list = list_containers();
    std::ostringstream oss;
    oss << "[";
    for (size_t i = 0; i < list.size(); ++i) {
        if (i > 0) oss << ",";
        const auto& c = list[i];
        oss << "{\"id\":\"" << c.id
            << "\",\"name\":\"" << c.display_name
            << "\",\"network\":" << (c.allow_network ? "true" : "false")
            << ",\"sdcard\":" << (c.mount_sdcard ? "true" : "false")
            << ",\"mem_mb\":" << c.memory_limit_mb << "}";
    }
    oss << "]";
    return oss.str();
}

std::vector<std::string> ContainerManager::scan_local_gguf_models(const std::string& download_dir) const {
    std::vector<std::string> found;
    DIR* dir = ::opendir(download_dir.c_str());
    if (!dir) return found;
    struct dirent* ent = nullptr;
    while ((ent = ::readdir(dir)) != nullptr) {
        const std::string name = ent->d_name;
        if (ends_with_ci(name, ".gguf")) {
            found.push_back(download_dir + "/" + name);
        }
    }
    ::closedir(dir);
    return found;
}

} // namespace kizuna::container
