#pragma once

// ==============================================================================
// KIZUNA v3.2 — git_github_sync.h
// libgit2 Repository Manager, Ghost Worktrees & GitHub OAuth Device Flow
// Automatically stores OAuth tokens in VaultSodium ("vault://github_oauth"),
// fetches primary verified email, and binds libgit2 commit signatures.
// ==============================================================================

#include <cstdint>
#include <string>
#include <vector>

namespace kizuna::git {

struct DeviceCodeChallenge {
    bool        ok = false;
    std::string device_code;
    std::string user_code;
    std::string verification_uri;
    int         expires_in_sec = 900;
    int         interval_sec = 5;
    std::string error;
};

struct GitHubProfile {
    bool        authenticated = false;
    std::string login;
    std::string display_name;
    std::string primary_email;
    std::string avatar_url;
};

struct GitResult {
    bool        ok = false;
    std::string summary;
    std::string commit_oid;
    std::string error;
};

class GitGitHubSync {
public:
    static GitGitHubSync& instance() noexcept;

    bool init(const std::string& workspace_root) noexcept;
    void shutdown() noexcept;

    // --------------------------------------------------------------------------
    // GitHub OAuth Device Flow (supports Email/2FA/Passkey login in browser)
    // --------------------------------------------------------------------------
    DeviceCodeChallenge start_device_flow(const std::string& client_id,
                                          const std::string& scope = "repo read:user user:email");

    // Polls GitHub once; returns 0=authorized, 1=authorization_pending, 2=slow_down, -1=failed
    int poll_device_flow_once(const std::string& client_id,
                              const std::string& device_code,
                              GitHubProfile& out_profile,
                              std::string& out_error);

    // PAT fallback stored directly in VaultSodium (pinned to api.github.com / github.com)
    bool store_personal_access_token(const std::string& pat, GitHubProfile& out_profile);

    GitHubProfile fetch_authenticated_profile();
    GitResult create_remote_repo(const std::string& name, bool is_private = true, const std::string& description = "");

    // --------------------------------------------------------------------------
    // libgit2 Operations & Isolated Ghost Worktrees (System 2 ECC loops)
    // --------------------------------------------------------------------------
    GitResult init_or_open_repo(const std::string& repo_dir);
    GitResult clone_repo(const std::string& remote_url, const std::string& dest_dir);
    GitResult commit_all(const std::string& repo_dir, const std::string& message);
    GitResult push_origin(const std::string& repo_dir, const std::string& branch = "main");
    GitResult pull_origin(const std::string& repo_dir, const std::string& branch = "main");

    // Creates an isolated Ghost Worktree so System 2 build/verify loops never pollute main
    GitResult create_ghost_worktree(const std::string& repo_dir,
                                    const std::string& worktree_name,
                                    std::string& out_worktree_path);
    GitResult remove_ghost_worktree(const std::string& repo_dir, const std::string& worktree_name);

    // Automated checkpoint branch (ai-auto-save) with 1-tap rollback
    GitResult create_ai_checkpoint(const std::string& repo_dir, const std::string& label);
    GitResult rollback_to_ref(const std::string& repo_dir, const std::string& ref_name);

    const GitHubProfile& cached_profile() const noexcept { return profile_; }

private:
    GitGitHubSync() = default;
    std::string workspace_root_;
    GitHubProfile profile_;
    bool initialized_ = false;
};

} // namespace kizuna::git
